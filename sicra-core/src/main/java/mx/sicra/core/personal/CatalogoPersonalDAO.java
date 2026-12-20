package mx.sicra.core.personal;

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

/**
 * {@link CatalogoPersonalRepositorio} sobre MySQL: {@code personal} (StatusActivo 1/0) con {@code municipios}
 * + {@code cat_estado} y {@code grupotrabajo}. Participaciones: {@code manoobraactividad},
 * {@code manoobra_distribuible} y {@code movil_reporte_personal} (las tres con FK a personal). Con parámetros.
 */
public class CatalogoPersonalDAO implements CatalogoPersonalRepositorio {

    private static final String SELECT =
            "SELECT p.idEmpleado, p.Nombre, p.idMunicipio, "
            + "COALESCE(CONCAT(m.NombreMunicipio, IF(e.Abreviatura IS NULL, '', CONCAT(', ', e.Abreviatura))), ''), "
            + "COALESCE(p.Localidad, ''), p.TelParticular, p.TelContacto, p.RFC, p.CURP, p.IdGrupoTrabajo, "
            + "COALESCE(g.Nombre, ''), p.StatusActivo, "
            + "(SELECT COUNT(*) FROM manoobraactividad x WHERE x.idEmpleado = p.idEmpleado) "
            + "+ (SELECT COUNT(*) FROM manoobra_distribuible x WHERE x.idEmpleado = p.idEmpleado) "
            + "+ (SELECT COUNT(*) FROM movil_reporte_personal x WHERE x.idEmpleado = p.idEmpleado), "
            + "GREATEST(COALESCE((SELECT MAX(a.FechaActividad) FROM manoobraactividad x JOIN actividadmelgas a "
            + "  ON a.idActividadMelga = x.idActividadMelga WHERE x.idEmpleado = p.idEmpleado), '1000-01-01'), "
            + " COALESCE((SELECT MAX(a.FechaActividad) FROM manoobra_distribuible x JOIN actividades_distribuibles a "
            + "  ON a.idActividadesDistribuibles = x.idActividadesDistribuibles WHERE x.idEmpleado = p.idEmpleado), "
            + "  '1000-01-01')) "
            + "FROM personal p LEFT JOIN municipios m ON m.idMunicipio = p.idMunicipio "
            + "LEFT JOIN cat_estado e ON e.idEstado = m.idEstado "
            + "LEFT JOIN grupotrabajo g ON g.IdGrupoTrabajo = p.IdGrupoTrabajo ";

    private static final String SELECT_GRUPO =
            "SELECT g.IdGrupoTrabajo, COALESCE(g.Nombre, ''), "
            + "(SELECT COUNT(*) FROM personal p WHERE p.IdGrupoTrabajo = g.IdGrupoTrabajo AND p.StatusActivo = 1), "
            + "(SELECT COUNT(*) FROM personal p WHERE p.IdGrupoTrabajo = g.IdGrupoTrabajo AND p.StatusActivo <> 1) "
            + "FROM grupotrabajo g ";

    private final ProveedorConexion conexiones;

    public CatalogoPersonalDAO() {
        this(ProveedorConexion.POOL);
    }

    public CatalogoPersonalDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<FichaEmpleado> listar() throws SQLException {
        return fichas(SELECT + "ORDER BY p.Nombre, p.idEmpleado", null);
    }

    @Override
    public Optional<FichaEmpleado> buscar(int id) throws SQLException {
        return fichas(SELECT + "WHERE p.idEmpleado = ?", id).stream().findFirst();
    }

    @Override
    public List<FichaEmpleado> buscarPorNombre(String nombre) throws SQLException {
        return fichas(SELECT + "WHERE UPPER(p.Nombre) = UPPER(?) ORDER BY p.idEmpleado", nombre);
    }

