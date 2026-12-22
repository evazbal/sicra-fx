package mx.sicra.core.insumos.precios;

import java.time.LocalDate;

/**
 * Un insumo activo en la lista de Precios.
 *
 * @param ultimoPrecio     el último precio (por fecha; si hay dos el mismo día, el último registrado), o {@code null}
 * @param fechasRepetidas  cuántas fechas tienen más de un precio (a corregir: regla «sin dos precios el mismo día»)
 */
public record InsumoConPrecio(int id, String nombre, String marca, String unidad, boolean mezcla, Double ultimoPrecio,
        LocalDate ultimaFecha, int fechasRepetidas) {

    public boolean sinPrecio() {
        return ultimoPrecio == null;
    }
}
