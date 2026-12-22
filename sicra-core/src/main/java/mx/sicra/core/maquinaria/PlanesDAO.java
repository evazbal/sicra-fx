package mx.sicra.core.maquinaria;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/** {@link PlanesRepositorio} sobre MySQL (V71, V73). */
public class PlanesDAO implements PlanesRepositorio {

    private static final String PLAN = "SELECT p.idPlan, p.idMaquinaria, p.idServicio, p.intervaloUso, "
            + "p.intervaloMeses, p.margenUso, p.margenDias, p.fechaBase, p.lecturaBase, p.Activo, s.Nombre, s.Activo, "
            + "(SELECT COUNT(*) FROM maquinaria_mantenimiento t WHERE t.idMaquinaria = p.idMaquinaria "
            + "  AND t.idServicio = p.idServicio) "
            + "FROM maquinaria_plan_mtto p JOIN catalogo_servicio_mtto s ON s.idServicio = p.idServicio ";

    private static final String PERFIL = "SELECT f.idPerfil, f.Nombre, f.Descripcion, f.AplicaA, f.Activo, "
            + "(SELECT COUNT(*) FROM maquinaria_perfil_detalle d WHERE d.idPerfil = f.idPerfil) "
            + "FROM maquinaria_perfil_mtto f ";

    private final ProveedorConexion conexiones;

    public PlanesDAO() {
        this(ProveedorConexion.POOL);
    }

    public PlanesDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    // ------------------------------------------------------------------ planes

    @Override
    public List<PlanMtto> planes(int idMaquinaria) throws SQLException {
        return planes(PLAN + "WHERE p.idMaquinaria = ? ORDER BY s.Nombre", idMaquinaria);
    }

    @Override
    public Optional<PlanMtto> plan(int id) throws SQLException {
        return planes(PLAN + "WHERE p.idPlan = ?", id).stream().findFirst();
    }

