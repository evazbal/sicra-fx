package mx.sicra.core.cobranza;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;

/** {@link CobranzaRepositorio} sobre MySQL. Facturado, saldo y estado salen de la vista {@code v_embarque_cobranza}. */
public class CobranzaDAO implements CobranzaRepositorio {

    private static final String RESUMEN = "SELECT idEmbarques, Fecha, Comprador, LoteCiclo, Calibre, PesoNeto, "
            + "PrecioVenta, Facturado, Cobrado, Saldo, NumPagos, UltimoPago, Estado FROM v_embarque_cobranza ";
    private static final String PAGO = "SELECT idCobranza, idEmbarques, FechaCobro, FuentePago, Referencia, Importe, "
            + "Comentarios FROM cobranza_embarques ";

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public CobranzaDAO() {
        this(ProveedorConexion.POOL, RegistroCambios.NINGUNO);
    }

    public CobranzaDAO(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    @Override
    public <T> T enTransaccion(Trabajo<T> t) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            if (!c.getAutoCommit()) {
                return t.correr(new CobranzaDAO(() -> sinCerrar(c), cambios));   // ya en la transacción de quien llama
            }
            c.setAutoCommit(false);
            try {
                T r = t.correr(new CobranzaDAO(() -> sinCerrar(c), cambios));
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
        return (Connection) Proxy.newProxyInstance(CobranzaDAO.class.getClassLoader(),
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
    public List<ResumenCobranza> embarques(int idEmpresa) throws SQLException {
        List<ResumenCobranza> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                RESUMEN + "WHERE idEmpresa = ? ORDER BY Fecha DESC, idEmbarques DESC")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(resumen(rs));
                }
            }
        }
        return l;
    }

    @Override
    public Optional<ResumenCobranza> resumen(int idEmbarque) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                RESUMEN + "WHERE idEmbarques = ?")) {
            ps.setInt(1, idEmbarque);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(resumen(rs)) : Optional.empty();
            }
        }
    }

    @Override
    public List<LoteCobranza> lotes(int idEmpresa) throws SQLException {
        List<LoteCobranza> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT l.idLote, l.NombreLote, l.Ciclo FROM lotes l INNER JOIN predios p ON p.idPredio = l.idPredio "
                + "WHERE p.idEmpresa = ? ORDER BY l.NombreLote, l.Ciclo")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new LoteCobranza(rs.getInt(1), texto(rs.getString(2)) + " / " + texto(rs.getString(3))));
                }
            }
        }
        return l;
    }

    @Override
    public List<Pago> pagos(int idEmbarque) throws SQLException {
        List<Pago> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                PAGO + "WHERE idEmbarques = ? ORDER BY FechaCobro, idCobranza")) {
            ps.setInt(1, idEmbarque);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(pago(rs));
                }
            }
        }
        return l;
    }

    @Override
    public Optional<Pago> pago(int idPago) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                PAGO + "WHERE idCobranza = ?")) {
            ps.setInt(1, idPago);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(pago(rs)) : Optional.empty();
            }
        }
    }

    @Override
    public boolean apartarEmbarque(int idEmbarque) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idEmbarques FROM embarques WHERE idEmbarques = ? FOR UPDATE")) {
            ps.setInt(1, idEmbarque);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // ------------------------------------------------------------------ escritura

    @Override
    public int insertar(Pago p) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO cobranza_embarques (idEmbarques, FechaCobro, FuentePago, Referencia, Importe, Comentarios) "
                + "VALUES (?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, p.idEmbarque());
            datos(ps, 2, p);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("No se obtuvo el id del pago");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public void actualizar(Pago p) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE cobranza_embarques SET FechaCobro = ?, FuentePago = ?, Referencia = ?, Importe = ?, "
                + "Comentarios = ? WHERE idCobranza = ?")) {
            datos(ps, 1, p);
            ps.setInt(6, p.id());
            ps.executeUpdate();
        }
    }

    @Override
    public void eliminar(int idPago) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "DELETE FROM cobranza_embarques WHERE idCobranza = ?")) {
            ps.setInt(1, idPago);
            ps.executeUpdate();
        }
    }

    @Override
    public void auditar(String operacion, int idPago) {
        cambios.registrar("cobranza_embarques", operacion, idPago);
    }

    // ------------------------------------------------------------------ apoyo

    /** Fecha, medio, referencia, importe (centavos) y comentarios a partir de la posición {@code i}. */
    private static void datos(PreparedStatement ps, int i, Pago p) throws SQLException {
        ps.setDate(i, Date.valueOf(p.fecha()));
        ps.setString(i + 1, p.medio().bd());
        texto(ps, i + 2, p.referencia());
        ps.setBigDecimal(i + 3, BigDecimal.valueOf(p.importe()).setScale(2, RoundingMode.HALF_UP));
        texto(ps, i + 4, p.comentarios());
    }

    private static void texto(PreparedStatement ps, int i, String s) throws SQLException {
        if (s == null || s.isEmpty()) {
            ps.setNull(i, Types.VARCHAR);
        } else {
            ps.setString(i, s);
        }
    }

    private static ResumenCobranza resumen(ResultSet rs) throws SQLException {
        Date f = rs.getDate(2);
        Date u = rs.getDate(12);
        return new ResumenCobranza(rs.getInt(1), f == null ? null : f.toLocalDate(), texto(rs.getString(3)),
                texto(rs.getString(4)), texto(rs.getString(5)), rs.getDouble(6), rs.getDouble(7), rs.getDouble(8),
                rs.getDouble(9), rs.getDouble(10), rs.getInt(11), u == null ? null : u.toLocalDate(),
                EstadoCobro.de(rs.getString(13)));
    }

    private static Pago pago(ResultSet rs) throws SQLException {
        Date f = rs.getDate(3);
        return new Pago(rs.getInt(1), rs.getInt(2), f == null ? null : f.toLocalDate(), MedioPago.de(rs.getString(4)),
                rs.getString(5), rs.getDouble(6), rs.getString(7));
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }
}
