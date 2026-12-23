package mx.sicra.core.requisicion;

/**
 * Lo que el cálculo de compra necesita de un insumo.
 *
 * @param unidad     clave de su unidad (KG, L, …)
 * @param existencia en el almacén elegido
 * @param precio     último precio (único: fecha más reciente y, si empatan, el último capturado); null sin precio
 */
public record InsumoCompra(int id, String nombre, String fabricante, String unidad, double densidad, boolean mezcla,
        double existencia, Double precio) {
}
