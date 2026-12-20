package mx.sicra.core.insumos.catalogo;

import java.time.LocalDate;

/** Un precio del insumo ({@code precioinsumos}). */
public record PrecioInsumo(double precio, LocalDate fecha) {
}
