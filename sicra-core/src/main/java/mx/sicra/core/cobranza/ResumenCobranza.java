package mx.sicra.core.cobranza;

import java.time.LocalDate;

/** Un embarque con su situación de cobro (renglón de la vista {@code v_embarque_cobranza}, V249). */
public record ResumenCobranza(int id, LocalDate fecha, String comprador, String loteCiclo, String calibre,
        double pesoNeto, double precio, double facturado, double cobrado, double saldo, int pagos,
        LocalDate ultimoPago, EstadoCobro estado) {

    public boolean conSaldo() {
        return saldo > 0;
    }
}
