package mx.sicra.core.tren;

import java.util.Map;

/**
 * Umbrales del tren que el agrónomo recalibra ({@code configuracion_sistema}, editables en Configuración del sistema).
 * Un solo lugar donde viven: las etapas de piña con frontera {@code CONFIGURACION_SISTEMA} y las alertas los usan.
 *
 * @param finVegetativoTemprano       también es el piso biológico para inducir (inicio de «Lista para inducir»)
 * @param induccionFallback           fin de la ventana de inducción: más DDS sin inducir = alerta BIOLÓGICA
 * @param induccionOptimaIni          inicio del rango normal de inducción: antes = objetivo AGRESIVO
 */
public record ParametrosTren(int finEstablecimiento, int finVegetativoTemprano, int finEmergencia, int finFloracion,
        int finDesarrolloFruto, int induccionFallback, int margenProximaCosecha, int cosechaPostInduccion,
        int induccionOptimaIni) {

    /** Valores cuando la clave no existe en {@code configuracion_sistema} (los de ConfiguracionSistemaService). */
    public static final ParametrosTren DEFECTO = new ParametrosTren(45, 90, 45, 80, 120, 300, 15, 170, 210);

    /** Claves en {@code configuracion_sistema}. */
    public static final String FIN_ESTABLECIMIENTO = "dias_fin_establecimiento";
    public static final String FIN_VEGETATIVO_TEMPRANO = "dias_fin_vegetativo_temprano";
    public static final String FIN_EMERGENCIA = "dias_fin_emergencia";
    public static final String FIN_FLORACION = "dias_fin_floracion";
    public static final String FIN_DESARROLLO_FRUTO = "dias_fin_desarrollo_fruto";
    public static final String INDUCCION_FALLBACK = "dias_esperados_induccion_fallback";
    public static final String MARGEN_PROXIMA_COSECHA = "dias_margen_proxima_cosecha";
    public static final String COSECHA_POST_INDUCCION = "dias_cosecha_post_induccion";
    public static final String INDUCCION_OPTIMA_INI = "dias_induccion_optima_ini";

    /** De los valores leídos (clave → texto); lo que falta o no es número toma el valor por defecto. */
    public static ParametrosTren de(Map<String, String> v) {
        ParametrosTren d = DEFECTO;
        return new ParametrosTren(entero(v, FIN_ESTABLECIMIENTO, d.finEstablecimiento),
                entero(v, FIN_VEGETATIVO_TEMPRANO, d.finVegetativoTemprano), entero(v, FIN_EMERGENCIA, d.finEmergencia),
                entero(v, FIN_FLORACION, d.finFloracion), entero(v, FIN_DESARROLLO_FRUTO, d.finDesarrolloFruto),
                entero(v, INDUCCION_FALLBACK, d.induccionFallback),
                entero(v, MARGEN_PROXIMA_COSECHA, d.margenProximaCosecha),
                entero(v, COSECHA_POST_INDUCCION, d.cosechaPostInduccion),
                entero(v, INDUCCION_OPTIMA_INI, d.induccionOptimaIni));
    }

    private static int entero(Map<String, String> v, String clave, int defecto) {
        String s = v.get(clave);
        if (s == null) {
            return defecto;
        }
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return defecto;
        }
    }
}