    private List<PlanMtto> planes(String sql, int p) throws SQLException {
        List<PlanMtto> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, p);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Date fb = rs.getDate(8);
                    DatosPlan d = new DatosPlan(rs.getInt(3), new CriterioMtto(decimal(rs, 4), entero(rs, 5),
                            decimal(rs, 6), entero(rs, 7)), fb == null ? null : fb.toLocalDate(), decimal(rs, 9),
                            rs.getInt(10) == 1);
                    l.add(new PlanMtto(rs.getInt(1), rs.getInt(2), d, rs.getString(11), rs.getInt(12) == 1,
                            rs.getInt(13)));
                }
            }
        }
        return l;
    }

    @Override
    public List<Integer> insertarPlanes(int idMaquinaria, List<DatosPlan> planes) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO maquinaria_plan_mtto (idMaquinaria, "
                    + "idServicio, intervaloUso, intervaloMeses, margenUso, margenDias, fechaBase, lecturaBase, Activo) "
                    + "VALUES (?,?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                for (DatosPlan d : planes) {
                    ps.setInt(1, idMaquinaria);
                    enlazarPlan(ps, 2, d);
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        ids.add(k.next() ? k.getInt(1) : 0);
                    }
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
        return ids;
    }

    @Override
    public void actualizarPlan(int id, DatosPlan d) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE maquinaria_plan_mtto "
                + "SET idServicio = ?, intervaloUso = ?, intervaloMeses = ?, margenUso = ?, margenDias = ?, "
                + "fechaBase = ?, lecturaBase = ?, Activo = ? WHERE idPlan = ?")) {
            enlazarPlan(ps, 1, d);
            ps.setInt(9, id);
            ps.executeUpdate();
        }
    }

    private static void enlazarPlan(PreparedStatement ps, int i, DatosPlan d) throws SQLException {
        ps.setInt(i, d.idServicio());
        enlazarCriterio(ps, i + 1, d.criterio());
        fecha(ps, i + 5, d.fechaBase());
        decimal(ps, i + 6, d.lecturaBase());
        ps.setInt(i + 7, d.activo() ? 1 : 0);
    }

    @Override
    public void borrarPlan(int id) throws SQLException {
        ejecutar("DELETE FROM maquinaria_plan_mtto WHERE idPlan = ?", id);
    }

    @Override
    public int mantenimientos(int idMaquinaria, int idServicio) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM maquinaria_mantenimiento WHERE idMaquinaria = ? AND idServicio = ?")) {
            ps.setInt(1, idMaquinaria);
            ps.setInt(2, idServicio);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // ------------------------------------------------------------------ alertas

    @Override
    public List<AlertaMtto> referencias(int idEmpresa) throws SQLException {
        String sql = "SELECT p.idPlan, m.idMaquinaria, m.NoEconomico, m.Marca, m.Modelo, m.UnidadUso, s.Nombre, "
                + "p.intervaloUso, p.intervaloMeses, p.margenUso, p.margenDias, p.fechaBase, p.lecturaBase, "
                + "(SELECT MAX(t.Fecha) FROM maquinaria_mantenimiento t "
                + "  WHERE t.idMaquinaria = p.idMaquinaria AND t.idServicio = p.idServicio), "
                + "(SELECT t2.LecturaAlMtto FROM maquinaria_mantenimiento t2 "
                + "  WHERE t2.idMaquinaria = p.idMaquinaria AND t2.idServicio = p.idServicio "
                + "  ORDER BY t2.Fecha DESC, t2.idMantenimiento DESC LIMIT 1), "
                + "(SELECT l.LecturaAcumulada FROM maquinaria_lectura l "
                + "  WHERE l.idMaquinaria = p.idMaquinaria ORDER BY l.Fecha DESC LIMIT 1) "
                + "FROM maquinaria_plan_mtto p "
                + "JOIN maquinaria m ON m.idMaquinaria = p.idMaquinaria "
                + "JOIN catalogo_servicio_mtto s ON s.idServicio = p.idServicio "
                + "WHERE m.idempresa = ? AND p.Activo = 1 AND m.Estatus <> 'BAJA'";
        List<AlertaMtto> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String ne = rs.getString(3);
                    String equipo = ("(" + ne + ") " + texto(rs.getString(4)) + " " + texto(rs.getString(5))).trim();
                    UnidadUso u = UnidadUso.valueOf(rs.getString(6));
                    CriterioMtto cr = new CriterioMtto(decimal(rs, 8), entero(rs, 9), decimal(rs, 10), entero(rs, 11));
                    // Referencia: el último mantenimiento del servicio manda; si no hay, la base del plan.
                    Date fMtto = rs.getDate(14), fBase = rs.getDate(12);
                    Double lMtto = decimal(rs, 15), lBase = decimal(rs, 13);
                    boolean porMtto = fMtto != null;
                    LocalDate fRef = porMtto ? fMtto.toLocalDate() : fBase == null ? null : fBase.toLocalDate();
                    Double lRef = porMtto && lMtto != null ? lMtto : lBase;
                    l.add(new AlertaMtto(rs.getInt(1), rs.getInt(2), ne, equipo, rs.getString(7), u, cr, fRef, lRef,
                            porMtto, decimal(rs, 16), null));
                }
            }
        }
        return l;
    }

    // ------------------------------------------------------------------ perfiles

    @Override
    public List<PerfilMtto> perfiles() throws SQLException {
        return perfiles(PERFIL + "ORDER BY f.Nombre");
    }

    @Override
    public Optional<PerfilMtto> perfil(int id) throws SQLException {
        return perfiles(PERFIL + "WHERE f.idPerfil = ?", id).stream().findFirst();
    }

    @Override
    public Optional<PerfilMtto> perfilPorNombre(String nombre) throws SQLException {
        return perfiles(PERFIL + "WHERE UPPER(TRIM(f.Nombre)) = UPPER(TRIM(?))", nombre).stream().findFirst();
    }

    private List<PerfilMtto> perfiles(String sql, Object... p) throws SQLException {
        List<PerfilMtto> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) {
                ps.setObject(i + 1, p[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new PerfilMtto(rs.getInt(1), new DatosPerfil(rs.getString(2), texto(rs.getString(3)),
                            AplicaA.valueOf(rs.getString(4)), rs.getInt(5) == 1), rs.getInt(6)));
                }
            }
        }
        return l;
    }

    @Override
    public int insertarPerfil(DatosPerfil d, List<RenglonPerfil> renglones) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int id;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO maquinaria_perfil_mtto (Nombre, "
                        + "Descripcion, AplicaA, Activo) VALUES (?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                    enlazarPerfil(ps, d);
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        id = k.next() ? k.getInt(1) : 0;
                    }
                }
                try (PreparedStatement ps = c.prepareStatement(RENGLON_INSERT)) {
                    for (RenglonPerfil r : renglones) {
                        ps.setInt(1, id);
                        ps.setInt(2, r.idServicio());
                        enlazarCriterio(ps, 3, r.criterio());
                        ps.executeUpdate();
                    }
                }
                c.commit();
                return id;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    private static final String RENGLON_INSERT = "INSERT INTO maquinaria_perfil_detalle (idPerfil, idServicio, "
            + "intervaloUso, intervaloMeses, margenUso, margenDias) VALUES (?,?,?,?,?,?)";

    private static void enlazarPerfil(PreparedStatement ps, DatosPerfil d) throws SQLException {
        ps.setString(1, d.nombre());
        ps.setString(2, d.descripcion());
        ps.setString(3, d.aplicaA().name());
        ps.setInt(4, d.activo() ? 1 : 0);
    }

    @Override
    public void actualizarPerfil(int id, DatosPerfil d) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE maquinaria_perfil_mtto SET Nombre = ?, Descripcion = ?, AplicaA = ?, Activo = ? "
                        + "WHERE idPerfil = ?")) {
            enlazarPerfil(ps, d);
            ps.setInt(5, id);
            ps.executeUpdate();
        }
    }

    @Override
    public void borrarPerfil(int id) throws SQLException {
        ejecutar("DELETE FROM maquinaria_perfil_mtto WHERE idPerfil = ?", id);   // renglones: ON DELETE CASCADE
    }

    @Override
    public List<RenglonPerfil> renglones(int idPerfil) throws SQLException {
        List<RenglonPerfil> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT d.idPerfilDetalle, d.idPerfil, d.idServicio, s.Nombre, d.intervaloUso, d.intervaloMeses, "
                        + "d.margenUso, d.margenDias FROM maquinaria_perfil_detalle d "
                        + "JOIN catalogo_servicio_mtto s ON s.idServicio = d.idServicio "
                        + "WHERE d.idPerfil = ? ORDER BY s.Nombre")) {
            ps.setInt(1, idPerfil);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new RenglonPerfil(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getString(4),
                            new CriterioMtto(decimal(rs, 5), entero(rs, 6), decimal(rs, 7), entero(rs, 8))));
                }
            }
        }
        return l;
    }

    @Override
    public int insertarRenglon(int idPerfil, int idServicio, CriterioMtto cr) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(RENGLON_INSERT, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idPerfil);
            ps.setInt(2, idServicio);
            enlazarCriterio(ps, 3, cr);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                return k.next() ? k.getInt(1) : 0;
            }
        }
    }

    @Override
    public void actualizarRenglon(int id, int idServicio, CriterioMtto cr) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE maquinaria_perfil_detalle SET idServicio = ?, intervaloUso = ?, intervaloMeses = ?, "
                        + "margenUso = ?, margenDias = ? WHERE idPerfilDetalle = ?")) {
            ps.setInt(1, idServicio);
            enlazarCriterio(ps, 2, cr);
            ps.setInt(6, id);
            ps.executeUpdate();
        }
    }

    @Override
    public void borrarRenglon(int id) throws SQLException {
        ejecutar("DELETE FROM maquinaria_perfil_detalle WHERE idPerfilDetalle = ?", id);
    }

    // ------------------------------------------------------------------ apoyo

    private static void enlazarCriterio(PreparedStatement ps, int i, CriterioMtto c) throws SQLException {
        decimal(ps, i, c.intervaloUso());
        entero(ps, i + 1, c.intervaloMeses());
        decimal(ps, i + 2, c.margenUso());
        entero(ps, i + 3, c.margenDias());
    }

    private void ejecutar(String sql, int id) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private static void decimal(PreparedStatement ps, int i, Double v) throws SQLException {
        if (v == null) {
            ps.setNull(i, Types.DOUBLE);
        } else {
            ps.setDouble(i, v);
        }
    }

    private static void entero(PreparedStatement ps, int i, Integer v) throws SQLException {
        if (v == null) {
            ps.setNull(i, Types.INTEGER);
        } else {
            ps.setInt(i, v);
        }
    }

    private static void fecha(PreparedStatement ps, int i, LocalDate f) throws SQLException {
        if (f == null) {
            ps.setNull(i, Types.DATE);
        } else {
            ps.setDate(i, Date.valueOf(f));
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
