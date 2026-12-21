package mx.sicra.core.nutricion;

/** Aporte acumulado de todas las aplicaciones de un programa (macros en kg, micros y otros en g) y su costo. */
public record TotalesPrograma(Elementos aporte, double costo) {
}
