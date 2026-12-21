package mx.sicra.core.nutricion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class AnalisisSolucionTest {

    @Test
    void alertaDeCE() {
        assertNull(AnalisisSolucion.alertaCE(29.9f));
        assertTrue(AnalisisSolucion.alertaCE(30f).startsWith("[Precaución] CE Elevada"));
        assertTrue(AnalisisSolucion.alertaCE(40f).startsWith("[Riesgo] CE Crítica"));
    }

    @Test
    void nivelesYAguaPorOmision() {
        Composicion kno3 = new Composicion(13.8f, 0, 46.6f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 100, 0, 0, 0, 0, 0);
        var m = List.of(new QuimicaSolucion.Componente("KNO3", kno3, 0, 1.3f, 0, 100, 35));
        // Sin agua se calcula sobre 1000 L: 35 g/L × 1.3 = 45.5 dS/m → riesgo; 35 g/L < 100 de solubilidad.
        AnalisisSolucion a = AnalisisSolucion.de(m, 0);
        assertEquals(45.5f, a.ce(), 1e-3);
        assertEquals(AnalisisSolucion.Nivel.RIESGO, a.alertas().get(0).nivel());
        assertTrue(a.alertas().get(0).texto().contains("CE Crítica"));
        assertTrue(a.alertas().stream().anyMatch(x -> x.nivel() == AnalisisSolucion.Nivel.ADECUADA
                && x.texto().startsWith("[Balance Eléctrico] Bueno")));
    }
}
