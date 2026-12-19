package mx.sicra.core.ciclos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class UsosCicloTest {

    @Test
    void sinUsos() {
        UsosCiclo u = new UsosCiclo(0, 0, 0, 0, 0);
        assertFalse(u.enUso());
        assertEquals("", u.descripcion());
    }

    @Test
    void singularPluralYConjuncion() {
        assertEquals("1 lote", new UsosCiclo(1, 0, 0, 0, 0).descripcion());
        assertEquals("2 lotes y 1 sobrante de campo", new UsosCiclo(2, 0, 1, 0, 0).descripcion());
        UsosCiclo todos = new UsosCiclo(3, 2, 1, 1, 4);
        assertTrue(todos.enUso());
        assertEquals(11, todos.total());
        assertEquals("3 lotes, 2 salidas de almacén, 1 sobrante de campo, 1 programa nutricional y 4 análisis",
                todos.descripcion());
    }
}
