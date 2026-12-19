package mx.sicra.core.ciclos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * {@link CicloRepositorio} sobre MySQL. Todas las consultas con parámetros ({@code PreparedStatement});
 * las escrituras de varias tablas van en UNA transacción (todo o nada).
 */
public class CicloDAO implements CicloRepositorio {

    /** Ciclo + resumen de sus lotes (los ciclos sin lotes salen con 0). */
    private static final String SQL_RESUMEN =
            "SELECT c.idCiclos, c.NombreCiclo, COUNT(l.idLote) AS lotes, "
            + "COALESCE(SUM(l.StatusActivo = 1), 0) AS activos, COALESCE(SUM(l.Superficie), 0) AS superficie "
            + "FROM ciclos c LEFT JOIN lotes l ON l.idCiclo = c.idCiclos ";
    private static final String SQL_AGRUPAR = " GROUP BY c.idCiclos, c.NombreCiclo";

    /** Tablas de BioBalance que guardan id_ciclo sin llave foránea (bio_analisis_agua no lo lleva). */
    static final List<String> TABLAS_ANALISIS = List.of("bio_analisis_suelo",
            "bio_analisis_foliar", "bio_ecp", "bio_seguimiento_nutricional");

    private final ProveedorConexion conexiones;

    /** Con el pool de SiCRA. */
    public CicloDAO() {
        this(ProveedorConexion.POOL);
    }

    public CicloDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<Ciclo> listar() throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_RESUMEN + SQL_AGRUPAR + " ORDER BY c.NombreCiclo DESC");
             ResultSet rs = ps.executeQuery()) {
            List<Ciclo> ciclos = new ArrayList<>();
            while (rs.next()) {
                ciclos.add(leer(rs));
            }
            return ciclos;
        }
    }

    @Override
    public Optional<Ciclo> buscar(int id) throws SQLException {
        return uno("WHERE c.idCiclos = ?", ps -> ps.setInt(1, id));
    }

    @Override
    public Optional<Ciclo> buscarPorNombre(String nombre) throws SQLException {
        return uno("WHERE c.NombreCiclo = ?", ps -> ps.setString(1, nombre));
    }

    @Override
    public int insertar(String nombre) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("INSERT INTO ciclos (NombreCiclo) VALUES (?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, nombre);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("La base de datos no devolvió el id del ciclo nuevo");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public void renombrar(int id, String nombreNuevo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                renombrar(c, id, nombreNuevo);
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
     * El renombrado sobre una conexión con transacción ABIERTA (no confirma): ciclos, lotes.Ciclo y
     * prognut.Ciclo. Visible al paquete para probarlo dentro de una transacción que se revierte.
     */
    void renombrar(Connection c, int id, String nombreNuevo) throws SQLException {
        String anterior;
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT NombreCiclo FROM ciclos WHERE idCiclos = ? FOR UPDATE")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new ErrorNegocio("El ciclo ya no existe; otro usuario pudo haberlo borrado.");
                }
                anterior = rs.getString(1);
            }
        }
        actualizar(c, "UPDATE ciclos SET NombreCiclo = ? WHERE idCiclos = ?", nombreNuevo, id);
        actualizar(c, "UPDATE lotes SET Ciclo = ? WHERE idCiclo = ?", nombreNuevo, id);
        // prognut se liga al ciclo SOLO por nombre: se actualizan los programas del nombre anterior.
        actualizar(c, "UPDATE prognut SET Ciclo = ? WHERE Ciclo = ?", nombreNuevo, anterior);
    }

    @Override
    public UsosCiclo usos(int id) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return usos(c, id);
        }
    }

    UsosCiclo usos(Connection c, int id) throws SQLException {
        int lotes = contar(c, "SELECT COUNT(*) FROM lotes WHERE idCiclo = ?", id);
        int salidas = contar(c, "SELECT COUNT(*) FROM salidaalmacen WHERE idCiclos = ?", id);
        int sobrantes = contar(c, "SELECT COUNT(*) FROM sobrantecampo WHERE idCiclos = ?", id);
        int programas = contar(c, "SELECT COUNT(*) FROM prognut p JOIN ciclos c ON p.Ciclo = c.NombreCiclo "
                + "WHERE c.idCiclos = ?", id);
        int analisis = 0;
        for (String tabla : TABLAS_ANALISIS) {   // nombres fijos de esta clase, no del usuario
            analisis += contar(c, "SELECT COUNT(*) FROM " + tabla + " WHERE id_ciclo = ?", id);
        }
        return new UsosCiclo(lotes, salidas, sobrantes, programas, analisis);
    }

    @Override
    public void borrar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("DELETE FROM ciclos WHERE idCiclos = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------ utilidades

    @FunctionalInterface
    private interface Parametros {
        void poner(PreparedStatement ps) throws SQLException;
    }

    private Optional<Ciclo> uno(String where, Parametros p) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_RESUMEN + where + SQL_AGRUPAR)) {
            p.poner(ps);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
            }
        }
    }

    private static Ciclo leer(ResultSet rs) throws SQLException {
        return new Ciclo(rs.getInt("idCiclos"), rs.getString("NombreCiclo"), rs.getInt("lotes"),
                rs.getInt("activos"), Math.round(rs.getDouble("superficie") * 100) / 100.0);
    }

    private static void actualizar(Connection c, String sql, String valor, Object donde) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, valor);
            ps.setObject(2, donde);
            ps.executeUpdate();
        }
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
