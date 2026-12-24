package mx.sicra.core.fitosanitario;

/**
 * Tipo de agente fitosanitario. FUENTE ÚNICA de lo que cambia según el tipo: su etiqueta, el sistema de grupos de
 * modo de acción del control químico (IRAC/FRAC/HRAC) y los rótulos de la ficha.
 */
public enum TipoAgente {
    PLAGA("Plaga", "IRAC"),
    ENFERMEDAD("Enfermedad", "FRAC"),
    MALEZA("Maleza", "HRAC");

    private final String etiqueta;
    private final String sistema;

    TipoAgente(String etiqueta, String sistema) {
        this.etiqueta = etiqueta;
        this.sistema = sistema;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Sistema de grupos de modo de acción: IRAC (plaga), FRAC (enfermedad), HRAC (maleza). */
    public String sistema() {
        return sistema;
    }

    /** El de la BD; vacío o desconocido → PLAGA (como hoy). */
    public static TipoAgente de(String s) {
        if (s != null) {
            for (TipoAgente t : values()) {
                if (t.name().equalsIgnoreCase(s.trim())) {
                    return t;
                }
            }
        }
        return PLAGA;
    }

    public String rotuloMorfologia() {
        return this == ENFERMEDAD ? "Signos del patógeno" : this == MALEZA ? "Morfología de la maleza" : "Morfología";
    }

    public String rotuloBiologia() {
        return this == ENFERMEDAD ? "Ciclo del patógeno" : this == MALEZA ? "Reproducción / biología" : "Biología / Ciclo";
    }

    public String rotuloCausal() {
        return this == ENFERMEDAD ? "Agente causal (patógeno)" : "Agente causal";
    }

    public String rotuloDano() {
        return this == MALEZA ? "Daño / competencia + período crítico" : "Daño y síntomas + etapa susceptible";
    }

    public String rotuloNutricional() {
        return this == MALEZA ? "Competencia por nutrientes" : "Relación nutricional (predisposición)";
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
