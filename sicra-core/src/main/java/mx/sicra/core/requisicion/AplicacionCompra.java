package mx.sicra.core.requisicion;

import java.time.LocalDate;

/**
 * Aplicación de un programa de la empresa, como la ofrece la requisición.
 *
 * @param costo     Σ dosis × último precio (único) de sus insumos, por unidad
 * @param sinPrecio cuántos de sus insumos no tienen precio
 */
public record AplicacionCompra(int id, String programa, String descripcion, LocalDate fecha, double volumenAgua,
        int insumos, int sinPrecio, double costo) {
}
