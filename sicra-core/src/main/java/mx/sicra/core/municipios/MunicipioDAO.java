package mx.sicra.core.municipios;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * {@link MunicipioRepositorio} sobre MySQL ({@code municipios}: idMunicipio, NombreMunicipio, idEstado →
 * {@code cat_estado}, desde V237). Consultas con parámetros. Lo usan por id {@code predios}, {@code personal},
 * {@code contratosrenta} y {@code estaciones_climaticas}.
 */
public class MunicipioDAO implements MunicipioRepositorio {

    private static final String SQL_BASE =
            "SELECT m.idMunicipio, m.NombreMunicipio, m.idEstado, e.Nombre AS Estado, e.Abreviatura, "
            + "(SELECT COUNT(*) FROM predios x WHERE x.idMunicipio = m.idMunicipio) AS predios, "
            + "(SELECT COUNT(*) FROM personal x WHERE x.idMunicipio = m.idMunicipio) AS personal, "
            + "(SELECT COUNT(*) FROM contratosrenta x WHERE x.idMunicipio = m.idMunicipio) AS contratos, "
            + "(SELECT COUNT(*) FROM estaciones_climaticas x WHERE x.idMunicipio = m.idMunicipio) AS estaciones "
            + "FROM municipios m LEFT JOIN cat_estado e ON e.idEstado = m.idEstado ";

    private final ProveedorConexion conexiones;

    public MunicipioDAO() {
        this(ProveedorConexion.POOL);
    }

    public MunicipioDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<Municipio> listar() throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_BASE + "ORDER BY m.NombreMunicipio, e.Nombre");
             ResultSet rs = ps.executeQuery()) {
            List<Municipio> l = new ArrayList<>();
            while (rs.next()) {
                l.add(leer(rs));
            }
            return l;
        }
    }

    @Override
    public Optional<Municipio> buscar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_BASE + "WHERE m.idMunicipio = ?")) {
            ps.setInt(1, id);
            return uno(ps);
        }
    }

    @Override
    public Optional<Municipio> buscarPorNombre(int idEstado, String nombre) throws SQLException {
        // La columna es utf8mb4_general_ci: "=" ya no distingue mayúsculas ni acentos.
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     SQL_BASE + "WHERE m.idEstado = ? AND m.NombreMunicipio = ? LIMIT 1")) {
            ps.setInt(1, idEstado);
            ps.setString(2, nombre);
            return uno(ps);
        }
    }

    @Override
    public List<Estado> estados() throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT idEstado, Nombre, Abreviatura FROM cat_estado ORDER BY Nombre");
             ResultSet rs = ps.executeQuery()) {
            List<Estado> l = new ArrayList<>();
            while (rs.next()) {
                l.add(new Estado(rs.getInt(1), rs.getString(2), rs.getString(3)));
            }
            return l;
        }
    }

    @Override
    public boolean existeEstado(int idEstado) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return contar(c, "SELECT COUNT(*) FROM cat_estado WHERE idEstado = ?", idEstado) > 0;
        }
    }

    @Override
    public int insertar(DatosMunicipio d) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO municipios (NombreMunicipio, idEstado) VALUES (?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, d.nombre());
            ps.setInt(2, d.idEstado());
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("La base de datos no devolvió el id del municipio nuevo");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public void actualizar(int id, DatosMunicipio d) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE municipios SET NombreMunicipio = ?, idEstado = ? WHERE idMunicipio = ?")) {
            ps.setString(1, d.nombre());
            ps.setInt(2, d.idEstado());
            ps.setInt(3, id);
            ps.executeUpdate();
        }
    }

    @Override
    public UsosMunicipio usos(int id) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return new UsosMunicipio(
                    contar(c, "SELECT COUNT(*) FROM predios WHERE idMunicipio = ?", id),
                    contar(c, "SELECT COUNT(*) FROM personal WHERE idMunicipio = ?", id),
                    contar(c, "SELECT COUNT(*) FROM contratosrenta WHERE idMunicipio = ?", id),
                    contar(c, "SELECT COUNT(*) FROM estaciones_climaticas WHERE idMunicipio = ?", id));
        }
    }

    @Override
    public void borrar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("DELETE FROM municipios WHERE idMunicipio = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------ utilidades

    private static Optional<Municipio> uno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
        }
    }

    private static Municipio leer(ResultSet rs) throws SQLException {
        int idEstado = rs.getInt("idEstado");
        Integer idEstadoONulo = rs.wasNull() ? null : idEstado;
        return new Municipio(rs.getInt("idMunicipio"), rs.getString("NombreMunicipio"), idEstadoONulo,
                rs.getString("Estado"), rs.getString("Abreviatura"),
                new UsosMunicipio(rs.getInt("predios"), rs.getInt("personal"), rs.getInt("contratos"),
                        rs.getInt("estaciones")));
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
