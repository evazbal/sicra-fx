package mx.sicra.core.nutricion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class QuimicaSolucionTest {

    /** N, P₂O₅, K₂O, CaO, S y las formas de N (% del N). */
    static Composicion comp(float n, float p2o5, float k2o, float cao, float s, float no3, float nh4) {
        return new Composicion(n, p2o5, k2o, cao, 0, s, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, no3, nh4, 0, 0, 0, 0);
    }

    static QuimicaSolucion.Componente c(String nombre, Composicion comp, float ce, float ph, float solub, float kg) {
        return new QuimicaSolucion.Componente(nombre, comp, 0, ce, ph, solub, kg);
    }

    static final Composicion KNO3 = comp(13.8f, 0, 46.6f, 0, 0, 100, 0);
    static final Composicion CANO3 = comp(15.5f, 0, 0, 26.5f, 0, 93, 7);
    static final Composicion MAP = comp(12, 61, 0, 0, 0, 0, 100);

    @Test
    void ceAditivaYPh() {
        var m = List.of(c("NITRATO DE POTASIO", KNO3, 1.3f, 0, 0, 10), c("SIN CE", KNO3, 0, 0, 0, 5));
        // 10 kg en 1000 L = 10 g/L × 1.3 dS/m; el insumo sin CE no suma; más la CE del agua.
        assertEquals(13.5f, QuimicaSolucion.calcularCETotal(m, 1000, 0.5f), 1e-4);
        // Sin insumos con pH el agua queda en su pH; un ácido lo baja.
        assertEquals(7.0f, QuimicaSolucion.estimarPH(m, 1000, 7.0f), 1e-4);
        var acido = List.of(c("ÁCIDO", null, 0, 1.0f, 0, 1));
        assertTrue(QuimicaSolucion.estimarPH(acido, 1000, 7.0f) < 3.0f);
    }

    @Test
    void solubilidad() {
        var m = List.of(c("SULFATO", null, 0, 0, 100, 150), c("SIN DATO", null, 0, 0, 0, 200));
        List<String> a = QuimicaSolucion.verificarSolubilidad(m, 1000);
        assertEquals(1, a.size());                       // 150 g/L > 100; 200 g/L < 300 (valor por omisión)
        assertTrue(a.get(0).startsWith("ALERTA: SULFATO excede solubilidad"));
    }

    @Test
    void precipitacionDeFosfatoDeCalcio() {
        var poco = List.of(c("CA", CANO3, 0, 0, 0, 5), c("MAP", MAP, 0, 0, 0, 1));
        assertTrue(QuimicaSolucion.analizarMezclaCompleta(poco, 1000).isEmpty());
        var mucho = List.of(c("CA", CANO3, 0, 0, 0, 5), c("MAP", MAP, 0, 0, 0, 2));  // > 6.5 kg MAP / 5000 L
        assertTrue(QuimicaSolucion.analizarMezclaCompleta(mucho, 1000).get(0).startsWith("ALTA probabilidad"));
        // Quelatado (grado de protección) no cuenta como calcio libre.
        var quelato = List.of(new QuimicaSolucion.Componente("CA QUELATO", CANO3, 1, 0, 0, 0, 5),
                c("MAP", MAP, 0, 0, 0, 2));
        assertTrue(QuimicaSolucion.analizarMezclaCompleta(quelato, 1000).isEmpty());
    }

    @Test
    void balanceIonicoYFormasDeN() {
        List<String> k = QuimicaSolucion.analizarRelacionesIonicas(List.of(c("KNO3", KNO3, 0, 0, 0, 1)), 1000);
        assertTrue(k.get(0).startsWith("[Balance Eléctrico] Bueno"), k.get(0));
        assertTrue(k.get(1).contains("100% / 0%") && k.get(1).endsWith("ADECUADA."), k.get(1));
        // MAP solo: 100 % amoniacal → advertencia de exceso de amonio.
        List<String> m = QuimicaSolucion.analizarRelacionesIonicas(List.of(c("MAP", MAP, 0, 0, 0, 1)), 1000);
        assertTrue(m.stream().anyMatch(x -> x.contains("Exceso de Amonio")), m.toString());
        // N sin desglose: se asume nitrato y se avisa.
        List<String> s = QuimicaSolucion.analizarRelacionesIonicas(
                List.of(c("UREA?", comp(46, 0, 0, 0, 0, 0, 0), 0, 0, 0, 1)), 1000);
        assertTrue(s.get(0).startsWith("[Info] Algún insumo con N no tiene desglose"));
    }

    @Test
    void cargaNetaPorKg() {
        // KNO3 casi balanceado (K⁺ ≈ NO₃⁻); sin composición = 0; quelatado: el K no cuenta como catión.
        assertTrue(Math.abs(QuimicaSolucion.cargaNetaMeqPorKg(KNO3, 0)) < 50);
        assertEquals(0.0, QuimicaSolucion.cargaNetaMeqPorKg(null, 0));
        assertTrue(QuimicaSolucion.cargaNetaMeqPorKg(KNO3, 1) < -9000);
    }
}
