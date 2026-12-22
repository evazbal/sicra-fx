package mx.sicra.core.maquinaria;

import java.util.List;
import mx.sicra.core.gastos.GastoActividad;

/** Una orden de servicio con sus servicios y su gasto (renglones): base de los reportes de costo. */
public record CostoOrden(OrdenServicio orden, List<LineaOrden> lineas, GastoActividad gasto) {

    public CostoOrden {
        lineas = List.copyOf(lineas);
    }

    public double total() {
        return gasto.total();
    }
}
