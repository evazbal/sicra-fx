package mx.sicra.core.cobranza;

import java.util.List;

/** Un embarque con sus abonos, en orden de fecha. */
public record CuentaEmbarque(ResumenCobranza resumen, List<Pago> pagos) {

    public CuentaEmbarque {
        pagos = List.copyOf(pagos);
    }

    /**
     * Lo que se puede cobrar con {@code pago}: el saldo actual más lo que ese pago ya aportaba (si es uno guardado de
     * este embarque, al editarlo su importe se libera).
     */
    public double disponiblePara(Pago pago) {
        double ya = 0;
        if (pago != null && !pago.esNuevo()) {
            for (Pago p : pagos) {
                if (p.id() == pago.id()) {
                    ya = p.importe();
                }
            }
        }
        return CalculoCobranza.centavos(resumen.saldo() + ya);
    }
}
