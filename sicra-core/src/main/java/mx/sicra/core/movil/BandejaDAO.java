package mx.sicra.core.movil;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/** Lectura y escritura de la bandeja de reportes del móvil (tablas {@code movil_*}, V224-V231). */
public class BandejaDAO {

    private static final String UBICACION = "CONCAT(COALESCE(p.NombrePredio,'¿predio?'),' › ',COALESCE(l.NombreLote,"
            + "'¿lote?'),' › ',COALESCE(l.Ciclo,'¿ciclo?'),' › ',COALESCE(m.Identificacion,'¿melga?'))";
    private static final String REPORTE = "SELECT r.idReporte, r.FechaActividad, r.fechaReporte, u.NombreUsuario, "
            + "r.idMelga, IFNULL(m.idLote, 0), IFNULL(l.idProgNut, 0), " + UBICACION + ", r.idActividades, "
            + "a.NombreActividad, IFNULL(r.Boleta, 0), IFNULL(r.Observaciones, ''), r.estado, "
            + "IFNULL(r.motivoRechazo, ''), IFNULL(am.Status, 0), "
            + "(SELECT COUNT(*) FROM movil_reporte_insumo ri WHERE ri.idReporte = r.idReporte) "
            + "FROM movil_actividad_reportada r "
            + "JOIN usuarios u ON u.idUsuario = r.idUsuario "
            + "JOIN actividades a ON a.idActividades = r.idActividades "
            + "JOIN melgas m ON m.idMelga = r.idMelga "
            + "LEFT JOIN lotes l ON l.idLote = m.idLote "
            + "LEFT JOIN predios p ON p.idPredio = l.idPredio "
            + "LEFT JOIN actividadmelgas am ON am.idActividadMelga = r.idActividadMelga ";

    private final ProveedorConexion conexiones;

    public BandejaDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    /** El proveedor de conexiones de este DAO (dentro de una transacción: la misma conexión). */
    public ProveedorConexion conexion() {
        return conexiones;
    }

    // ------------------------------------------------------------------ lectura

