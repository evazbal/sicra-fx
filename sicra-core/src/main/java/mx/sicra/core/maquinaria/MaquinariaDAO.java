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
import mx.sicra.core.datos.ProveedorConexion;

/** {@link MaquinariaRepositorio} sobre MySQL (V70-V76: maquinaria, lecturas, planes, mantenimientos, servicios). */
public class MaquinariaDAO implements MaquinariaRepositorio {

    private static final String EQUIPO = "SELECT m.idMaquinaria, m.idempresa, m.NoEconomico, m.Tipo, m.Marca, m.Modelo, "
            + "m.Anio, m.UnidadUso, m.Estatus, m.FechaAdquisicion, m.ValorAdquisicion, m.VidaUtilAnios, m.Observaciones, "
            + "(SELECT COUNT(*) FROM maquinaria_lectura l WHERE l.idMaquinaria = m.idMaquinaria), "
            + "(SELECT COUNT(*) FROM maquinaria_plan_mtto p WHERE p.idMaquinaria = m.idMaquinaria), "
            + "(SELECT COUNT(*) FROM maquinaria_plan_mtto p WHERE p.idMaquinaria = m.idMaquinaria "
            + "  AND p.intervaloUso IS NOT NULL), "
            + "(SELECT COUNT(*) FROM maquinaria_mantenimiento t WHERE t.idMaquinaria = m.idMaquinaria), "
            + "(SELECT COUNT(*) FROM actividades_distribuibles a WHERE a.idMaquinaria = m.idMaquinaria), "
            + "(SELECT l.LecturaAcumulada FROM maquinaria_lectura l WHERE l.idMaquinaria = m.idMaquinaria "
            + "  ORDER BY l.Fecha DESC, l.idLectura DESC LIMIT 1), "
            + "(SELECT MAX(l.Fecha) FROM maquinaria_lectura l WHERE l.idMaquinaria = m.idMaquinaria) "
            + "FROM maquinaria m ";

    private static final String SERVICIO = "SELECT s.idServicio, s.Nombre, s.Descripcion, s.AplicaA, s.Activo, "
            + "(SELECT COUNT(*) FROM maquinaria_plan_mtto p WHERE p.idServicio = s.idServicio), "
            + "(SELECT COUNT(*) FROM maquinaria_mantenimiento t WHERE t.idServicio = s.idServicio), "
            + "(SELECT COUNT(*) FROM maquinaria_perfil_detalle d WHERE d.idServicio = s.idServicio) "
            + "FROM catalogo_servicio_mtto s ";

    private final ProveedorConexion conexiones;

    public MaquinariaDAO() {
        this(ProveedorConexion.POOL);
    }

    public MaquinariaDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    // ------------------------------------------------------------------ equipos

    @Override
    public List<Equipo> equipos(int idEmpresa) throws SQLException {
        return equipos(EQUIPO + "WHERE m.idempresa = ? ORDER BY m.NoEconomico",
                idEmpresa);
    }

    @Override
    public Optional<Equipo> equipo(int id) throws SQLException {
        return equipos(EQUIPO + "WHERE m.idMaquinaria = ?", id).stream().findFirst();
    }

    @Override
    public Optional<Equipo> equipoPorNoEconomico(int idEmpresa, String noEconomico) throws SQLException {
        return equipos(EQUIPO + "WHERE m.idempresa = ? AND UPPER(TRIM(m.NoEconomico)) = UPPER(TRIM(?))",
                idEmpresa, noEconomico).stream().findFirst();
    }

