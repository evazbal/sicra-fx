package mx.sicra.core.nutricion;

/**
 * Aporte por planta a partir del aporte por hectárea y la densidad (plantas/ha). Fuente única para la pantalla, los
 * reportes Jasper (que la invocan desde sus expresiones) y las gráficas de acumulados: macros en g/planta, micros y
 * otros en mg/planta, costo en $/planta; cada valor a 6 decimales ({@link CalculadoraAplicacion#redondear6}).
 * Densidad ≤ 0 da 0 (no hay plantas que repartir).
 */
public final class PorPlanta {

    private PorPlanta() {
    }

    /** Macronutriente: kg/ha → g/planta. */
    public static double gramos(double kgHa, double densidad) {
        return densidad > 0 ? r(r(kgHa) * 1000 / densidad) : 0;
    }

    /** Micronutriente u otro: g/ha → mg/planta. */
    public static double miligramos(double gHa, double densidad) {
        return densidad > 0 ? r(r(gHa) * 1000 / densidad) : 0;
    }

    /** Micronutriente u otro dado en kg/ha (como lo suman los reportes): → g/ha (6 dec.) → mg/planta. */
    public static double miligramosDeKg(double kgHa, double densidad) {
        return miligramos(r(r(kgHa) * 1000), densidad);
    }

    /** Costo: $/ha → $/planta. */
    public static double costo(double costoHa, double densidad) {
        return densidad > 0 ? r(r(costoHa) / densidad) : 0;
    }

    private static double r(double v) {
        return CalculadoraAplicacion.redondear6(v);
    }
}
