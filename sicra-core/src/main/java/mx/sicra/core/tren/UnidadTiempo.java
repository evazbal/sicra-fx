package mx.sicra.core.tren;

/**
 * Desde dónde se cuentan los días de una etapa fenológica. Nunca se muestra un conteo de días sin su unidad: 120 DDS y
 * 120 DDI son momentos del cultivo completamente distintos.
 */
public enum UnidadTiempo {
    /** Días Después de Siembra. */
    DDS,
    /** Días Después de Inducción: el reloj se reinicia al inducir la floración. */
    DDI
}
