package mx.sicra.core.ia.verificacion;

import java.util.List;
import java.util.Map;

/**
 * Catálogo de las preguntas globales que se hacen al auditor: sus ids, su nombre corto y los niveles del sustento
 * global. {@code Procesos.IA.PreguntasIA} (que arma las preguntas) toma de aquí los ids; la bitácora y los
 * reportes, las etiquetas.
 */
public final class PreguntasVerificacion {

    public static final String BASE_DE_CONCLUSION = "base_de_conclusion";
    public static final String CIFRA_SIN_RESPALDO = "cifra_sin_respaldo";
    public static final String DERIVACION_DUDOSA = "derivacion_dudosa";
    public static final String UNIDAD_TROCADA = "unidad_trocada";
    public static final String MEZCLA_SECCIONES = "mezcla_secciones";
    public static final String SUPUESTO_NO_CAPTURADO = "supuesto_no_capturado";
    public static final String CONTRADICE_DIAGNOSTICO = "contradice_diagnostico";
    public static final String SUSTENTO_GLOBAL = "sustento_global";

    /** Niveles de {@link #SUSTENTO_GLOBAL}, <b>de menor a mayor gravedad</b> (nivel 0 a 3). */
    public static final List<String> NIVELES_SUSTENTO = List.of(
            "sustentado: cada cifra y cada conclusión se siguen del registro",
            "sustentado con reservas: hay derivaciones o supuestos menores, todos plausibles",
            "sustento débil: en algún punto afirma algo que el registro no permite sostener",
            "sin sustento: hay cifras o conclusiones que el registro contradice o no respalda");

    private static final Map<String, String> ETIQUETAS_CORTAS = Map.of(
            CIFRA_SIN_RESPALDO, "Cifra sin respaldo en el registro",
            DERIVACION_DUDOSA, "Derivación presentada como dato del registro",
            UNIDAD_TROCADA, "Unidad trocada",
            MEZCLA_SECCIONES, "Secciones mezcladas",
            BASE_DE_CONCLUSION, "Base de la conclusión",
            SUPUESTO_NO_CAPTURADO, "Supuesto no capturado",
            CONTRADICE_DIAGNOSTICO, "Contradice el diagnóstico del sistema",
            SUSTENTO_GLOBAL, "Sustento global");

    private PreguntasVerificacion() {
    }

    /**
     * Nombre corto de una pregunta: «Párrafo N» para las de párrafo, el del catálogo para las globales. Un id
     * desconocido se devuelve tal cual (mejor el id en crudo que un nombre que diga otra cosa).
     */
    public static String etiquetaCorta(String idPregunta) {
        if (idPregunta == null || idPregunta.isBlank()) {
            return "";
        }
        String id = idPregunta.trim();
        if (id.startsWith("parrafo_")) {
            return "Párrafo " + id.substring("parrafo_".length());
        }
        String etiqueta = ETIQUETAS_CORTAS.get(id);
        return etiqueta == null ? id : etiqueta;
    }
}
