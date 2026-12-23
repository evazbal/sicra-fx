package mx.sicra.core.requisicion;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import mx.sicra.core.datos.ProveedorConexion;

public class RequisicionDAO implements RequisicionRepositorio {

    /** Último precio único de {@code d.idInsumos}. */
    private static final String ULTIMO_PRECIO = "(SELECT y.precio FROM precioinsumos y WHERE y.idInsumos = d.idInsumos "
            + "ORDER BY y.fecha DESC, y.idPrecioInsumos DESC LIMIT 1)";

    private static final String SELECT = "SELECT r.idRequisicionInsumos, r.Fecha, COALESCE(r.Descripcion, ''), "
            + "COUNT(DISTINCT dr.idAplicaciones), COALESCE(SUM(x.importe * dr.Unidades), 0) "
            + "FROM requisicioninsumos r LEFT JOIN detallerequisicion dr "
            + "ON dr.idRequisicionInsumos = r.idRequisicionInsumos "
            + "LEFT JOIN (SELECT d.idAplicaciones, SUM(d.Dosis * COALESCE(" + ULTIMO_PRECIO + ", 0)) AS importe "
            + "FROM aplicaciones_detalles d GROUP BY d.idAplicaciones) x ON x.idAplicaciones = dr.idAplicaciones "
            + "WHERE r.Status = 1 AND r.idEmpresa = ? ";

    private final ProveedorConexion conexiones;

    public RequisicionDAO() {
        this(ProveedorConexion.POOL);
    }

    public RequisicionDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<Requisicion> requisiciones(int idEmpresa) throws SQLException {
        return leer("", idEmpresa, 0);
    }

    @Override
    public Optional<Requisicion> requisicion(int id, int idEmpresa) throws SQLException {
        return leer("AND r.idRequisicionInsumos = ? ", idEmpresa, id).stream().findFirst();
    }

    private List<Requisicion> leer(String extra, int idEmpresa, int id) throws SQLException {
        List<Requisicion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(SELECT + extra
                + "GROUP BY r.idRequisicionInsumos, r.Fecha, r.Descripcion ORDER BY r.idRequisicionInsumos DESC")) {
            ps.setInt(1, idEmpresa);
            if (id > 0) {
                ps.setInt(2, id);
            }
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Timestamp f = r.getTimestamp(2);
                    l.add(new Requisicion(r.getInt(1), f == null ? null : f.toLocalDateTime(), r.getString(3),
                            r.getInt(4), r.getDouble(5)));
                }
            }
        }
        return l;
    }

    @Override
    public List<PedidoCompra> detalle(int id) throws SQLException {
        List<PedidoCompra> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT idAplicaciones, "
                + "COALESCE(Unidades, 0) FROM detallerequisicion WHERE idRequisicionInsumos = ? "
                + "ORDER BY idDetalleRequisicion")) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new PedidoCompra(r.getInt(1), r.getDouble(2)));
                }
            }
        }
        return l;
    }

    @Override
    public List<AplicacionCompra> aplicaciones(int idEmpresa) throws SQLException {
        String sql = "SELECT a.idAplicaciones, CONCAT(COALESCE(p.NombrePrograma, ''), ' (', COALESCE(p.Ciclo, ''), ')'), "
                + "COALESCE(a.Descripcion, ''), a.Fecha, COALESCE(a.VolAgua, 0), COUNT(x.idInsumos), "
                + "COALESCE(SUM(x.precio IS NULL AND x.idInsumos IS NOT NULL), 0), COALESCE(SUM(x.Dosis * x.precio), 0) "
                + "FROM aplicaciones a JOIN prognut p ON p.idProgNut = a.idPrograma "
                + "LEFT JOIN (SELECT d.idAplicaciones, d.idInsumos, d.Dosis, " + ULTIMO_PRECIO + " AS precio "
                + "FROM aplicaciones_detalles d JOIN aplicaciones b ON b.idAplicaciones = d.idAplicaciones "
                + "JOIN prognut q ON q.idProgNut = b.idPrograma WHERE q.idEmpresa = ?) x "
                + "ON x.idAplicaciones = a.idAplicaciones WHERE p.idEmpresa = ? "
                + "GROUP BY a.idAplicaciones, p.NombrePrograma, p.Ciclo, a.Descripcion, a.Fecha, a.VolAgua "
                + "ORDER BY a.idAplicaciones DESC";
        List<AplicacionCompra> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            ps.setInt(2, idEmpresa);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Date f = r.getDate(4);
                    l.add(new AplicacionCompra(r.getInt(1), r.getString(2), r.getString(3),
                            f == null ? null : f.toLocalDate(), r.getDouble(5), r.getInt(6), r.getInt(7),
                            r.getDouble(8)));
                }
            }
        }
        return l;
    }

    @Override
    public Set<Integer> aplicacionesDeLaEmpresa(Set<Integer> ids, int idEmpresa) throws SQLException {
        Set<Integer> s = new HashSet<>();
        if (ids.isEmpty()) {
            return s;
        }
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT a.idAplicaciones "
                + "FROM aplicaciones a JOIN prognut p ON p.idProgNut = a.idPrograma WHERE p.idEmpresa = ? "
                + "AND a.idAplicaciones IN (" + String.join(",", Collections.nCopies(ids.size(), "?")) + ")")) {
            int k = 1;
            ps.setInt(k++, idEmpresa);
            for (int id : ids) {
                ps.setInt(k++, id);
            }
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    s.add(r.getInt(1));
                }
            }
        }
        return s;
    }

    @Override
    public int crear(int idEmpresa, String descripcion, List<PedidoCompra> pedidos) throws SQLException {
        int[] folio = new int[1];
        enTransaccion(c -> {
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO requisicioninsumos (Fecha, Descripcion, "
                    + "idEmpresa, Status) VALUES (NOW(), ?, ?, 1)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, descripcion);
                ps.setInt(2, idEmpresa);
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    if (!k.next()) {
                        throw new SQLException("No se obtuvo el folio de la requisición.");
                    }
                    folio[0] = k.getInt(1);
                }
            }
            insertarDetalle(c, folio[0], pedidos);
        });
        return folio[0];
    }

    @Override
    public void actualizar(int id, String descripcion, List<PedidoCompra> pedidos) throws SQLException {
        enTransaccion(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE requisicioninsumos SET Descripcion = ?, "
                    + "Fecha = NOW() WHERE idRequisicionInsumos = ?")) {
                ps.setString(1, descripcion);
                ps.setInt(2, id);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM detallerequisicion "
                    + "WHERE idRequisicionInsumos = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            insertarDetalle(c, id, pedidos);
        });
    }

    private static void insertarDetalle(Connection c, int id, List<PedidoCompra> pedidos) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO detallerequisicion (idRequisicionInsumos, "
                + "idAplicaciones, Unidades) VALUES (?, ?, ?)")) {
            for (PedidoCompra p : pedidos) {
                ps.setInt(1, id);
                ps.setInt(2, p.idAplicacion());
                ps.setDouble(3, p.unidades());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    @Override
    public void darDeBaja(int id) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE requisicioninsumos "
                + "SET Status = 0 WHERE idRequisicionInsumos = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private interface Trabajo {
        void en(Connection c) throws SQLException;
    }

    private void enTransaccion(Trabajo t) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                t.en(c);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }
}
