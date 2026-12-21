package mx.sicra.core.nutricion;

/**
 * Aporte por hectárea a partir del total aplicado y la superficie: fuente única para la pantalla y los reportes Jasper
 * de lo aplicado en campo (que la invocan desde sus expresiones). Mismas unidades que el total (kg → kg/ha,
 * $ → $/ha), a 6 decimales ({@link CalculadoraAplicacion#redondear6}). Superficie ≤ 0 da 0.
 */
public final class PorHectarea {

    private PorHectarea() {
    }

    /** Total (kg, g o $) → por hectárea. */
    public static double cantidad(double total, double hectareas) {
        return hectareas > 0 ? CalculadoraAplicacion.redondear6(CalculadoraAplicacion.redondear6(total) / hectareas) : 0;
    }
}
