package mx.sicra.core.nutricion;

/**
 * Totales de una aplicación (todos redondeados a 6 decimales): aporte (macros en kg, micros y otros en g), costo,
 * Σ dosis de todos los insumos («CaT»), Σ dosis de los de categoría NUTRIENTE, SAT (% p/v de nutrientes sobre el
 * agua) y ppm (mg/L) de los macros.
 */
public record TotalesAplicacion(Elementos aporte, double costo, double unidadesInsumos, double cantidadNutriente,
        double sat, double ppmN, double ppmP, double ppmK, double ppmCa, double ppmMg, double ppmS) {
}
