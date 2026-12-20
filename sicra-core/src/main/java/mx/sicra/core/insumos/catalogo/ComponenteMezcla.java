package mx.sicra.core.insumos.catalogo;

/**
 * Un renglón de la receta de una mezcla: el insumo componente y su cantidad en la unidad del componente.
 *
 * @param idUnidad    unidad del componente ({@code cat_unidad_insumo}); 0 = la del insumo
 * @param unidadClave KG / G / TON / L / ML / PZA (solo para mostrar)
 */
public record ComponenteMezcla(int idInsumo, String nombre, double cantidad, int idUnidad, String unidadClave) {
}
