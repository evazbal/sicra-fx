package mx.sicra.core.salud;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.salud.Hallazgo.Severidad;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Salud de datos (solo Administradores): datos incompletos o contradictorios de la empresa que alteran el pronóstico,
 * los cálculos de nutrición, los reportes o la IA. Solo LEE. Fuente ÚNICA de las reglas para la pantalla JavaFX y la
 * Swing de respaldo.
 */
public class SaludDatosServicio {

    /** Conteos para el encabezado: por gravedad y por área (en el orden en que aparecen). */
    public record Resumen(int criticos, int avisos, int info, Map<String, Integer> porArea) {

        public int total() {
            return criticos + avisos + info;
        }
    }

    /** Largo máximo del motivo al ignorar (columna {@code salud_datos_ignorado.motivo}). */
    public static final int MAX_MOTIVO = 500;

    /** Un hallazgo que un Administrador decidió ignorar, con su motivo. */
    public record Ignorado(String clave, String huella, String regla, String registro, String motivo, int idUsuario,
            String usuario, LocalDateTime fecha) {
    }

    /**
     * Resultado de una revisión: todos los hallazgos y lo ignorado de la empresa. Un hallazgo está ignorado solo si su
     * descripción sigue igual (misma huella); si el dato cambió, vuelve a mostrarse («reapareció»).
     */
    public record Revision(List<Hallazgo> hallazgos, Map<String, Ignorado> ignorados) {

        /** Lo ignorado de este hallazgo (aunque ya no aplique porque el dato cambió), o null. */
        public Ignorado ignoradoDe(Hallazgo h) {
            return ignorados.get(h.clave());
        }

        public boolean ignorado(Hallazgo h) {
            Ignorado i = ignoradoDe(h);
            return i != null && i.huella().equals(h.huella());
        }

        /** Se había ignorado, pero el dato cambió desde entonces: se muestra de nuevo. */
        public boolean reaparecio(Hallazgo h) {
            Ignorado i = ignoradoDe(h);
            return i != null && !i.huella().equals(h.huella());
        }

        /** Los que se muestran por omisión (no ignorados). */
        public List<Hallazgo> activos() {
            List<Hallazgo> l = new ArrayList<>();
            for (Hallazgo h : hallazgos) {
                if (!ignorado(h)) {
                    l.add(h);
                }
            }
            return l;
        }

        public int cuantosIgnorados() {
            return hallazgos.size() - activos().size();
        }
    }

    private final ProveedorConexion conexiones;

    public SaludDatosServicio() {
        this(ProveedorConexion.POOL);
    }

    public SaludDatosServicio(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    /** Corre todas las revisiones para la empresa. Ordenado: críticos primero, luego área y registro. */
    public List<Hallazgo> revisar(int idEmpresa) throws SQLException {
        try (Connection con = conexiones.abrir()) {
            return revisar(con, idEmpresa);
        }
    }

    /**
     * Igual, con una conexión que da (y cierra) quien llama. Cada revisión es independiente: si una falla, sale como
     * hallazgo informativo del área «Sistema» y las demás siguen.
     */
    public static List<Hallazgo> revisar(Connection con, int idEmpresa) {
        return MotorSalud.revisar(con, idEmpresa);
    }

    /** Revisa y junta lo ignorado de la empresa. */
    public Revision revisarConIgnorados(int idEmpresa) throws SQLException {
        try (Connection con = conexiones.abrir()) {
            return revisarConIgnorados(con, idEmpresa);
        }
    }

    public static Revision revisarConIgnorados(Connection con, int idEmpresa) {
        return new Revision(revisar(con, idEmpresa), ignorados(con, idEmpresa));
    }

    /** Lo ignorado de la empresa por clave; vacío si la tabla aún no existe (base sin la migración V250). */
    static Map<String, Ignorado> ignorados(Connection con, int idEmpresa) {
        Map<String, Ignorado> m = new HashMap<>();
        String sql = "SELECT i.clave, i.huella, i.regla, i.registro, i.motivo, IFNULL(i.idUsuario, 0), "
                + "COALESCE(NULLIF(u.NombreUsuario, ''), u.Usuario, ''), i.fecha FROM salud_datos_ignorado i "
                + "LEFT JOIN usuarios u ON u.idUsuario = i.idUsuario WHERE i.idEmpresa = ?";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp f = rs.getTimestamp(8);
                    m.put(rs.getString(1), new Ignorado(rs.getString(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getString(5), rs.getInt(6), rs.getString(7),
                            f == null ? null : f.toLocalDateTime()));
                }
            }
        } catch (SQLException e) {
            return Map.of();
        }
        return m;
    }

    /**
     * Ignora el hallazgo en la empresa, con su motivo (obligatorio). Si ya estaba ignorado (p. ej. reapareció porque el
     * dato cambió) se actualiza con la descripción, el motivo, el usuario y la fecha de hoy.
     */
    public void ignorar(int idEmpresa, Hallazgo h, String motivo, int idUsuario) throws SQLException {
        if (h == null || !h.ignorable()) {
            throw new ErrorNegocio("Este hallazgo no se puede ignorar: no lleva a un registro.");
        }
        String m = motivo == null ? "" : motivo.trim();
        if (m.isEmpty()) {
            throw new ErrorNegocio("Escriba el motivo: queda como constancia de por qué no es un error.");
        }
        if (m.length() > MAX_MOTIVO) {
            throw new ErrorNegocio("El motivo es muy largo (máximo " + MAX_MOTIVO + " caracteres).");
        }
        String sql = "INSERT INTO salud_datos_ignorado (idEmpresa, clave, huella, regla, registro, descripcion, motivo, "
                + "idUsuario, fecha) VALUES (?, ?, ?, ?, ?, ?, ?, ?, NOW()) AS n ON DUPLICATE KEY UPDATE "
                + "huella = n.huella, regla = n.regla, registro = n.registro, descripcion = n.descripcion, "
                + "motivo = n.motivo, idUsuario = n.idUsuario, fecha = n.fecha";
        try (Connection con = conexiones.abrir(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            ps.setString(2, h.clave());
            ps.setString(3, h.huella());
            ps.setString(4, h.regla());
            ps.setString(5, recortar(h.registro(), 255));
            ps.setString(6, h.descripcion());
            ps.setString(7, m);
            if (idUsuario > 0) {
                ps.setInt(8, idUsuario);
            } else {
                ps.setNull(8, java.sql.Types.INTEGER);
            }
            ps.executeUpdate();
        }
    }

    /** Vuelve a mostrar el hallazgo de esa clave. */
    public void dejarDeIgnorar(int idEmpresa, String clave) throws SQLException {
        try (Connection con = conexiones.abrir();
             PreparedStatement ps = con.prepareStatement(
                     "DELETE FROM salud_datos_ignorado WHERE idEmpresa = ? AND clave = ?")) {
            ps.setInt(1, idEmpresa);
            ps.setString(2, clave);
            ps.executeUpdate();
        }
    }

    private static String recortar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    public static Resumen resumen(List<Hallazgo> hallazgos) {
        int c = 0, a = 0, i = 0;
        Map<String, Integer> areas = new LinkedHashMap<>();
        for (Hallazgo h : hallazgos) {
            if (h.severidad() == Severidad.CRITICO) {
                c++;
            } else if (h.severidad() == Severidad.AVISO) {
                a++;
            } else {
                i++;
            }
            areas.merge(h.area(), 1, Integer::sum);
        }
        return new Resumen(c, a, i, areas);
    }
}
