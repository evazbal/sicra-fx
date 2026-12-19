package mx.sicra.core.variedades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UsosVariedadTest {

    @Test
    void textos() {
        assertEquals("347 melgas y 40 programas nutricionales", new UsosVariedad(347, 0, 40).descripcion());
        assertEquals("1 melga, 1 etapa fenológica y 1 programa nutricional", new UsosVariedad(1, 1, 1).descripcion());
        assertEquals("2 etapas fenológicas", new UsosVariedad(0, 2, 5).descripcionCultivo());
        assertEquals("", new UsosVariedad(0, 0, 0).descripcion());
    }

    @Test
    void enUsoYCultivoFijo() {
        assertFalse(new UsosVariedad(0, 0, 0).enUso());
        assertTrue(new UsosVariedad(0, 0, 1).enUso());
        assertFalse(new UsosVariedad(0, 0, 1).fijaCultivo());
        assertTrue(new UsosVariedad(0, 1, 0).fijaCultivo());
    }
}
