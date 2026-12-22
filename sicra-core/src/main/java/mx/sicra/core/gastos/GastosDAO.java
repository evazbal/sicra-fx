package mx.sicra.core.gastos;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        return leerVarias(c, "ad.idActividadesDistribuibles = ?", idActividad)
                .getOrDefault(idActividad, GastoActividad.VACIO);
    }

    /**
     * Lee de una vez el gasto de todas las actividades que cumplen {@code filtro} (condición sobre
     * {@code actividades_distribuibles ad}); tres consultas en total, no tres por actividad. Las actividades sin
     * renglones no aparecen en el mapa.
     */
    public static Map<Integer, GastoActividad> leerVarias(Connection c, String filtro, Object... p) throws SQLException {
        Map<Integer, List<RenglonManoObra>> mo = new HashMap<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT mo.idActividadesDistribuibles, mo.idManoObraDistribuible, "
                + "mo.idEmpleado, pe.Nombre, mo.idInsumos, s.Nombre, mo.idPrecioInsumos, pi.precio, mo.UnidadesUtilizadas "
                + "FROM manoobra_distribuible mo "
                + "JOIN actividades_distribuibles ad ON ad.idActividadesDistribuibles = mo.idActividadesDistribuibles "
                + "JOIN personal pe ON pe.idEmpleado = mo.idEmpleado "
                + "JOIN precioinsumos pi ON pi.idPrecioInsumos = mo.idPrecioInsumos "
                + "LEFT JOIN insumos s ON s.idInsumos = mo.idInsumos "
                + "WHERE " + filtro + " ORDER BY pe.Nombre, mo.idManoObraDistribuible")) {
            parametros(ps, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    mo.computeIfAbsent(rs.getInt(1), k -> new ArrayList<>()).add(new RenglonManoObra(rs.getInt(2),
                            rs.getInt(3), rs.getString(4), rs.getInt(5), texto(rs.getString(6)), rs.getInt(7),
                            rs.getDouble(8), rs.getDouble(9)));
                }
            }
        }
        Map<Integer, List<RenglonInsumo>> ins = new HashMap<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT d.idActividadesDistribuibles, d.idInsumosDistribuibles, "
                + "d.idInsumos, i.Nombre, d.Documento, d.Cantidad, d.Precio FROM insumos_distribuibles d "
                + "JOIN actividades_distribuibles ad ON ad.idActividadesDistribuibles = d.idActividadesDistribuibles "
                + "JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "WHERE " + filtro + " ORDER BY i.Nombre, d.idInsumosDistribuibles")) {
            parametros(ps, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ins.computeIfAbsent(rs.getInt(1), k -> new ArrayList<>()).add(new RenglonInsumo(rs.getInt(2),
                            rs.getInt(3), rs.getString(4), texto(rs.getString(5)), rs.getDouble(6), rs.getDouble(7)));
                }
            }
        }
        Map<Integer, List<RenglonServicio>> srv = new HashMap<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT d.idActividadesDistribuibles, d.idServiciosDistribuibles, "
                + "d.idInsumos, i.Nombre, d.Documento, d.Cantidad, d.Costo, d.FechaIniServicio, d.FechaFinServicio "
                + "FROM servicios_distribuibles d "
                + "JOIN actividades_distribuibles ad ON ad.idActividadesDistribuibles = d.idActividadesDistribuibles "
                + "JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "WHERE " + filtro + " ORDER BY i.Nombre, d.idServiciosDistribuibles")) {
            parametros(ps, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date i = rs.getDate(8);
                    Date f = rs.getDate(9);
                    srv.computeIfAbsent(rs.getInt(1), k -> new ArrayList<>()).add(new RenglonServicio(rs.getInt(2),
                            rs.getInt(3), rs.getString(4), texto(rs.getString(5)), rs.getDouble(6), rs.getDouble(7),
                            i == null ? null : i.toLocalDate(), f == null ? null : f.toLocalDate()));
                }
            }
        }
        Set<Integer> ids = new HashSet<>(mo.keySet());
        ids.addAll(ins.keySet());
        ids.addAll(srv.keySet());
        Map<Integer, GastoActividad> r = new HashMap<>();
        for (int id : ids) {
            r.put(id, new GastoActividad(mo.getOrDefault(id, List.of()), ins.getOrDefault(id, List.of()),
                    srv.getOrDefault(id, List.of())));
        }
        return r;
    }

    static void parametros(PreparedStatement ps, Object... p) throws SQLException {
        for (int i = 0; i < p.length; i++) {
            if (p[i] instanceof java.time.LocalDate d) {
                ps.setDate(i + 1, Date.valueOf(d));
            } else {
                ps.setObject(i + 1, p[i]);
            }
        }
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
