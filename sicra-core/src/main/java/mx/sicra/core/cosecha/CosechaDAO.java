package mx.sicra.core.cosecha;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;

/** {@link CosechaRepositorio} sobre MySQL. */
public class CosechaDAO implements CosechaRepositorio {

    private static final String LOTES_EMBARQUE = "COALESCE((SELECT GROUP_CONCAT(DISTINCT CONCAT(l.NombreLote, ' / ', "
            + "l.Ciclo) ORDER BY l.NombreLote SEPARATOR ' | ') FROM cosechadetalle cd "
            + "INNER JOIN melgas m ON m.idMelga = cd.idMelga INNER JOIN lotes l ON l.idLote = m.idLote "
            + "WHERE cd.idEmbarques = e.idEmbarques), '')";

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public CosechaDAO() {
        this(ProveedorConexion.POOL, RegistroCambios.NINGUNO);
    }

    public CosechaDAO(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    @Override
    public <T> T enTransaccion(Trabajo<T> t) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            if (!c.getAutoCommit()) {
                return t.correr(new CosechaDAO(() -> sinCerrar(c), cambios));   // ya en la transacción de quien llama
            }
            c.setAutoCommit(false);
            try {
                T r = t.correr(new CosechaDAO(() -> sinCerrar(c), cambios));
                c.commit();
                return r;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /** La misma conexión, pero cerrarla no la cierra (la cierra {@link #enTransaccion}). */
    private static Connection sinCerrar(Connection c) {
        return (Connection) Proxy.newProxyInstance(CosechaDAO.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> {
                    if (m.getName().equals("close")) {
                        return null;
                    }
                    try {
                        return m.invoke(c, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    // ------------------------------------------------------------------ consultas

    @Override
    public List<ResumenEmbarque> embarques(int idEmpresa) throws SQLException {
        List<ResumenEmbarque> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT e.idEmbarques, e.Fecha, e.Comprador, e.DestinoFruta, e.TipoTransporte, e.PesoNeto, "
                + "e.PrecioVenta, " + LOTES_EMBARQUE + ", COALESCE(" + CalculoCosecha.piezasEmbarqueSql("e") + ", 0), "
                + "(SELECT COUNT(*) FROM cobranza_embarques ce WHERE ce.idEmbarques = e.idEmbarques) "
                + "FROM embarques e WHERE e.idEmpresa = ? ORDER BY e.Fecha DESC, e.idEmbarques DESC")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date f = rs.getDate(2);
                    l.add(new ResumenEmbarque(rs.getInt(1), f == null ? null : f.toLocalDate(),
                            texto(rs.getString(3)), Destino.de(rs.getString(4)), Transporte.de(rs.getString(5)),
                            rs.getDouble(6), rs.getDouble(7), texto(rs.getString(8)), rs.getDouble(9), rs.getInt(10)));
                }
            }
        }
        return l;
    }

    @Override
    public Optional<CapturaEmbarque> captura(int idEmbarque) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            Embarque e;
            try (PreparedStatement ps = c.prepareStatement("SELECT idEmbarques, Fecha, PesoNeto, PrecioVenta, "
                    + "DestinoFruta, TipoTransporte, Comprador, NombreChofer, Placas, Observacion FROM embarques "
                    + "WHERE idEmbarques = ?")) {
                ps.setInt(1, idEmbarque);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    Date f = rs.getDate(2);
                    e = new Embarque(rs.getInt(1), f == null ? null : f.toLocalDate(), rs.getDouble(3),
                            rs.getDouble(4), Destino.de(rs.getString(5)), Transporte.de(rs.getString(6)),
                            rs.getString(7), rs.getString(8), rs.getString(9), rs.getString(10));
                }
            }
            List<Bloque> bloques = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement("SELECT cd.idCosechaDetalle, cd.idMelga, m.Identificacion, "
                    + "l.idLote, l.NombreLote, p.idPredio, p.NombrePredio, l.idCultivo, cd.TamanoFruta, cd.NoEstibas, "
                    + "cd.AltoEstiba, cd.FrutaXTendido, cd.UltimoCorte FROM cosechadetalle cd "
                    + "LEFT JOIN melgas m ON cd.idMelga = m.idMelga LEFT JOIN lotes l ON m.idLote = l.idLote "
                    + "LEFT JOIN predios p ON l.idPredio = p.idPredio WHERE cd.idEmbarques = ? "
                    + "ORDER BY cd.idCosechaDetalle")) {
                ps.setInt(1, idEmbarque);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        bloques.add(new Bloque(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getInt(4),
                                rs.getString(5), rs.getInt(6), rs.getString(7), rs.getInt(8), rs.getString(9),
                                rs.getDouble(10), rs.getDouble(11), rs.getInt(12), rs.getBoolean(13)));
                    }
                }
            }
            return Optional.of(new CapturaEmbarque(e, bloques));
        }
    }

    @Override
    public List<TamanoFruta> tamanos() throws SQLException {
        List<TamanoFruta> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(
                "SELECT Clave, Nombre FROM cat_tamano_fruta WHERE Activo = 1 ORDER BY Orden")) {
            while (rs.next()) {
                l.add(new TamanoFruta(rs.getString(1), rs.getString(2)));
            }
        }
        return l;
    }

    @Override
    public Set<Integer> cultivosPorPieza() throws SQLException {
        Set<Integer> s = new HashSet<>();
        try (Connection c = conexiones.abrir(); Statement st = c.createStatement(); ResultSet rs = st.executeQuery(
                "SELECT cu.idCultivo FROM cultivo_unidad_cosecha cu "
                + "INNER JOIN cat_unidad_cosecha u ON u.idUnidadCosecha = cu.idUnidadCosecha "
                + "WHERE cu.EsDefault = 1 AND cu.Activo = 1 AND u.Clave = 'FRUTA'")) {
            while (rs.next()) {
                s.add(rs.getInt(1));
            }
        }
        return s;
    }

    @Override
    public Cobros cobros(int idEmbarque) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*), COALESCE(SUM(Importe), 0) FROM cobranza_embarques WHERE idEmbarques = ?")) {
            ps.setInt(1, idEmbarque);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Cobros(rs.getInt(1), rs.getDouble(2)) : Cobros.NINGUNO;
            }
        }
    }

    // ------------------------------------------------------------------ escritura

    @Override
    public int insertarCabecera(int idEmpresa, Embarque e) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("INSERT INTO embarques "
                + "(Fecha, PrecioVenta, PesoNeto, DestinoFruta, TipoTransporte, Comprador, NombreChofer, Placas, "
                + "Observacion, idEmpresa) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            enlazar(ps, e);
            ps.setInt(10, idEmpresa);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (k.next()) {
                    return k.getInt(1);
                }
            }
            throw new SQLException("No se generó el id del embarque");
        }
    }

    @Override
    public void actualizarCabecera(Embarque e) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE embarques SET "
                + "Fecha = ?, PrecioVenta = ?, PesoNeto = ?, DestinoFruta = ?, TipoTransporte = ?, Comprador = ?, "
                + "NombreChofer = ?, Placas = ?, Observacion = ? WHERE idEmbarques = ?")) {
            enlazar(ps, e);
            ps.setInt(10, e.id());
            if (ps.executeUpdate() != 1) {
                throw new SQLException("No se actualizó el embarque " + e.id());
            }
        }
    }

    private static void enlazar(PreparedStatement ps, Embarque e) throws SQLException {
        ps.setDate(1, Date.valueOf(e.fecha()));
        ps.setDouble(2, e.precio());
        ps.setDouble(3, e.pesoNeto());
        ps.setString(4, e.destino().bd());
        ps.setString(5, e.transporte().bd());
        ps.setString(6, e.comprador());
        ps.setString(7, e.chofer());
        ps.setString(8, e.placas());
        ps.setString(9, e.observacion());
    }

    @Override
    public void reemplazarBloques(int idEmbarque, List<Bloque> bloques) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM cosechadetalle WHERE idEmbarques = ?")) {
                ps.setInt(1, idEmbarque);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO cosechadetalle (idEmbarques, idMelga, "
                    + "TamanoFruta, NoEstibas, AltoEstiba, FrutaXTendido, UltimoCorte) VALUES (?, ?, ?, ?, ?, ?, ?)")) {
                for (Bloque b : bloques) {
                    ps.setInt(1, idEmbarque);
                    ps.setInt(2, b.idMelga());
                    ps.setString(3, b.tamano());
                    ps.setDouble(4, b.estibas());
                    ps.setDouble(5, b.altoEstiba());
                    ps.setInt(6, b.piezasPorTendido());
                    ps.setBoolean(7, b.ultimoCorte());
                    ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE melgas SET cosechada = 1 WHERE idMelga = ?")) {
                for (Bloque b : bloques) {
                    if (b.ultimoCorte()) {
                        ps.setInt(1, b.idMelga());
                        ps.executeUpdate();
                    }
                }
            }
        }
    }

    @Override
    public void eliminar(int idEmbarque) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM cosechadetalle WHERE idEmbarques = ?")) {
                ps.setInt(1, idEmbarque);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM embarques WHERE idEmbarques = ?")) {
                ps.setInt(1, idEmbarque);
                ps.executeUpdate();
            }
        }
    }

    @Override
    public void auditar(String operacion, int idEmbarque) {
        cambios.registrar("embarques", operacion, idEmbarque);
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }
}
