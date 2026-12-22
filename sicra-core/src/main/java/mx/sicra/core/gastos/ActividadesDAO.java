package mx.sicra.core.gastos;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/** {@link ActividadesRepositorio} sobre MySQL (actividades_distribuibles + renglones de {@link GastosDAO}). */
public class ActividadesDAO implements ActividadesRepositorio {

    private static final String SELECT = "SELECT ad.idActividadesDistribuibles, ad.Origen, ad.Boleta, ad.FechaActividad, "
            + "ad.idActividades, a.NombreActividad, ad.idMaquinaria, m.NoEconomico, "
            + "EXISTS (SELECT 1 FROM gasto_distribuido_lote_detalle g "
            + "        WHERE g.idActividadesDistribuibles = ad.idActividadesDistribuibles) "
            + "FROM actividades_distribuibles ad "
            + "JOIN actividades a ON a.idActividades = ad.idActividades "
            + "LEFT JOIN maquinaria m ON m.idMaquinaria = ad.idMaquinaria WHERE ";

    private final ProveedorConexion conexiones;

    public ActividadesDAO() {
        this(ProveedorConexion.POOL);
    }

    public ActividadesDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<ActividadDistribuible> actividades(int idEmpresa, LocalDate desde, LocalDate hasta)
            throws SQLException {
        StringBuilder f = new StringBuilder("ad.idempresa = ?");
        List<Object> p = new ArrayList<>(List.of(idEmpresa));
        if (desde != null) {
            f.append(" AND ad.FechaActividad >= ?");
            p.add(desde);
        }
        if (hasta != null) {
            f.append(" AND ad.FechaActividad <= ?");
            p.add(hasta);
        }
        return leer(f.toString(), p.toArray());
    }

    @Override
    public Optional<ActividadDistribuible> actividad(int id) throws SQLException {
        return leer("ad.idActividadesDistribuibles = ?", id).stream().findFirst();
    }

    private List<ActividadDistribuible> leer(String filtro, Object... p) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            Map<Integer, GastoActividad> gastos = GastosDAO.leerVarias(c, filtro, p);
            List<ActividadDistribuible> l = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(SELECT + filtro
                    + " ORDER BY ad.FechaActividad DESC, ad.idActividadesDistribuibles DESC")) {
                GastosDAO.parametros(ps, p);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int id = rs.getInt(1);
                        String o = rs.getString(2);
                        Date fecha = rs.getDate(4);
                        int maq = rs.getInt(7);
                        Integer idMaq = rs.wasNull() ? null : maq;
                        l.add(new ActividadDistribuible(id,
                                o == null || o.isEmpty() ? Folio.DISTRIBUIBLES : o.charAt(0), rs.getInt(3),
                                fecha == null ? null : fecha.toLocalDate(), rs.getInt(5), rs.getString(6), idMaq,
                                rs.getString(8), gastos.getOrDefault(id, GastoActividad.VACIO), rs.getBoolean(9)));
                    }
                }
            }
            return l;
        }
    }

    @Override
    public Optional<ConceptoGasto> concepto(int idActividad) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT a.idActividades, a.NombreActividad, a.StatusActivo = 1 AND k.StatusActivo = 1, k.Distribuible = 1 "
                + "FROM actividades a JOIN catinversion k ON k.idCatInversion = a.idCatInversion "
                + "WHERE a.idActividades = ?")) {
            ps.setInt(1, idActividad);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new ConceptoGasto(rs.getInt(1), rs.getString(2), rs.getBoolean(3),
                        rs.getBoolean(4))) : Optional.empty();
            }
        }
    }

    @Override
    public int crear(int idEmpresa, CabeceraGasto cabecera, GastoActividad gasto, List<FilaReparto> filas)
            throws SQLException {
        return enTransaccion(c -> {
            int folio = Folio.asignar(c, idEmpresa, Folio.DISTRIBUIBLES);
            int id;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO actividades_distribuibles (FechaActividad, "
                    + "idActividades, idempresa, Boleta, Origen, idMaquinaria, Observaciones, Status) "
                    + "VALUES (?,?,?,?,?,NULL,'',1)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setDate(1, Date.valueOf(cabecera.fecha()));
                ps.setInt(2, cabecera.idActividad());
                ps.setInt(3, idEmpresa);
                ps.setInt(4, folio);
                ps.setString(5, String.valueOf(Folio.DISTRIBUIBLES));
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    if (!k.next()) {
                        throw new SQLException("No se obtuvo el id del gasto.");
                    }
                    id = k.getInt(1);
                }
            }
            GastosDAO.escribir(c, id, gasto, filas);
            return id;
        });
    }

    @Override
    public void actualizar(int id, CabeceraGasto cabecera, GastoActividad gasto, List<FilaReparto> filas)
            throws SQLException {
        enTransaccion(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE actividades_distribuibles SET FechaActividad = ?, "
                    + "idActividades = ? WHERE idActividadesDistribuibles = ?")) {
                ps.setDate(1, Date.valueOf(cabecera.fecha()));
                ps.setInt(2, cabecera.idActividad());
                ps.setInt(3, id);
                ps.executeUpdate();
            }
            GastosDAO.escribir(c, id, gasto, filas);
            return id;
        });
    }

    @Override
    public void eliminar(int id) throws SQLException {
        enTransaccion(c -> {
            GastosDAO.borrarActividad(c, id);
            return id;
        });
    }

    @Override
    public List<LoteConGasto> lotesConGastos(int idEmpresa) throws SQLException {
        List<LoteConGasto> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT DISTINCT l.idLote, l.NombreLote FROM gasto_distribuido_lote_detalle g "
                + "JOIN actividades_distribuibles ad ON ad.idActividadesDistribuibles = g.idActividadesDistribuibles "
                + "JOIN lotes l ON l.idLote = g.idLote WHERE ad.idempresa = ? ORDER BY l.NombreLote")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new LoteConGasto(rs.getInt(1), rs.getString(2)));
                }
            }
        }
        return l;
    }

    private interface Trabajo {
        int en(Connection c) throws SQLException;
    }

    private int enTransaccion(Trabajo t) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int r = t.en(c);
                c.commit();
                return r;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }
}
