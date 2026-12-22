package mx.sicra.core.maquinaria;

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
import java.util.stream.Collectors;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.gastos.FilaReparto;
import mx.sicra.core.gastos.Folio;
import mx.sicra.core.gastos.GastoActividad;
import mx.sicra.core.gastos.GastosDAO;

/** {@link OrdenesRepositorio} sobre MySQL (actividades_distribuibles origen 'M' + maquinaria_mantenimiento, V71). */
public class OrdenesDAO implements OrdenesRepositorio {

    /** Clave de maquinaria_config con la actividad de costo de la empresa. */
    static final String CFG_ACTIVIDAD_COSTO = "idActividadCosto";

    /** El costo NO se suma aquí: sale de los renglones del gasto ({@link GastoActividad#total()}, fuente única). */
    private static final String ORDEN = "SELECT ad.idActividadesDistribuibles, ad.idMaquinaria, ad.Boleta, "
            + "ad.FechaActividad, MAX(t.LecturaAlMtto), MIN(t.Tipo), ad.Observaciones, COUNT(t.idMantenimiento) "
            + "FROM actividades_distribuibles ad "
            + "LEFT JOIN maquinaria_mantenimiento t ON t.idActividadesDistribuibles = ad.idActividadesDistribuibles "
            + "WHERE ad.Origen = 'M' AND ";

    private static final String GRUPO = " GROUP BY ad.idActividadesDistribuibles, ad.idMaquinaria, ad.Boleta, "
            + "ad.FechaActividad, ad.Observaciones";

    private final ProveedorConexion conexiones;

    public OrdenesDAO() {
        this(ProveedorConexion.POOL);
    }

    public OrdenesDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<OrdenServicio> ordenes(int idMaquinaria) throws SQLException {
        return ordenes(ORDEN + "ad.idMaquinaria = ?" + GRUPO
                + " ORDER BY ad.FechaActividad DESC, ad.idActividadesDistribuibles DESC", idMaquinaria);
    }

    @Override
    public Optional<OrdenServicio> orden(int id) throws SQLException {
        return ordenes(ORDEN + "ad.idActividadesDistribuibles = ?" + GRUPO, id).stream().findFirst();
    }

    @Override
    public List<OrdenServicio> ordenesDeEmpresa(int idEmpresa, java.time.LocalDate inicio, java.time.LocalDate fin)
            throws SQLException {
        return ordenes(ORDEN + "ad.idempresa = ? AND ad.FechaActividad BETWEEN ? AND ?" + GRUPO
                + " ORDER BY ad.FechaActividad, ad.Boleta", idEmpresa, Date.valueOf(inicio), Date.valueOf(fin));
    }

