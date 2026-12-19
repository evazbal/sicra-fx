package mx.sicra.core.variedades;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * {@link VariedadRepositorio} sobre MySQL. Consultas con parámetros; las escrituras de varias tablas en UNA
 * transacción.
 */
public class VariedadDAO implements VariedadRepositorio {

    private static final String SQL_BASE =
            "SELECT v.idVariedad, v.Nombre, v.idCultivo, cc.Nombre AS Cultivo, v.Tipo, v.Obtentor, v.DiasAMadurez, "
            + "(SELECT COUNT(*) FROM melgas m WHERE m.idVariedad = v.idVariedad) AS melgas "
            + "FROM variedades v LEFT JOIN cat_cultivo cc ON cc.idCultivo = v.idCultivo ";

    private final ProveedorConexion conexiones;

    public VariedadDAO() {
        this(ProveedorConexion.POOL);
    }

    public VariedadDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<Variedad> listar(Integer idCultivo) throws SQLException {
        String sql = SQL_BASE + (idCultivo != null ? "WHERE v.idCultivo = ? " : "") + "ORDER BY cc.Nombre, v.Nombre";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (idCultivo != null) {
                ps.setInt(1, idCultivo);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Variedad> l = new ArrayList<>();
                while (rs.next()) {
                    l.add(leer(rs));
                }
                return l;
            }
        }
    }

    @Override
    public Optional<Variedad> buscar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_BASE + "WHERE v.idVariedad = ?")) {
            ps.setInt(1, id);
            return uno(ps);
        }
    }

    @Override
    public Optional<Variedad> buscarPorNombre(int idCultivo, String nombre) throws SQLException {
        // La columna es utf8mb4_general_ci: "=" ya no distingue mayúsculas.
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_BASE + "WHERE v.idCultivo = ? AND v.Nombre = ? LIMIT 1")) {
            ps.setInt(1, idCultivo);
            ps.setString(2, nombre);
            return uno(ps);
        }
    }

    @Override
    public boolean existeCultivo(int idCultivo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return contar(c, "SELECT COUNT(*) FROM cat_cultivo WHERE idCultivo = ?", idCultivo) > 0;
        }
    }

    @Override
    public int insertar(DatosVariedad d) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("INSERT INTO variedades (Nombre, idCultivo, Tipo, Obtentor, "
                     + "DiasAMadurez) VALUES (?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            poner(ps, d);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("La base de datos no devolvió el id de la variedad nueva");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public void actualizar(int id, DatosVariedad datos) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                actualizar(c, id, datos);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /** Sobre una conexión con transacción ABIERTA (no confirma). */
    void actualizar(Connection c, int id, DatosVariedad d) throws SQLException {
        String anterior;
        try (PreparedStatement ps = c.prepareStatement("SELECT Nombre FROM variedades WHERE idVariedad = ? FOR UPDATE")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ErrorNegocio("La variedad ya no existe; otro usuario pudo haberla borrado.");
                }
                anterior = rs.getString(1);
            }
        }
        try (PreparedStatement ps = c.prepareStatement("UPDATE variedades SET Nombre = ?, idCultivo = ?, Tipo = ?, "
                + "Obtentor = ?, DiasAMadurez = ? WHERE idVariedad = ?")) {
            poner(ps, d);
            ps.setInt(6, id);
            ps.executeUpdate();
        }
        if (!anterior.equals(d.nombre())) {
            // prognut.Variedad es texto libre: solo se corrigen los programas con EXACTAMENTE el nombre anterior
            // ("MD2 Y CAYENA" no se toca). BINARY: exacto, también en mayúsculas.
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE prognut SET Variedad = ? WHERE Variedad = BINARY ?")) {
                ps.setString(1, d.nombre());
                ps.setString(2, anterior);
                ps.executeUpdate();
            }
        }
    }

    @Override
    public UsosVariedad usos(int id) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return usos(c, id);
        }
    }

    UsosVariedad usos(Connection c, int id) throws SQLException {
        return new UsosVariedad(
                contar(c, "SELECT COUNT(*) FROM melgas WHERE idVariedad = ?", id),
                contar(c, "SELECT COUNT(*) FROM cat_etapa_cultivo WHERE idVariedad = ?", id),
                contar(c, "SELECT COUNT(*) FROM prognut p JOIN variedades v ON p.Variedad = BINARY v.Nombre "
                        + "WHERE v.idVariedad = ?", id));
    }

    @Override
    public void borrar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("DELETE FROM variedades WHERE idVariedad = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------ utilidades

    private static void poner(PreparedStatement ps, DatosVariedad d) throws SQLException {
        ps.setString(1, d.nombre());
        ps.setInt(2, d.idCultivo());
        ps.setString(3, d.tipo().name());
        if (d.obtentor() == null) {
            ps.setNull(4, Types.VARCHAR);
        } else {
            ps.setString(4, d.obtentor());
        }
        if (d.diasAMadurez() == null) {
            ps.setNull(5, Types.INTEGER);
        } else {
            ps.setInt(5, d.diasAMadurez());
        }
    }

    private static Optional<Variedad> uno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
        }
    }

    private static Variedad leer(ResultSet rs) throws SQLException {
        int dias = rs.getInt("DiasAMadurez");
        Integer diasONulo = rs.wasNull() ? null : dias;
        return new Variedad(rs.getInt("idVariedad"), rs.getString("Nombre"), rs.getInt("idCultivo"),
                rs.getString("Cultivo"), TipoVariedad.valueOf(rs.getString("Tipo")), rs.getString("Obtentor"),
                diasONulo, rs.getInt("melgas"));
    }

    private static int contar(Connection c, String sql, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }
}
