package mx.sicra.core.salud;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.salud.Hallazgo.Severidad;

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
