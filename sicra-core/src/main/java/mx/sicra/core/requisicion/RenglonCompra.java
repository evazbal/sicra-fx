package mx.sicra.core.requisicion;

/**
 * Un renglón del resumen de compra. Los numéricos pueden ser null (celda en blanco: componentes de mezcla, o
 * existencia cuando se ignora el inventario).
 *
 * @param nivel {@link CalculoCompra#INSUMO}, {@link CalculoCompra#MEZCLA} o {@link CalculoCompra#COMPONENTE}
 */
public record RenglonCompra(int nivel, int idInsumo, String insumo, String fabricante, Double requerido,
        Double existencia, Double compra, Double precio, Double importe, String nota) {
}