    private List<FichaEmpleado> fichas(String sql, Object parametro) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (parametro != null) {
                ps.setObject(1, parametro);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<FichaEmpleado> l = new ArrayList<>();
                while (rs.next()) {
                    Date u = rs.getDate(14);
                    l.add(new FichaEmpleado(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getString(4),
                            rs.getString(5), vacioANull(rs.getString(6)), vacioANull(rs.getString(7)),
                            vacioANull(rs.getString(8)), vacioANull(rs.getString(9)), rs.getInt(10), rs.getString(11),
                            rs.getInt(12) == 1, rs.getInt(13),
                            u == null || u.toLocalDate().getYear() <= 1000 ? null : u.toLocalDate()));
                }
                return l;
            }
        }
    }

    @Override
    public int insertar(DatosEmpleado d) throws SQLException {
        String sql = "INSERT INTO personal (Nombre, idMunicipio, Localidad, TelParticular, TelContacto, RFC, CURP, "
                + "IdGrupoTrabajo, StatusActivo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 1)";
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            poner(ps, d);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("No se obtuvo el id del empleado nuevo");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public void actualizar(int id, DatosEmpleado d) throws SQLException {
        String sql = "UPDATE personal SET Nombre = ?, idMunicipio = ?, Localidad = ?, TelParticular = ?, "
                + "TelContacto = ?, RFC = ?, CURP = ?, IdGrupoTrabajo = ? WHERE idEmpleado = ?";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            poner(ps, d);
            ps.setInt(9, id);
            ps.executeUpdate();
        }
    }

    private static void poner(PreparedStatement ps, DatosEmpleado d) throws SQLException {
        ps.setString(1, d.nombre());
        ps.setInt(2, d.idMunicipio());
        ps.setString(3, d.localidad() == null ? "" : d.localidad());
        texto(ps, 4, d.telParticular());
        texto(ps, 5, d.telContacto());
        texto(ps, 6, d.rfc());
        texto(ps, 7, d.curp());
        ps.setInt(8, d.idGrupo());
    }

    private static void texto(PreparedStatement ps, int i, String v) throws SQLException {
        if (v == null || v.isBlank()) {
            ps.setNull(i, Types.VARCHAR);
        } else {
            ps.setString(i, v);
        }
    }

    private static String vacioANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @Override
    public void cambiarActivo(int id, boolean activo) throws SQLException {
        actualizarUno("UPDATE personal SET StatusActivo = ? WHERE idEmpleado = ?", activo ? 1 : 0, id);
    }

    @Override
    public void borrar(int id) throws SQLException {
        actualizarUno("DELETE FROM personal WHERE idEmpleado = ?", id);
    }

    @Override
    public boolean existeMunicipio(int idMunicipio) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM municipios WHERE idMunicipio = ?")) {
            ps.setInt(1, idMunicipio);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // ------------------------------------------------------------------ grupos

    @Override
    public List<ResumenGrupo> grupos() throws SQLException {
        return grupos(SELECT_GRUPO + "ORDER BY g.Nombre", null);
    }

    @Override
    public Optional<ResumenGrupo> buscarGrupo(int id) throws SQLException {
        return grupos(SELECT_GRUPO + "WHERE g.IdGrupoTrabajo = ?", id).stream().findFirst();
    }

    @Override
    public Optional<ResumenGrupo> buscarGrupoPorNombre(String nombre) throws SQLException {
        return grupos(SELECT_GRUPO + "WHERE UPPER(TRIM(g.Nombre)) = UPPER(?) ORDER BY g.IdGrupoTrabajo", nombre)
                .stream().findFirst();
    }

    private List<ResumenGrupo> grupos(String sql, Object parametro) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (parametro != null) {
                ps.setObject(1, parametro);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<ResumenGrupo> l = new ArrayList<>();
                while (rs.next()) {
                    l.add(new ResumenGrupo(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getInt(4)));
                }
                return l;
            }
        }
    }

    @Override
    public int insertarGrupo(String nombre) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO grupotrabajo (Nombre, Status) VALUES (?, 1)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, nombre);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("No se obtuvo el id del grupo nuevo");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public void renombrarGrupo(int id, String nombre) throws SQLException {
        actualizarUno("UPDATE grupotrabajo SET Nombre = ? WHERE IdGrupoTrabajo = ?", nombre, id);
    }

    @Override
    public void borrarGrupo(int id) throws SQLException {
        actualizarUno("DELETE FROM grupotrabajo WHERE IdGrupoTrabajo = ?", id);
    }

    private void actualizarUno(String sql, Object... parametros) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setObject(i + 1, parametros[i]);
            }
            ps.executeUpdate();
        }
    }
}
