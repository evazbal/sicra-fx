package mx.sicra.core.tema;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import org.junit.jupiter.api.Test;

class PaletaSiCRATest {

    @Test
    void todosLosColoresSonRrggbb() throws Exception {
        for (Field f : PaletaSiCRA.class.getFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == String.class) {
                String v = (String) f.get(null);
                assertTrue(v.matches("#[0-9A-F]{6}"), f.getName() + " = " + v);
            }
        }
        PaletaSiCRA.SERIE.forEach(v -> assertTrue(v.matches("#[0-9A-F]{6}"), v));
    }

    @Test
    void serieCiclaYMezclaHaciaBlanco() {
        assertEquals(PaletaSiCRA.SERIE.get(0), PaletaSiCRA.serie(PaletaSiCRA.SERIE.size()));
        assertEquals(PaletaSiCRA.SERIE.get(PaletaSiCRA.SERIE.size() - 1), PaletaSiCRA.serie(-1));
        assertArrayEquals(new int[] {0x1E, 0x7A, 0x46}, PaletaSiCRA.rgb(PaletaSiCRA.VERDE));
        assertEquals("#FFFFFF", PaletaSiCRA.mezclarBlanco(PaletaSiCRA.VERDE, 1f));
        assertEquals(PaletaSiCRA.VERDE, PaletaSiCRA.mezclarBlanco(PaletaSiCRA.VERDE, 0f));
        assertEquals("#000000", PaletaSiCRA.mezclarNegro(PaletaSiCRA.VERDE, 1f));
        assertEquals(PaletaSiCRA.VERDE, PaletaSiCRA.mezclarNegro(PaletaSiCRA.VERDE, 0f));
    }
}