    public List<ReporteCampo> listar(FiltroBandeja filtro) throws SQLException {
        String where = switch (filtro) {
            case CON_APLICADAS -> "WHERE r.estado IN ('PENDIENTE','VALIDADA') ";
            case TODAS -> "";
            default -> "WHERE r.estado = 'PENDIENTE' ";
        };
        List<ReporteCampo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(REPORTE + where
                + "ORDER BY r.FechaActividad DESC, r.fechaReporte DESC, r.idReporte DESC");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                l.add(reporte(rs));
            }
        }
        return l;
    }

    /** El reporte; con {@code apartar} lo bloquea hasta terminar la transacción (FOR UPDATE). */
    public Optional<ReporteCampo> reporte(int idReporte, boolean apartar) throws SQLException {
        if (apartar) {
            try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                    "SELECT idReporte FROM movil_actividad_reportada WHERE idReporte = ? FOR UPDATE")) {
                ps.setInt(1, idReporte);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                }
            }
        }
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                REPORTE + "WHERE r.idReporte = ?")) {
            ps.setInt(1, idReporte);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(reporte(rs)) : Optional.empty();
            }
        }
    }

    public List<MelgaReportada> melgas(int idReporte) throws SQLException {
        List<MelgaReportada> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT rm.idReporteMelga, rm.idMelga, " + UBICACION + ", IFNULL(m.Superficie, 0), "
                + "IFNULL(m.NoPlantas, 0), rm.proporcion FROM movil_reporte_melga rm "
                + "JOIN melgas m ON m.idMelga = rm.idMelga LEFT JOIN lotes l ON l.idLote = m.idLote "
                + "LEFT JOIN predios p ON p.idPredio = l.idPredio WHERE rm.idReporte = ? "
                + "ORDER BY m.Identificacion, rm.idReporteMelga")) {
            ps.setInt(1, idReporte);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new MelgaReportada(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getDouble(4),
                            rs.getInt(5), rs.getInt(6)));
                }
            }
        }
        return l;
    }

    public List<PersonaReportada> personas(int idReporte) throws SQLException {
        List<PersonaReportada> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT rp.idReportePersonal, rp.idEmpleado, pe.Nombre, IFNULL(rp.idInsumos, 0), "
                + "IFNULL(sal.Nombre, ''), IFNULL(rp.idPrecioInsumos, 0), IFNULL(pr.precio, 0), rp.jornales "
                + "FROM movil_reporte_personal rp JOIN personal pe ON pe.idEmpleado = rp.idEmpleado "
                + "LEFT JOIN insumos sal ON sal.idInsumos = rp.idInsumos "
                + "LEFT JOIN precioinsumos pr ON pr.idPrecioInsumos = rp.idPrecioInsumos "
                + "WHERE rp.idReporte = ? ORDER BY pe.Nombre, rp.idReportePersonal")) {
            ps.setInt(1, idReporte);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new PersonaReportada(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getInt(4),
                            rs.getString(5), rs.getInt(6), rs.getDouble(7), rs.getDouble(8)));
                }
            }
        }
        return l;
    }

    public List<InsumoReportado> insumos(int idReporte) throws SQLException {
        List<InsumoReportado> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT ri.idReporteInsumo, ri.idInsumos, i.Nombre, IFNULL(u.Abreviatura, ''), IFNULL(ri.idPrecio, 0), "
                + "IFNULL(pr.precio, 0), ri.Cantidad, IFNULL(i.Fabricante, ''), IFNULL(i.IActivo, ''), "
                + "IFNULL(i.Categoria, ''), IFNULL(ri.Observacion, '') FROM movil_reporte_insumo ri "
                + "JOIN insumos i ON i.idInsumos = ri.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "LEFT JOIN precioinsumos pr ON pr.idPrecioInsumos = ri.idPrecio "
                + "WHERE ri.idReporte = ? ORDER BY i.Nombre, ri.idReporteInsumo")) {
            ps.setInt(1, idReporte);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new InsumoReportado(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4),
                            rs.getInt(5), rs.getDouble(6), rs.getDouble(7), rs.getString(8), rs.getString(9),
                            rs.getString(10), rs.getString(11)));
                }
            }
        }
        return l;
    }

    public List<AplicacionReportada> aplicaciones(int idReporte) throws SQLException {
        List<AplicacionReportada> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT ra.idReporteAplicacion, ra.idAplicaciones, IFNULL(a.Descripcion, ''), a.Fecha, ra.unidades "
                + "FROM movil_reporte_aplicacion ra JOIN aplicaciones a ON a.idAplicaciones = ra.idAplicaciones "
                + "WHERE ra.idReporte = ? ORDER BY a.Fecha, ra.idReporteAplicacion")) {
            ps.setInt(1, idReporte);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date f = rs.getDate(4);
                    l.add(new AplicacionReportada(rs.getInt(1), rs.getInt(2), rs.getString(3),
                            f == null ? null : f.toLocalDate(), rs.getDouble(5)));
                }
            }
        }
        return l;
    }

    // ------------------------------------------------------------------ escritura (dentro de la transacción)

    public void borrar(String tabla, String llave, int id) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "DELETE FROM " + tabla + " WHERE " + llave + " = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public void escribirMelga(int idReporte, MelgaReportada m) throws SQLException {
        if (m.id() <= 0) {
            ejecutar("INSERT INTO movil_reporte_melga (idReporte, idMelga, proporcion) VALUES (?, ?, ?)",
                    idReporte, m.idMelga(), m.porcentaje());
        } else {
            ejecutar("UPDATE movil_reporte_melga SET idMelga = ?, proporcion = ? WHERE idReporteMelga = ?",
                    m.idMelga(), m.porcentaje(), m.id());
        }
    }

    public void escribirPersona(int idReporte, PersonaReportada p) throws SQLException {
        String sql = p.id() <= 0
                ? "INSERT INTO movil_reporte_personal (idEmpleado, idInsumos, idPrecioInsumos, jornales, idReporte) "
                + "VALUES (?, ?, ?, ?, ?)"
                : "UPDATE movil_reporte_personal SET idEmpleado = ?, idInsumos = ?, idPrecioInsumos = ?, jornales = ? "
                + "WHERE idReportePersonal = ?";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, p.idEmpleado());
            entero(ps, 2, p.idSalario());
            entero(ps, 3, p.idPrecio());
            ps.setDouble(4, p.jornales());
            ps.setInt(5, p.id() <= 0 ? idReporte : p.id());
            ps.executeUpdate();
        }
    }

    public void escribirInsumo(int idReporte, InsumoReportado i) throws SQLException {
        String sql = i.id() <= 0
                ? "INSERT INTO movil_reporte_insumo (idInsumos, idPrecio, Cantidad, idReporte) VALUES (?, ?, ?, ?)"
                : "UPDATE movil_reporte_insumo SET idInsumos = ?, idPrecio = ?, Cantidad = ? WHERE idReporteInsumo = ?";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, i.idInsumo());
            entero(ps, 2, i.idPrecio());
            ps.setDouble(3, i.cantidad());
            ps.setInt(4, i.id() <= 0 ? idReporte : i.id());
            ps.executeUpdate();
        }
    }

    public void escribirAplicacion(int idReporte, AplicacionReportada a) throws SQLException {
        if (a.id() <= 0) {
            try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO movil_reporte_aplicacion (idReporte, idAplicaciones, unidades) VALUES (?, ?, ?)")) {
                ps.setInt(1, idReporte);
                ps.setInt(2, a.idAplicacion());
                ps.setDouble(3, a.unidades());
                ps.executeUpdate();
            }
        } else {
            try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                    "UPDATE movil_reporte_aplicacion SET idAplicaciones = ?, unidades = ? WHERE idReporteAplicacion = ?")) {
                ps.setInt(1, a.idAplicacion());
                ps.setDouble(2, a.unidades());
                ps.setInt(3, a.id());
                ps.executeUpdate();
            }
        }
    }

    /** Marca el reporte VALIDADA con la primera actividad creada y la boleta usada. */
    public void marcarValidado(int idReporte, int idActividadMelga, int boleta, int idValidador) throws SQLException {
        ejecutar("UPDATE movil_actividad_reportada SET estado = 'VALIDADA', idActividadMelga = ?, Boleta = ?, "
                + "validadaPor = ?, fechaValidacion = NOW() WHERE idReporte = ?", idActividadMelga, boleta,
                idValidador, idReporte);
    }

    /** Rechaza el reporte si sigue PENDIENTE; {@code false} si ya no lo estaba. */
    public boolean rechazar(int idReporte, String motivo, int idValidador) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE movil_actividad_reportada SET estado = 'RECHAZADA', motivoRechazo = ?, validadaPor = ?, "
                + "fechaValidacion = NOW() WHERE idReporte = ? AND estado = 'PENDIENTE'")) {
            ps.setString(1, motivo);
            ps.setInt(2, idValidador);
            ps.setInt(3, idReporte);
            return ps.executeUpdate() > 0;
        }
    }

    /** Último precio registrado del insumo: {idPrecioInsumos, precio}; {0, 0} sin precio. */
    public double[] ultimoPrecio(int idInsumo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idPrecioInsumos, precio FROM precioinsumos WHERE idInsumos = ? "
                + "ORDER BY fecha DESC, idPrecioInsumos DESC LIMIT 1")) {
            ps.setInt(1, idInsumo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new double[]{rs.getInt(1), rs.getDouble(2)} : new double[]{0, 0};
            }
        }
    }

    // ------------------------------------------------------------------ apoyo

    private void ejecutar(String sql, int... args) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) {
                ps.setInt(i + 1, args[i]);
            }
            ps.executeUpdate();
        }
    }

    private static void entero(PreparedStatement ps, int i, int v) throws SQLException {
        if (v > 0) {
            ps.setInt(i, v);
        } else {
            ps.setNull(i, Types.INTEGER);
        }
    }

    private static ReporteCampo reporte(ResultSet rs) throws SQLException {
        Date f = rs.getDate(2);
        Timestamp t = rs.getTimestamp(3);
        return new ReporteCampo(rs.getInt(1), f == null ? null : f.toLocalDate(),
                t == null ? null : t.toLocalDateTime(), rs.getString(4), rs.getInt(5), rs.getInt(6), rs.getInt(7),
                rs.getString(8), rs.getInt(9), rs.getString(10), rs.getInt(11), rs.getString(12),
                EstadoReporte.de(rs.getString(13)), rs.getString(14), rs.getInt(15), rs.getInt(16));
    }

}
