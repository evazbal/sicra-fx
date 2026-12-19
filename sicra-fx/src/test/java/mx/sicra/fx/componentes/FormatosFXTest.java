package mx.sicra.fx.componentes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class FormatosFXTest {

    private static final String CICLO = "####-####";

    @Test
    void insertaElGuionSoloAlTeclearElQuintoDigito() {
        assertEquals("", FormatosFX.aplicarMascara(CICLO, ""));
        assertEquals("2026", FormatosFX.aplicarMascara(CICLO, "2026"));
        assertEquals("2026-2", FormatosFX.aplicarMascara(CICLO, "20262"));
        assertEquals("2026-2027", FormatosFX.aplicarMascara(CICLO, "20262027"));
    }

    @Test
    void aceptaPegarConOSinGuionYAlBorrar() {
        assertEquals("2025-2027", FormatosFX.aplicarMascara(CICLO, "2025-2027"));
        assertEquals("2025-2027", FormatosFX.aplicarMascara(CICLO, "2025--2027"));
        assertEquals("2025-", FormatosFX.aplicarMascara(CICLO, "2025-"));   // borrar tras el guion lo deja
    }

    @Test
    void rechazaLetrasYExcesos() {
        assertNull(FormatosFX.aplicarMascara(CICLO, "20a6"));
        assertNull(FormatosFX.aplicarMascara(CICLO, "2026-20271"));
        assertNull(FormatosFX.aplicarMascara(CICLO, "2026/2027"));
    }

    @Test
    void mascaraConLetras() {
        assertEquals("AB-12", FormatosFX.aplicarMascara("AA-##", "AB12"));
        assertNull(FormatosFX.aplicarMascara("AA-##", "A112"));
    }

    @Test
    void completa() {
        assertTrue(FormatosFX.completa(CICLO, "2026-2027"));
        assertFalse(FormatosFX.completa(CICLO, "2026-202"));
        assertFalse(FormatosFX.completa(CICLO, null));
    }

    @Test
    void leerDecimal() {
        assertNull(FormatosFX.leerDecimal(""));
        assertNull(FormatosFX.leerDecimal("-"));
        assertNull(FormatosFX.leerDecimal("."));
        assertEquals(new BigDecimal("12.50"), FormatosFX.leerDecimal("12.50"));
        assertEquals(new BigDecimal("-0.5"), FormatosFX.leerDecimal("-0.5"));
    }
}
