package mx.sicra.core.protocolos;

import static org.junit.jupiter.api.Assertions.assertEquals;

import mx.sicra.core.protocolos.DemandaAporteEtapas.Cobertura;
import org.junit.jupiter.api.Test;

class DemandaAporteEtapasTest {

    @Test
    void semaforoDeCobertura() {
        assertEquals(Cobertura.DEFICIENTE, DemandaAporteEtapas.cobertura(0));
        assertEquals(Cobertura.DEFICIENTE, DemandaAporteEtapas.cobertura(89.99));
        assertEquals(Cobertura.EN_RANGO, DemandaAporteEtapas.cobertura(90));
        assertEquals(Cobertura.EN_RANGO, DemandaAporteEtapas.cobertura(120));
        assertEquals(Cobertura.EXCESO, DemandaAporteEtapas.cobertura(120.01));
    }
}
