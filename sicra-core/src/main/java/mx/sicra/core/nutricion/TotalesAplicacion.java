package mx.sicra.core.nutricion;

/**
 * Totales de una aplicación: aporte (macros en kg, micros y otros en g), costo, Σ dosis de todos los insumos
 * («CaT»), Σ dosis de los de categoría NUTRIENTE, SAT (% p/v de nutrientes sobre el agua) y ppm (mg/L) de los
 * macros.
 */
public record TotalesAplicacion(Elementos aporte, float costo, float unidadesInsumos, float cantidadNutriente,
        float sat, float ppmN, float ppmP, float ppmK, float ppmCa, float ppmMg, float ppmS) {
}
