package mx.sicra.core.insumos.precios;

import java.time.LocalDate;

/**
 * Un precio del insumo ({@code precioinsumos}).
 *
 * @param usos     cuántos registros lo usan (actividades de campo, mano de obra, reportes móviles): en uso solo se
 *                 corrige el importe y no se borra
 * @param repetido otro precio del mismo insumo tiene la misma fecha
 */
public record PrecioRegistrado(int id, LocalDate fecha, double precio, int usos, boolean repetido) {

    public boolean enUso() {
        return usos > 0;
    }
}
