package mx.sicra.core.auditoria;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * Bitácora de auditoría (tabla {@code auditoria}, V93): quién dio de alta, cambió o borró qué registro de las tablas
 * cabecera y cuándo. Fuente ÚNICA del registro (lo usan las pantallas Swing y los servicios del núcleo a través de
 * {@code RegistroCambios}) y de la consulta (pantalla JavaFX, Swing de respaldo y PDF). Solo Administradores la
 * consultan.
 */
public class AuditoriaServicio {

    private static final Logger LOG = Logger.getLogger(AuditoriaServicio.class.getName());

    /** Tope de renglones por consulta (los más recientes): el volumen real es de decenas de operaciones al día. */
    public static final int LIMITE = 2000;

    /** Filtros de la consulta; un campo en null (o vacío) no filtra. {@code hasta} incluye todo ese día. */
    public record Filtro(LocalDate desde, LocalDate hasta, String tabla, Operacion operacion, Integer idUsuario) {

        public static final Filtro TODO = new Filtro(null, null, null, null, null);
    }

    /** Un renglón de la bitácora. {@code idUsuario} es 0 cuando lo hizo el sistema (sin sesión). */
    public record Movimiento(long id, LocalDateTime fechaHora, int idUsuario, String usuario, String tabla,
            String operacion, String idRegistro) {

        public TablaAuditada tablaAuditada() {
            return TablaAuditada.de(tabla);
        }

        /** La operación, o null si en la base quedó algo distinto de INSERT/UPDATE/DELETE. */
        public Operacion tipo() {
            return Operacion.de(operacion);
        }

        /** «Alta», «Cambio», «Baja» (o el texto guardado si no es ninguno). */
        public String operacionNombre() {
            Operacion o = tipo();
            return o == null ? (operacion == null ? "" : operacion) : o.nombre();
        }
    }

    /** Un usuario para el filtro. */
    public record Usuario(int id, String nombre) {

        @Override
        public String toString() {
            return nombre;
        }
    }

    private final ProveedorConexion conexiones;

    public AuditoriaServicio() {
        this(ProveedorConexion.POOL);
    }

    public AuditoriaServicio(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    /**
     * Deja constancia de una operación. NUNCA propaga un error: si no se puede anotar, se registra en el log y la
     * operación real sigue.
     *
     * @param idUsuario quien la hizo; 0 o menos = el sistema (queda NULL)
     * @param operacion INSERT, UPDATE o DELETE
     */
    public void registrar(int idUsuario, String tabla, String operacion, Object idRegistro) {
        try (Connection con = conexiones.abrir(); PreparedStatement ps = con.prepareStatement(
                "INSERT INTO auditoria (idUsuario, tabla, operacion, idRegistro) VALUES (?,?,?,?)")) {
            if (idUsuario > 0) {
                ps.setInt(1, idUsuario);
            } else {
                ps.setNull(1, Types.INTEGER);
            }
            ps.setString(2, tabla);
            ps.setString(3, operacion);
            ps.setString(4, idRegistro == null ? null : String.valueOf(idRegistro));
            ps.executeUpdate();
        } catch (SQLException | RuntimeException ex) {
            LOG.log(Level.WARNING, "No se pudo registrar auditoria de " + tabla, ex);
        }
    }

    /** La bitácora con los filtros, más reciente primero, a lo más {@link #LIMITE} renglones. */
    public List<Movimiento> consultar(Filtro f) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT a.idAuditoria, a.tabla, a.operacion, a.idRegistro, a.fechaHora, a.idUsuario, "
                + "COALESCE(u.NombreUsuario, u.Usuario, 'Sistema') AS usuario "
                + "FROM auditoria a LEFT JOIN usuarios u ON u.idUsuario = a.idUsuario WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (f.desde() != null) {
            sql.append(" AND a.fechaHora >= ?");
            params.add(java.sql.Date.valueOf(f.desde()));
        }
        if (f.hasta() != null) {
            sql.append(" AND a.fechaHora < DATE_ADD(?, INTERVAL 1 DAY)");
            params.add(java.sql.Date.valueOf(f.hasta()));
        }
        if (f.tabla() != null && !f.tabla().isBlank()) {
            sql.append(" AND a.tabla = ?");
            params.add(f.tabla());
        }
        if (f.operacion() != null) {
            sql.append(" AND a.operacion = ?");
            params.add(f.operacion().sql());
        }
        if (f.idUsuario() != null) {
            sql.append(" AND a.idUsuario = ?");
            params.add(f.idUsuario());
        }
        sql.append(" ORDER BY a.fechaHora DESC LIMIT ").append(LIMITE);
        List<Movimiento> l = new ArrayList<>();
        try (Connection con = conexiones.abrir(); PreparedStatement ps = con.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp t = rs.getTimestamp("fechaHora");
                    l.add(new Movimiento(rs.getLong("idAuditoria"), t == null ? null : t.toLocalDateTime(),
                            rs.getInt("idUsuario"), rs.getString("usuario"), rs.getString("tabla"),
                            rs.getString("operacion"), rs.getString("idRegistro")));
                }
            }
        }
        return l;
    }

    /** Si la consulta llegó al tope (puede haber más renglones; conviene acotar los filtros). */
    public static boolean llegoAlLimite(List<Movimiento> l) {
        return l.size() >= LIMITE;
    }

    /** Todos los usuarios, por nombre, para el filtro. */
    public List<Usuario> usuarios() throws SQLException {
        List<Usuario> l = new ArrayList<>();
        try (Connection con = conexiones.abrir(); PreparedStatement ps = con.prepareStatement(
                "SELECT idUsuario, COALESCE(NombreUsuario, Usuario) AS nombre FROM usuarios ORDER BY nombre");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                l.add(new Usuario(rs.getInt("idUsuario"), rs.getString("nombre")));
            }
        }
        return l;
    }
}
