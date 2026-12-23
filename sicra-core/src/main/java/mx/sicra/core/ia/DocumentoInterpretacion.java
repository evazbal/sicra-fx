package mx.sicra.core.ia;

/**
 * Encabezado, pie y nombre de archivo del reporte PDF de una interpretación, según lo que se interpreta. Una sola
 * fuente para la pantalla nueva y la de respaldo.
 */
public record DocumentoInterpretacion(String titulo, String subtitulo, String pie, String nombreArchivo,
        String tituloVisor) {

    public static final String TITULO_SECCION = "INTERPRETACIÓN DE IA";

    public static DocumentoInterpretacion de(TipoInterpretacion tipo, String cultivo, String referencia,
            String razonSocial, int idAnalisis) {
        String c = cultivo == null ? "" : cultivo.trim();
        String ref = referencia == null ? "" : referencia.trim();
        String rs = razonSocial == null ? "" : razonSocial.trim();
        String titulo;
        String subtitulo;
        String pie;
        String archivo;
        switch (tipo) {
            case SUELO, FOLIAR -> {
                boolean suelo = tipo == TipoInterpretacion.SUELO;
                titulo = "INTERPRETACIÓN DE IA - " + (suelo ? "SUELO (PRE-SIEMBRA)" : "ANÁLISIS FOLIAR");
                subtitulo = (c.isEmpty() ? "" : "Cultivo: " + c + "  |  ") + "Análisis "
                        + (suelo ? "de suelo" : "foliar") + " N° " + idAnalisis;
                pie = "SiCRA BioBalance - Interpretación de IA (" + (suelo ? "Suelo" : "Foliar") + ")";
                archivo = "Interpretacion_IA_" + (suelo ? "Suelo" : "Foliar") + (c.isEmpty() ? "" : "_" + c) + "_"
                        + idAnalisis + ".pdf";
            }
            case APLICACION -> {
                titulo = "INTERPRETACIÓN DE IA - APLICACIÓN (SOLUCIÓN NUTRITIVA)";
                subtitulo = (c.isEmpty() ? "" : "Cultivo: " + c + "  |  ") + (ref.isEmpty() ? "" : ref + "  |  ")
                        + "ID Aplicación: " + idAnalisis;
                pie = "SiCRA - Interpretación de IA (Aplicación)";
                archivo = "Interpretacion_IA_Aplicacion" + (c.isEmpty() ? "" : "_" + c) + "_" + idAnalisis + ".pdf";
            }
            default -> {
                // ALERTAS: el corte unificado de la empresa; no hay muestra única.
                titulo = "INTERPRETACIÓN DE IA - ALERTAS DE CAMPO";
                subtitulo = (rs.isEmpty() ? "" : "Empresa: " + rs + "  |  ") + "Corte unificado de alertas de campo";
                pie = "SiCRA - Interpretación de IA (Alertas de campo)";
                archivo = "Interpretacion_IA_Alertas_de_Campo.pdf";
            }
        }
        return new DocumentoInterpretacion(titulo, subtitulo, pie, archivo.replaceAll("[\\s/\\\\]+", "_"),
                "SiCRA - Interpretación de IA" + (c.isEmpty() ? "" : " - " + c));
    }

    /** Nombre del PDF cuando se une el documento interpretado antes de la interpretación. */
    public String nombreConDocumento(TipoInterpretacion tipo) {
        return nombreArchivo.replace(".pdf", "_" + tipo.sufijoDocumento() + ".pdf");
    }
}
