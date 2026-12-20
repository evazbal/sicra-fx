package mx.sicra.fx.componentes;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Partes puras de TablaFX (sin pantalla). */
class TextosTest {

    @Test
    void laBusquedaIgnoraMayusculasYAcentos() {
        assertEquals("induccion", Textos.normalizar("  INDUCCIÓN "));
        assertEquals("pina", Textos.normalizar("Piña"));
        assertEquals("", Textos.normalizar(null));
    }

    @Test
    void numerosConSeparadorDeMilesYDecimalesFijos() {
        assertEquals("1,234.50", Textos.formatoNumero(2).format(1234.5));
        assertEquals("0.00", Textos.formatoNumero(2).format(0));
        assertEquals("12,345", Textos.formatoNumero(0).format(12345));
    }

    @Test
    void coincidePorPalabrasEnCualquierOrden() {
        org.junit.jupiter.api.Assertions.assertTrue(Textos.coincide("JORNADA 5 HORAS (HUEYAPAN)", "jornada 5 hue"));
        org.junit.jupiter.api.Assertions.assertTrue(Textos.coincide("JUAN CARLOS PÉREZ", "perez  juan"));
        org.junit.jupiter.api.Assertions.assertTrue(Textos.coincide("LO QUE SEA", "  "));
        org.junit.jupiter.api.Assertions.assertFalse(Textos.coincide("JORNAL 5 HORAS EL EDEN", "jornada 5"));
    }
}
