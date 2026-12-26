package mx.sicra.core.protocolos;

import java.util.List;
import java.util.Map;

/**
 * Demanda del cultivo contra aporte del protocolo (y del suelo) por etapa fenológica, ya calculada. El cálculo vive
 * en SiCRA ({@code Procesos.Protocolo.DemandaAporteEtapaProtocolo}, el mismo del reporte y del flujo); esto solo lo
 * transporta a la pantalla JavaFX. Macros en g/planta, micros en mg/planta.
 *
 * @param calculable     false si no se puede calcular (ver {@code motivo})
 * @param motivo         por qué no se pudo calcular; vacío si se pudo
 * @param fuente         referencia de demanda usada (fuente predeterminada del cultivo)
 * @param sueloDescripcion de dónde sale el aporte del suelo (clase de fertilidad o análisis); vacío si no aporta
 * @param hayAporteSuelo true si el suelo acredita algo (solo a macros)
 * @param nutrientes     en el orden de la fuente (macros y luego micros)
 * @param etapas         en orden fenológico
 */
public record DemandaAporteEtapas(boolean calculable, String motivo, String fuente, String sueloDescripcion,
        boolean hayAporteSuelo, List<Nutriente> nutrientes, List<Etapa> etapas) {

    /** Un nutriente de la fuente. */
    public record Nutriente(String codigo, boolean micro) {

        public String unidad() {
            return micro ? "mg/planta" : "g/planta";
        }
    }

    /** Una etapa con sus celdas por código de nutriente. */
    public record Etapa(String nombre, Map<String, Celda> celdas) {
    }

    /**
     * @param pct (aporte + suelo) / demanda × 100; null si no hay demanda
     */
    public record Celda(double demanda, double aporte, double suelo, Double pct) {
    }

    /** Semáforo de cobertura de la demanda (convención SiCRA). */
    public enum Cobertura {
        /** En rango: 90-120 %. */
        EN_RANGO,
        /** Deficiente: menos de 90 % (nunca rojo). */
        DEFICIENTE,
        /** Exceso: más de 120 %. */
        EXCESO
    }

    public static final double COBERTURA_MIN = 90, COBERTURA_MAX = 120;

    /** Fuente única del semáforo de cobertura: pantalla, ventana anterior y PDF. */
    public static Cobertura cobertura(double pct) {
        if (pct > COBERTURA_MAX) {
            return Cobertura.EXCESO;
        }
        return pct >= COBERTURA_MIN ? Cobertura.EN_RANGO : Cobertura.DEFICIENTE;
    }

    /** Resultado sin cálculo, con su motivo. */
    public static DemandaAporteEtapas sinCalculo(String motivo) {
        return new DemandaAporteEtapas(false, motivo == null ? "" : motivo, "", "", false, List.of(), List.of());
    }
}
