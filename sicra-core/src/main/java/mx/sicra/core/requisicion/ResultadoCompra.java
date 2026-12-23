package mx.sicra.core.requisicion;

import java.util.List;

/** Renglones en orden de presentación e importe total de la compra. */
public record ResultadoCompra(List<RenglonCompra> renglones, double importeTotal) {

    public static final ResultadoCompra VACIO = new ResultadoCompra(List.of(), 0);

    public ResultadoCompra {
        renglones = List.copyOf(renglones);
    }
}
