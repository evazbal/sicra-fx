package mx.sicra.core.gastos;

import java.time.LocalDate;

/**
 * Servicio contratado (taller, flete, renta…): {@code cantidad × costo}, repartido día por día entre
 * {@code inicio} y {@code fin}.
 *
 * @param id         0 = aún no guardado
 * @param idServicio insumo de la categoría SERVICIOS
 */
public record RenglonServicio(int id, int idServicio, String nombre, String documento, double cantidad, double costo,
        LocalDate inicio, LocalDate fin) {

    public double importe() {
        return cantidad * costo;
    }
}
