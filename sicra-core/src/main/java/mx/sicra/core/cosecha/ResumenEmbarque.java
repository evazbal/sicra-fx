package mx.sicra.core.cosecha;

import java.time.LocalDate;

/** Un renglón de la lista de embarques. {@code lotes}: «Lote / Ciclo» de sus bloques, separados por « | ». */
public record ResumenEmbarque(int id, LocalDate fecha, String comprador, Destino destino, Transporte transporte,
        double pesoNeto, double precio, String lotes, double piezas, int abonos) {

    public double importe() {
        return CalculoCosecha.importe(pesoNeto, precio);
    }

    public double pesoPromedio() {
        return CalculoCosecha.pesoPromedio(pesoNeto, piezas);
    }
}
