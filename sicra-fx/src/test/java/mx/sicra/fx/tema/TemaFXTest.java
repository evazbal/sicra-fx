package mx.sicra.fx.tema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** La derivación debe dar los mismos tonos que pineapple.TemaSiCRA para el mismo tema. */
class TemaFXTest {

    @Test
    void mezclaComoTemaSiCRA() {
        assertEquals("#000000", TemaFX.mezclar("#000000", "#FFFFFF", 0));
        assertEquals("#FFFFFF", TemaFX.mezclar("#000000", "#FFFFFF", 1));
        assertEquals("#808080", TemaFX.mezclar("#000000", "#FFFFFF", 0.5));
        // filaAlterna del Verde SiCRA = mezclar(#B5DAC0, blanco, 0.80)
        assertEquals("#F0F8F2", TemaFX.tonos(TemaVisual.POR_DEFECTO).filaAlterna());
    }

    @Test
    void laHojaUsaLosColoresDelTema() {
        String css = TemaFX.css(TemaVisual.POR_DEFECTO);
        assertTrue(css.contains("-color-accent-emphasis: #1E7A46;"));
        assertTrue(css.contains("-sicra-seleccion: #B5DAC0;"));
        assertTrue(css.contains("-sicra-panel: #EBEEEF;"));
        assertTrue(css.contains("-color-fg-default: #212121;"));
        assertTrue(TemaFX.css(TemaVisual.OSCURO).contains("-color-fg-default: #DCDFE3;"));
    }

    @Test
    void rechazaColoresMalFormados() {
        assertThrows(IllegalArgumentException.class, () -> new TemaVisual("x", "verde", "#B5DAC0", "#EBEEEF", false));
    }
}
