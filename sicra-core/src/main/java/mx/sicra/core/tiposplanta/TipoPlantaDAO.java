package mx.sicra.core.tiposplanta;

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

/**
 * {@link TipoPlantaRepositorio} sobre MySQL ({@code tipoplanta}: idTipoPlanta, NombreHijuelo, PesoMedio,
 * idCultivo). Consultas con parámetros. Ninguna otra tabla copia el nombre: renombrar no propaga nada.
 */
public class TipoPlantaDAO implements TipoPlantaRepositorio {

    private static final String SQL_BASE =
            "SELECT t.idTipoPlanta, t.NombreHijuelo, t.idCultivo, cc.Nombre AS Cultivo, t.PesoMedio, "
            + "(SELECT COUNT(*) FROM melgas m WHERE m.idTipoPlanta = t.idTipoPlanta) AS melgas "
            + "FROM tipoplanta t LEFT JOIN cat_cultivo cc ON cc.idCultivo = t.idCultivo ";

    private final ProveedorConexion conexiones;

    public TipoPlantaDAO() {
        this(ProveedorConexion.POOL);
    }

    public TipoPlantaDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<TipoPlanta> listar(Integer idCultivo) throws SQLException {
        String sql = SQL_BASE + (idCultivo != null ? "WHERE t.idCultivo = ? " : "")
                + "ORDER BY cc.Nombre, t.NombreHijuelo";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (idCultivo != null) {
                ps.setInt(1, idCultivo);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<TipoPlanta> l = new ArrayList<>();
                while (rs.next()) {
                    l.add(leer(rs));
                }
                return l;
            }
        }
    }

    @Override
    public Optional<TipoPlanta> buscar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_BASE + "WHERE t.idTipoPlanta = ?")) {
            ps.setInt(1, id);
            return uno(ps);
        }
    }

    @Override
    public Optional<TipoPlanta> buscarPorNombre(int idCultivo, String nombre) throws SQLException {
        // La columna es utf8mb4_general_ci: "=" ya no distingue mayúsculas.
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     SQL_BASE + "WHERE t.idCultivo = ? AND t.NombreHijuelo = ? LIMIT 1")) {
            ps.setInt(1, idCultivo);
            ps.setString(2, nombre);
            return uno(ps);
        }
    }

    @Override
    public boolean cultivoAdmiteTipoPlanta(int idCultivo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return contar(c, "SELECT COUNT(*) FROM cat_cultivo WHERE idCultivo = ? AND Activo = 1 "
                    + "AND RequiereTipoPlanta = 1", idCultivo) > 0;
        }
    }

    @Override
    public int insertar(DatosTipoPlanta d) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO tipoplanta (NombreHijuelo, idCultivo, PesoMedio) VALUES (?, ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            poner(ps, d);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("La base de datos no devolvió el id del tipo de planta nuevo");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public void actualizar(int id, DatosTipoPlanta d) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE tipoplanta SET NombreHijuelo = ?, idCultivo = ?, PesoMedio = ? WHERE idTipoPlanta = ?")) {
            poner(ps, d);
            ps.setInt(4, id);
            ps.executeUpdate();
        }
    }

    @Override
    public int melgas(int id) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return contar(c, "SELECT COUNT(*) FROM melgas WHERE idTipoPlanta = ?", id);
        }
    }

    @Override
    public void borrar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("DELETE FROM tipoplanta WHERE idTipoPlanta = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------ utilidades

    private static void poner(PreparedStatement ps, DatosTipoPlanta d) throws SQLException {
        ps.setString(1, d.nombre());
        ps.setInt(2, d.idCultivo());
        if (d.pesoMedio() == null) {
            ps.setNull(3, Types.FLOAT);
        } else {
            ps.setDouble(3, d.pesoMedio());
        }
    }

    private static Optional<TipoPlanta> uno(PreparedStatement ps) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
        }
    }

    private static TipoPlanta leer(ResultSet rs) throws SQLException {
        // PesoMedio es FLOAT: se redondea a 2 decimales para no mostrar 412.30000305.
        double peso = rs.getDouble("PesoMedio");
        Double pesoONulo = rs.wasNull() ? null : Math.round(peso * 100.0) / 100.0;
        String nombre = rs.getString("NombreHijuelo");
        return new TipoPlanta(rs.getInt("idTipoPlanta"), nombre == null ? "" : nombre, rs.getInt("idCultivo"),
                rs.getString("Cultivo"), pesoONulo, rs.getInt("melgas"));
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
