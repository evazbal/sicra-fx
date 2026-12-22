package mx.sicra.core.gastos;

/**
 * Una actividad del catálogo vista como concepto de gasto distribuible.
 *
 * @param activo       la actividad y su categoría están activas
 * @param distribuible su categoría de inversión es distribuible
 */
public record ConceptoGasto(int id, String nombre, boolean activo, boolean distribuible) {
}