    private List<OrdenServicio> ordenes(String sql, Object... p) throws SQLException {
        List<OrdenServicio> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) {
                ps.setObject(i + 1, p[i]);
            }
            List<Object[]> filas = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    double lect = rs.getDouble(5);
                    Double lectura = rs.wasNull() ? null : lect;
                    filas.add(new Object[]{rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getDate(4).toLocalDate(),
                            lectura, rs.getString(6), rs.getString(7), rs.getInt(8)});
                }
            }
            for (Object[] f : filas) {
                String tipo = (String) f[5];
                double total = GastosDAO.leer(c, (int) f[0]).total();
                l.add(new OrdenServicio((int) f[0], (int) f[1], (int) f[2], (java.time.LocalDate) f[3], (Double) f[4],
                        tipo == null ? TipoMtto.PREVENTIVO : TipoMtto.valueOf(tipo), f[6] == null ? "" : (String) f[6],
                        (int) f[7], Math.round(total * 100.0) / 100.0));
            }
        }
        return l;
    }

    @Override
    public List<LineaOrden> lineas(int idOrden) throws SQLException {
        List<LineaOrden> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT t.idMantenimiento, t.idServicio, s.Nombre FROM maquinaria_mantenimiento t "
                + "JOIN catalogo_servicio_mtto s ON s.idServicio = t.idServicio "
                + "WHERE t.idActividadesDistribuibles = ? ORDER BY s.Nombre")) {
            ps.setInt(1, idOrden);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new LineaOrden(rs.getInt(1), rs.getInt(2), rs.getString(3)));
                }
            }
        }
        return l;
    }

    @Override
    public GastoActividad gasto(int idOrden) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return GastosDAO.leer(c, idOrden);
        }
    }

    @Override
    public Optional<ActividadCosto> actividadCosto(int idEmpresa) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT a.idActividades, a.NombreActividad, a.StatusActivo FROM maquinaria_config k "
                + "JOIN actividades a ON a.idActividades = CAST(k.Valor AS UNSIGNED) "
                + "WHERE k.idempresa = ? AND k.Clave = ?")) {
            ps.setInt(1, idEmpresa);
            ps.setString(2, CFG_ACTIVIDAD_COSTO);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new ActividadCosto(rs.getInt(1), rs.getString(2), rs.getInt(3) == 1))
                        : Optional.empty();
            }
        }
    }

    @Override
    public void guardarActividadCosto(int idEmpresa, int idActividades) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO maquinaria_config (idempresa, Clave, Valor) VALUES (?,?,?) AS n "
                + "ON DUPLICATE KEY UPDATE Valor = n.Valor")) {
            ps.setInt(1, idEmpresa);
            ps.setString(2, CFG_ACTIVIDAD_COSTO);
            ps.setString(3, String.valueOf(idActividades));
            ps.executeUpdate();
        }
    }

    @Override
    public int crear(int idEmpresa, int idActividades, int idMaquinaria, DatosOrden d, GastoActividad g,
            List<FilaReparto> filas) throws SQLException {
        return enTransaccion(c -> {
            int folio = Folio.asignar(c, idEmpresa, Folio.MAQUINARIA);
            int id;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO actividades_distribuibles (FechaActividad, "
                    + "idActividades, idempresa, Boleta, Origen, idMaquinaria, Observaciones, Status) "
                    + "VALUES (?,?,?,?,?,?,?,1)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setDate(1, Date.valueOf(d.fecha()));
                ps.setInt(2, idActividades);
                ps.setInt(3, idEmpresa);
                ps.setInt(4, folio);
                ps.setString(5, String.valueOf(Folio.MAQUINARIA));
                ps.setInt(6, idMaquinaria);
                ps.setString(7, d.observaciones());
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    if (!k.next()) {
                        throw new SQLException("No se obtuvo el id de la orden.");
                    }
                    id = k.getInt(1);
                }
            }
            lineas(c, id, idMaquinaria, d);
            GastosDAO.escribir(c, id, g, filas);
            return id;
        });
    }

    @Override
    public void actualizar(int idOrden, int idMaquinaria, DatosOrden d, GastoActividad g, List<FilaReparto> filas)
            throws SQLException {
        enTransaccion(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE actividades_distribuibles SET FechaActividad = ?, "
                    + "Observaciones = ? WHERE idActividadesDistribuibles = ?")) {
                ps.setDate(1, Date.valueOf(d.fecha()));
                ps.setString(2, d.observaciones());
                ps.setInt(3, idOrden);
                ps.executeUpdate();
            }
            lineas(c, idOrden, idMaquinaria, d);
            GastosDAO.escribir(c, idOrden, g, filas);
            return idOrden;
        });
    }

    /** Deja los servicios de la orden como en {@code d}, todos con la fecha, lectura y tipo de la cabecera. */
    private static void lineas(Connection c, int idOrden, int idMaquinaria, DatosOrden d) throws SQLException {
        String quedan = d.servicios().stream().map(String::valueOf).collect(Collectors.joining(","));
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM maquinaria_mantenimiento "
                + "WHERE idActividadesDistribuibles = ? AND idServicio NOT IN (" + quedan + ")")) {
            ps.setInt(1, idOrden);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("UPDATE maquinaria_mantenimiento SET Fecha = ?, "
                + "LecturaAlMtto = ?, Tipo = ? WHERE idActividadesDistribuibles = ?")) {
            ps.setDate(1, Date.valueOf(d.fecha()));
            decimal(ps, 2, d.lectura());
            ps.setString(3, d.tipo().name());
            ps.setInt(4, idOrden);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO maquinaria_mantenimiento (idMaquinaria, idServicio, "
                + "Fecha, LecturaAlMtto, Tipo, Observaciones, idActividadesDistribuibles) "
                + "SELECT ?, ?, ?, ?, ?, '', ? FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM maquinaria_mantenimiento "
                + "WHERE idActividadesDistribuibles = ? AND idServicio = ?)")) {
            for (int s : d.servicios()) {
                ps.setInt(1, idMaquinaria);
                ps.setInt(2, s);
                ps.setDate(3, Date.valueOf(d.fecha()));
                decimal(ps, 4, d.lectura());
                ps.setString(5, d.tipo().name());
                ps.setInt(6, idOrden);
                ps.setInt(7, idOrden);
                ps.setInt(8, s);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    @Override
    public void eliminar(int idOrden) throws SQLException {
        enTransaccion(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "DELETE FROM maquinaria_mantenimiento WHERE idActividadesDistribuibles = ?")) {
                ps.setInt(1, idOrden);
                ps.executeUpdate();
            }
            GastosDAO.borrarActividad(c, idOrden);
            return idOrden;
        });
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

    private static void decimal(PreparedStatement ps, int i, Double v) throws SQLException {
        if (v == null) {
            ps.setNull(i, Types.DOUBLE);
        } else {
            ps.setDouble(i, v);
        }
    }
}