    private List<Equipo> equipos(String sql, Object... p) throws SQLException {
        List<Equipo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            parametros(ps, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date adq = rs.getDate(10);
                    DatosEquipo d = new DatosEquipo(rs.getString(3), TipoEquipo.valueOf(rs.getString(4)),
                            texto(rs.getString(5)), texto(rs.getString(6)), entero(rs, 7),
                            UnidadUso.valueOf(rs.getString(8)), EstatusEquipo.valueOf(rs.getString(9)),
                            adq == null ? null : adq.toLocalDate(), decimal(rs, 11), entero(rs, 12),
                            texto(rs.getString(13)));
                    Date fl = rs.getDate(20);
                    l.add(new Equipo(rs.getInt(1), rs.getInt(2), d, rs.getInt(14), rs.getInt(15), rs.getInt(16),
                            rs.getInt(17), rs.getInt(18), decimal(rs, 19), fl == null ? null : fl.toLocalDate()));
                }
            }
        }
        return l;
    }

    @Override
    public int insertarEquipo(int idEmpresa, DatosEquipo d) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO maquinaria (NoEconomico, Tipo, Marca, Modelo, Anio, UnidadUso, Estatus, FechaAdquisicion, "
                + "ValorAdquisicion, VidaUtilAnios, Observaciones, idempresa) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            datos(ps, d);
            ps.setInt(12, idEmpresa);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                return k.next() ? k.getInt(1) : 0;
            }
        }
    }

    @Override
    public void actualizarEquipo(int id, DatosEquipo d) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE maquinaria SET NoEconomico=?, Tipo=?, Marca=?, Modelo=?, Anio=?, UnidadUso=?, Estatus=?, "
                + "FechaAdquisicion=?, ValorAdquisicion=?, VidaUtilAnios=?, Observaciones=? WHERE idMaquinaria=?")) {
            datos(ps, d);
            ps.setInt(12, id);
            ps.executeUpdate();
        }
    }

    private static void datos(PreparedStatement ps, DatosEquipo d) throws SQLException {
        ps.setString(1, d.noEconomico());
        ps.setString(2, d.tipo().name());
        ps.setString(3, d.marca());
        ps.setString(4, d.modelo());
        if (d.anio() == null) {
            ps.setNull(5, Types.INTEGER);
        } else {
            ps.setInt(5, d.anio());
        }
        ps.setString(6, d.unidad().name());
        ps.setString(7, d.estatus().name());
        ps.setDate(8, d.fechaAdquisicion() == null ? null : Date.valueOf(d.fechaAdquisicion()));
        if (d.valorAdquisicion() == null) {
            ps.setNull(9, Types.DECIMAL);
        } else {
            ps.setDouble(9, d.valorAdquisicion());
        }
        if (d.vidaUtilAnios() == null) {
            ps.setNull(10, Types.INTEGER);
        } else {
            ps.setInt(10, d.vidaUtilAnios());
        }
        ps.setString(11, d.observaciones());
    }

    @Override
    public void cambiarEstatus(int id, EstatusEquipo estatus) throws SQLException {
        actualizar("UPDATE maquinaria SET Estatus = ? WHERE idMaquinaria = ?", estatus.name(), id);
    }

    @Override
    public void borrarEquipo(int id) throws SQLException {
        actualizar("DELETE FROM maquinaria WHERE idMaquinaria = ?", id);
    }

    // ------------------------------------------------------------------ servicios

    @Override
    public List<ServicioMtto> servicios() throws SQLException {
        return servicios(SERVICIO + "ORDER BY s.Nombre");
    }

    @Override
    public Optional<ServicioMtto> servicio(int id) throws SQLException {
        return servicios(SERVICIO + "WHERE s.idServicio = ?", id).stream().findFirst();
    }

    @Override
    public Optional<ServicioMtto> servicioPorNombre(String nombre) throws SQLException {
        return servicios(SERVICIO + "WHERE UPPER(TRIM(s.Nombre)) = UPPER(TRIM(?))", nombre).stream().findFirst();
    }

    private List<ServicioMtto> servicios(String sql, Object... p) throws SQLException {
        List<ServicioMtto> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            parametros(ps, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new ServicioMtto(rs.getInt(1), new DatosServicio(rs.getString(2), texto(rs.getString(3)),
                            AplicaA.valueOf(rs.getString(4))), rs.getInt(5) == 1, rs.getInt(6), rs.getInt(7),
                            rs.getInt(8)));
                }
            }
        }
        return l;
    }

    @Override
    public int insertarServicio(DatosServicio d) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO catalogo_servicio_mtto (Nombre, Descripcion, AplicaA, Activo) VALUES (?,?,?,1)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, d.nombre());
            ps.setString(2, d.descripcion());
            ps.setString(3, d.aplicaA().name());
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                return k.next() ? k.getInt(1) : 0;
            }
        }
    }

    @Override
    public void actualizarServicio(int id, DatosServicio d) throws SQLException {
        actualizar("UPDATE catalogo_servicio_mtto SET Nombre = ?, Descripcion = ?, AplicaA = ? WHERE idServicio = ?",
                d.nombre(), d.descripcion(), d.aplicaA().name(), id);
    }

    @Override
    public void cambiarActivoServicio(int id, boolean activo) throws SQLException {
        actualizar("UPDATE catalogo_servicio_mtto SET Activo = ? WHERE idServicio = ?", activo ? 1 : 0, id);
    }

    @Override
    public void borrarServicio(int id) throws SQLException {
        actualizar("DELETE FROM catalogo_servicio_mtto WHERE idServicio = ?", id);
    }

    // ------------------------------------------------------------------ apoyo

    private void actualizar(String sql, Object... p) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            parametros(ps, p);
            ps.executeUpdate();
        }
    }

    private static void parametros(PreparedStatement ps, Object... p) throws SQLException {
        for (int i = 0; i < p.length; i++) {
            ps.setObject(i + 1, p[i]);
        }
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    private static Integer entero(ResultSet rs, int col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    private static Double decimal(ResultSet rs, int col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }
}
