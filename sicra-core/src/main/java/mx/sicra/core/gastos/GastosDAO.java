package mx.sicra.core.gastos;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import mx.sicra.core.datos.ProveedorConexion;

/** {@link GastosRepositorio} sobre MySQL: manoobra_/insumos_/servicios_distribuibles y gasto_distribuido_lote_detalle. */
public class GastosDAO implements GastosRepositorio {

    private final ProveedorConexion conexiones;

    public GastosDAO() {
        this(ProveedorConexion.POOL);
    }

    public GastosDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public GastoActividad gasto(int idActividad) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return leer(c, idActividad);
        }
    }

    /** Lee el gasto con una conexión ya abierta (la usa también la orden de servicio). */
    public static GastoActividad leer(Connection c, int idActividad) throws SQLException {
        List<RenglonManoObra> mo = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT mo.idManoObraDistribuible, mo.idEmpleado, p.Nombre, "
                + "mo.idInsumos, s.Nombre, mo.idPrecioInsumos, pi.precio, mo.UnidadesUtilizadas "
                + "FROM manoobra_distribuible mo JOIN personal p ON p.idEmpleado = mo.idEmpleado "
                + "JOIN precioinsumos pi ON pi.idPrecioInsumos = mo.idPrecioInsumos "
                + "LEFT JOIN insumos s ON s.idInsumos = mo.idInsumos "
                + "WHERE mo.idActividadesDistribuibles = ? ORDER BY p.Nombre, mo.idManoObraDistribuible")) {
            ps.setInt(1, idActividad);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    mo.add(new RenglonManoObra(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getInt(4),
                            texto(rs.getString(5)), rs.getInt(6), rs.getDouble(7), rs.getDouble(8)));
                }
            }
        }
        List<RenglonInsumo> ins = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT d.idInsumosDistribuibles, d.idInsumos, i.Nombre, "
                + "d.Documento, d.Cantidad, d.Precio FROM insumos_distribuibles d "
                + "JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "WHERE d.idActividadesDistribuibles = ? ORDER BY i.Nombre, d.idInsumosDistribuibles")) {
            ps.setInt(1, idActividad);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ins.add(new RenglonInsumo(rs.getInt(1), rs.getInt(2), rs.getString(3), texto(rs.getString(4)),
                            rs.getDouble(5), rs.getDouble(6)));
                }
            }
        }
        List<RenglonServicio> srv = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT d.idServiciosDistribuibles, d.idInsumos, i.Nombre, "
                + "d.Documento, d.Cantidad, d.Costo, d.FechaIniServicio, d.FechaFinServicio "
                + "FROM servicios_distribuibles d JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "WHERE d.idActividadesDistribuibles = ? ORDER BY i.Nombre, d.idServiciosDistribuibles")) {
            ps.setInt(1, idActividad);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date i = rs.getDate(7);
                    Date f = rs.getDate(8);
                    srv.add(new RenglonServicio(rs.getInt(1), rs.getInt(2), rs.getString(3), texto(rs.getString(4)),
                            rs.getDouble(5), rs.getDouble(6), i == null ? null : i.toLocalDate(),
                            f == null ? null : f.toLocalDate()));
                }
            }
        }
        return new GastoActividad(mo, ins, srv);
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    @Override
    public List<LoteVigencia> lotes(int idEmpresa) throws SQLException {
        List<LoteVigencia> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT l.idLote, m.superficie, l.FechaApertura, l.FechaCierre FROM lotes l "
                + "JOIN prognut pn ON pn.idProgNut = l.idProgNut "
                + "JOIN (SELECT idLote, SUM(Superficie) AS superficie FROM melgas "
                + "      WHERE Status = 1 AND cosechada = 0 AND distribuible = 0 GROUP BY idLote) m ON m.idLote = l.idLote "
                + "WHERE pn.idEmpresa = ? AND l.StatusActivo = 1")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date a = rs.getDate(3);
                    Date z = rs.getDate(4);
                    l.add(new LoteVigencia(rs.getInt(1), rs.getDouble(2), a == null ? null : a.toLocalDate(),
                            z == null ? null : z.toLocalDate()));
                }
            }
        }
        return l;
    }

    @Override
    public void guardar(int idActividad, GastoActividad gasto, List<FilaReparto> filas) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                escribir(c, idActividad, gasto, filas);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /**
     * Deja los renglones como en {@code gasto} (borra los que ya no están, actualiza los que siguen, inserta los nuevos)
     * y reemplaza el reparto completo de la actividad. Dentro de la transacción de quien llama.
     */
    public static void escribir(Connection c, int idActividad, GastoActividad gasto, List<FilaReparto> filas)
            throws SQLException {
        borrarFaltantes(c, "manoobra_distribuible", "idManoObraDistribuible", idActividad,
                gasto.manoObra().stream().map(RenglonManoObra::id).toList());
        try (PreparedStatement up = c.prepareStatement("UPDATE manoobra_distribuible SET UnidadesUtilizadas = ? "
                + "WHERE idManoObraDistribuible = ? AND idActividadesDistribuibles = ?");
                PreparedStatement in = c.prepareStatement("INSERT INTO manoobra_distribuible (idActividadesDistribuibles, "
                        + "idEmpleado, idInsumos, idPrecioInsumos, UnidadesUtilizadas) VALUES (?,?,?,?,?)")) {
            for (RenglonManoObra r : gasto.manoObra()) {
                if (r.id() > 0) {
                    up.setDouble(1, r.unidades());
                    up.setInt(2, r.id());
                    up.setInt(3, idActividad);
                    up.addBatch();
                } else {
                    in.setInt(1, idActividad);
                    in.setInt(2, r.idEmpleado());
                    in.setInt(3, r.idSalario());
                    in.setInt(4, r.idPrecio());
                    in.setDouble(5, r.unidades());
                    in.addBatch();
                }
            }
            up.executeBatch();
            in.executeBatch();
        }
        borrarFaltantes(c, "insumos_distribuibles", "idInsumosDistribuibles", idActividad,
                gasto.insumos().stream().map(RenglonInsumo::id).toList());
        try (PreparedStatement up = c.prepareStatement("UPDATE insumos_distribuibles SET Documento = ?, Cantidad = ?, "
                + "Precio = ? WHERE idInsumosDistribuibles = ? AND idActividadesDistribuibles = ?");
                PreparedStatement in = c.prepareStatement("INSERT INTO insumos_distribuibles (idActividadesDistribuibles, "
                        + "idInsumos, Documento, Precio, Cantidad, Observaciones) VALUES (?,?,?,?,?,'')")) {
            for (RenglonInsumo r : gasto.insumos()) {
                if (r.id() > 0) {
                    up.setString(1, r.documento());
                    up.setDouble(2, r.cantidad());
                    up.setDouble(3, r.precio());
                    up.setInt(4, r.id());
                    up.setInt(5, idActividad);
                    up.addBatch();
                } else {
                    in.setInt(1, idActividad);
                    in.setInt(2, r.idInsumo());
                    in.setString(3, r.documento());
                    in.setDouble(4, r.precio());
                    in.setDouble(5, r.cantidad());
                    in.addBatch();
                }
            }
            up.executeBatch();
            in.executeBatch();
        }
        borrarFaltantes(c, "servicios_distribuibles", "idServiciosDistribuibles", idActividad,
                gasto.servicios().stream().map(RenglonServicio::id).toList());
        try (PreparedStatement up = c.prepareStatement("UPDATE servicios_distribuibles SET Documento = ?, Cantidad = ?, "
                + "Costo = ?, FechaIniServicio = ?, FechaFinServicio = ? "
                + "WHERE idServiciosDistribuibles = ? AND idActividadesDistribuibles = ?");
                PreparedStatement in = c.prepareStatement("INSERT INTO servicios_distribuibles (idActividadesDistribuibles, "
                        + "Documento, idInsumos, Cantidad, Costo, FechaIniServicio, FechaFinServicio, Observaciones) "
                        + "VALUES (?,?,?,?,?,?,?,'')")) {
            for (RenglonServicio r : gasto.servicios()) {
                if (r.id() > 0) {
                    up.setString(1, r.documento());
                    up.setDouble(2, r.cantidad());
                    up.setDouble(3, r.costo());
                    up.setDate(4, Date.valueOf(r.inicio()));
                    up.setDate(5, Date.valueOf(r.fin()));
                    up.setInt(6, r.id());
                    up.setInt(7, idActividad);
                    up.addBatch();
                } else {
                    in.setInt(1, idActividad);
                    in.setString(2, r.documento());
                    in.setInt(3, r.idServicio());
                    in.setDouble(4, r.cantidad());
                    in.setDouble(5, r.costo());
                    in.setDate(6, Date.valueOf(r.inicio()));
                    in.setDate(7, Date.valueOf(r.fin()));
                    in.addBatch();
                }
            }
            up.executeBatch();
            in.executeBatch();
        }
        try (PreparedStatement ps = c.prepareStatement(
                "DELETE FROM gasto_distribuido_lote_detalle WHERE idActividadesDistribuibles = ?")) {
            ps.setInt(1, idActividad);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO gasto_distribuido_lote_detalle "
                + "(idActividadesDistribuibles, FechaGasto, idLote, tipoGasto, idConcepto, cantidad, precioUnitario, "
                + "importe, proporcion) VALUES (?,?,?,?,?,?,?,?,?)")) {
            for (FilaReparto f : filas) {
                ps.setInt(1, idActividad);
                ps.setDate(2, Date.valueOf(f.fecha()));
                ps.setInt(3, f.idLote());
                ps.setString(4, f.tipo().name());
                ps.setInt(5, f.idConcepto());
                ps.setDouble(6, f.cantidad());
                ps.setDouble(7, f.precio());
                ps.setDouble(8, f.importe());
                ps.setDouble(9, f.proporcion());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private static void borrarFaltantes(Connection c, String tabla, String id, int idActividad, List<Integer> ids)
            throws SQLException {
        String quedan = ids.stream().filter(x -> x > 0).map(String::valueOf).collect(Collectors.joining(","));
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + tabla + " WHERE idActividadesDistribuibles = ?"
                + (quedan.isEmpty() ? "" : " AND " + id + " NOT IN (" + quedan + ")"))) {
            ps.setInt(1, idActividad);
            ps.executeUpdate();
        }
    }

    /** Borra la actividad completa: renglones, reparto y la actividad misma. Dentro de la transacción de quien llama. */
    public static void borrarActividad(Connection c, int idActividad) throws SQLException {
        for (String t : List.of("insumos_distribuibles", "manoobra_distribuible", "servicios_distribuibles",
                "gasto_distribuido_lote_detalle", "actividades_distribuibles")) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + t + " WHERE idActividadesDistribuibles = ?")) {
                ps.setInt(1, idActividad);
                ps.executeUpdate();
            }
        }
    }
}
