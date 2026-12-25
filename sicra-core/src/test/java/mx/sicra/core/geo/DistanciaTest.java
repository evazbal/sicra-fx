package mx.sicra.core.geo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DistanciaTest {

    @Test
    void mismoPuntoEsCero() {
        assertEquals(0.0, Distancia.km(18.5, -96.3, 18.5, -96.3), 1e-9);
    }

    @Test
    void unGradoDeLatitudSonUnos111Km() {
        assertEquals(111.19, Distancia.km(18.0, -96.0, 19.0, -96.0), 0.05);
    }

    @Test
    void esSimetrica() {
        assertEquals(Distancia.km(18.1, -96.2, 19.4, -99.1), Distancia.km(19.4, -99.1, 18.1, -96.2), 1e-9);
    }

    @Test
    void hemisferioEquivocadoQuedaAlOtroLadoDelMundo() {
        // Longitud capturada sin el signo: de Veracruz a Myanmar (el caso que originó Salud de datos).
        assertTrue(Distancia.km(18.5, -96.3, 18.5, 96.3) > 15000);
    }

    @Test
    void antipodasNoPasanDeMediaVuelta() {
        assertEquals(Math.PI * Distancia.RADIO_TIERRA_KM, Distancia.km(0, 0, 0, 180), 1e-6);
    }
}
