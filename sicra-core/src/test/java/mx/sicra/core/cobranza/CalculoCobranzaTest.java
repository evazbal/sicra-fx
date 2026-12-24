package mx.sicra.core.cobranza;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CalculoCobranzaTest {

    @Test
    void facturadoEnCentavos() {
        assertEquals(111_000.00, CalculoCobranza.facturado(14_800, 7.5), 0);
        assertEquals(1234.57, CalculoCobranza.facturado(123.4567, 10), 0);
        assertEquals(0, CalculoCobranza.facturado(0, 9), 0);
    }

    @Test
    void saldoYEstado() {
        assertEquals(100.25, CalculoCobranza.saldo(1000.25, 900), 0);
        assertEquals(EstadoCobro.PENDIENTE, CalculoCobranza.estado(1000, 0));
        assertEquals(EstadoCobro.PARCIAL, CalculoCobranza.estado(1000, 999.99));
        assertEquals(EstadoCobro.PAGADO, CalculoCobranza.estado(1000, 1000));
        assertEquals(EstadoCobro.PAGADO, CalculoCobranza.estado(1000, 1200));   // cobrado de más: error de captura
        assertEquals(EstadoCobro.PAGADO, EstadoCobro.de(" pagado "));
    }
}
