package mx.sicra.core.actividades;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/** {@link CategoriasRepositorio} sobre MySQL (catinversion, actividades y las tablas que usan actividades). */
public class CategoriasDAO implements CategoriasRepositorio {

    /** Usos de cada actividad (una fila por actividad que se usó). */
    private static final String USOS = "(SELECT a.idActividades, "
            + " (SELECT COUNT(*) FROM actividadmelgas m WHERE m.idActividades = a.idActividades) AS ev, "
            + " (SELECT COUNT(*) FROM actividades_distribuibles d WHERE d.idActividades = a.idActividades) AS di, "
            + " (SELECT COUNT(*) FROM movil_actividad_reportada r WHERE r.idActividades = a.idActividades) AS mo, "
            + " GREATEST(COALESCE((SELECT MAX(m.FechaActividad) FROM actividadmelgas m WHERE m.idActividades = a.idActividades), '1000-01-01'), "
            + "          COALESCE((SELECT MAX(d.FechaActividad) FROM actividades_distribuibles d WHERE d.idActividades = a.idActividades), '1000-01-01')) AS ult "
            + " FROM actividades a) u ";

    private static final String SELECT_CAT = "SELECT k.idCatInversion, k.NombreCat, k.Descripcion, k.Distribuible, "
            + "k.StatusActivo, COUNT(a.idActividades), COALESCE(SUM(a.StatusActivo = 1), 0), "
            + "COALESCE(SUM(u.ev + u.di + u.mo), 0) "
            + "FROM catinversion k LEFT JOIN actividades a ON a.idCatInversion = k.idCatInversion "
            + "LEFT JOIN " + USOS + "ON u.idActividades = a.idActividades ";

    private static final String SELECT_ACT = "SELECT a.idActividades, a.NombreActividad, a.Descripcion, "
            + "a.idCatInversion, k.NombreCat, a.StatusActivo, u.ev, u.di, u.mo, u.ult "
            + "FROM actividades a JOIN catinversion k ON k.idCatInversion = a.idCatInversion "
            + "JOIN " + USOS + "ON u.idActividades = a.idActividades ";

    private final ProveedorConexion conexiones;

    public CategoriasDAO() {
        this(ProveedorConexion.POOL);
    }

    public CategoriasDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<Categoria> categorias() throws SQLException {
        return consultarCategorias("GROUP BY k.idCatInversion ORDER BY k.NombreCat, k.idCatInversion");
    }

    @Override
    public Optional<Categoria> buscarCategoria(int id) throws SQLException {
        return consultarCategorias("WHERE k.idCatInversion = ? GROUP BY k.idCatInversion", id).stream().findFirst();
    }

    @Override
    public List<Actividad> actividades() throws SQLException {
        return consultarActividades("ORDER BY k.NombreCat, a.NombreActividad, a.idActividades");
    }

    @Override
    public Optional<Actividad> buscarActividad(int id) throws SQLException {
        return consultarActividades("WHERE a.idActividades = ?", id).stream().findFirst();
    }

    private List<Categoria> consultarCategorias(String resto, Object... params) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = preparar(c, SELECT_CAT + resto, params);
             ResultSet rs = ps.executeQuery()) {
            List<Categoria> l = new ArrayList<>();
            while (rs.next()) {
                l.add(new Categoria(rs.getInt(1), new DatosCategoria(rs.getString(2), texto(rs.getString(3)),
                        rs.getInt(4) == 1), rs.getInt(5) == 1, rs.getInt(6), rs.getInt(7), rs.getInt(8)));
            }
            return l;
        }
    }

    private List<Actividad> consultarActividades(String resto, Object... params) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = preparar(c, SELECT_ACT + resto, params);
             ResultSet rs = ps.executeQuery()) {
            List<Actividad> l = new ArrayList<>();
            while (rs.next()) {
                Date ult = rs.getDate(10);
                l.add(new Actividad(rs.getInt(1), new DatosActividad(rs.getString(2), texto(rs.getString(3)),
                        rs.getInt(4)), rs.getString(5), rs.getInt(6) == 1, rs.getInt(7), rs.getInt(8), rs.getInt(9),
                        ult == null || ult.toLocalDate().getYear() <= 1000 ? null : ult.toLocalDate()));
            }
            return l;
        }
    }

    private static PreparedStatement preparar(Connection c, String sql, Object... params) throws SQLException {
        PreparedStatement ps = c.prepareStatement(sql);
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
        return ps;
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    @Override
    public int insertarCategoria(DatosCategoria d) throws SQLException {
        return insertar("INSERT INTO catinversion (NombreCat, Descripcion, StatusActivo, Distribuible) VALUES (?, ?, 1, ?)",
                d.nombre(), d.descripcion(), d.distribuible() ? 1 : 0);
    }

    @Override
    public void actualizarCategoria(int id, DatosCategoria d) throws SQLException {
        ejecutar("UPDATE catinversion SET NombreCat = ?, Descripcion = ?, Distribuible = ? WHERE idCatInversion = ?",
                d.nombre(), d.descripcion(), d.distribuible() ? 1 : 0, id);
    }

    @Override
    public void cambiarActivoCategoria(int id, boolean activo, boolean conActividades) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = preparar(c, "UPDATE catinversion SET StatusActivo = ? WHERE idCatInversion = ?",
                        activo ? 1 : 0, id)) {
                    ps.executeUpdate();
                }
                if (conActividades) {
                    try (PreparedStatement ps = preparar(c, "UPDATE actividades SET StatusActivo = ? WHERE idCatInversion = ?",
                            activo ? 1 : 0, id)) {
                        ps.executeUpdate();
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    @Override
    public void borrarCategoria(int id) throws SQLException {
        ejecutar("DELETE FROM catinversion WHERE idCatInversion = ?", id);
    }

    @Override
    public int insertarActividad(DatosActividad d) throws SQLException {
        return insertar("INSERT INTO actividades (idCatInversion, NombreActividad, Descripcion, StatusActivo) VALUES (?, ?, ?, 1)",
                d.idCategoria(), d.nombre(), d.descripcion());
    }

    @Override
    public void actualizarActividad(int id, DatosActividad d) throws SQLException {
        ejecutar("UPDATE actividades SET idCatInversion = ?, NombreActividad = ?, Descripcion = ? WHERE idActividades = ?",
                d.idCategoria(), d.nombre(), d.descripcion(), id);
    }

    @Override
    public void cambiarActivoActividad(int id, boolean activo) throws SQLException {
        ejecutar("UPDATE actividades SET StatusActivo = ? WHERE idActividades = ?", activo ? 1 : 0, id);
    }

    @Override
    public void borrarActividad(int id) throws SQLException {
        ejecutar("DELETE FROM actividades WHERE idActividades = ?", id);
    }

    private void ejecutar(String sql, Object... params) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = preparar(c, sql, params)) {
            ps.executeUpdate();
        }
    }

    private int insertar(String sql, Object... params) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                k.next();
                return k.getInt(1);
            }
        }
    }
}
