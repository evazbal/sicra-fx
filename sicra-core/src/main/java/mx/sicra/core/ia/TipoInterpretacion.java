package mx.sicra.core.ia;

/**
 * Qué se interpreta con IA. La {@link #clave()} es la que se guarda en {@code bio_interpretacion_analisis.tipo} y en
 * la bitácora de verificaciones; {@code id_analisis} apunta a la muestra de suelo/foliar, a la aplicación o a la
 * empresa (alertas: el corte unificado no tiene muestra propia).
 */
public enum TipoInterpretacion {
    SUELO("Incluir Análisis de Suelo", "con_Suelo"),
    FOLIAR("Incluir Análisis Foliar", "con_Foliar"),
    ALERTAS("Incluir Alertas", "con_Alertas"),
    APLICACION("Incluir Aplicación", "con_Aplicacion");

    private final String incluir;
    private final String sufijo;

    TipoInterpretacion(String incluir, String sufijo) {
        this.incluir = incluir;
        this.sufijo = sufijo;
    }

    public String clave() {
        return name();
    }

    /** Texto de la casilla que une al PDF el documento interpretado. */
    public String etiquetaIncluir() {
        return incluir;
    }

    /** Sufijo del nombre del PDF cuando lleva el documento interpretado (p. ej. {@code con_Foliar}). */
    public String sufijoDocumento() {
        return sufijo;
    }

    public static TipoInterpretacion de(String clave) {
        return valueOf(clave == null ? "" : clave.trim().toUpperCase());
    }
}
