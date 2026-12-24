package mx.sicra.core.tren;

/**
 * Una etapa fenológica de un grupo de cultivo ({@code cat_etapa_cultivo}). Solo declara DÓNDE EMPIEZA: corre hasta
 * que empieza la siguiente, por orden y dentro de la misma unidad. Sin {@code diaInicio}, el inicio lo calcula el
 * modelo del grupo y {@code fronteraInicio} dice cuál frontera es.
 */
public record EtapaCultivo(String clave, String titulo, int orden, UnidadTiempo unidad, Integer diaInicio,
        String fronteraInicio, String colorHex, boolean visibleEnTren) {

    /** Frontera calculada: el techo de cosecha, que depende de cada melga. */
    public static final String FRONTERA_TECHO_COSECHA = "TECHO_COSECHA";
    /** Etapa que no se alcanza por días, sino por la bandera {@code melgas.cosechada}. */
    public static final String FRONTERA_BANDERA_COSECHADA = "BANDERA_COSECHADA";
    /** Frontera que el modelo resuelve con los parámetros del tren ({@code configuracion_sistema}). */
    public static final String FRONTERA_CONFIGURACION_SISTEMA = "CONFIGURACION_SISTEMA";
}
