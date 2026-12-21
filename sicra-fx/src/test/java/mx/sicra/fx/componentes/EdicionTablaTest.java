package mx.sicra.fx.componentes;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Navegación y conversiones de la tabla editable, sin pantalla. */
class EdicionTablaTest {

    /** 3 filas × 5 columnas; editables las columnas 1 y 3, salvo la fila 1 (cerrada). */
    static boolean editable(int fila, int col) {
        return fila != 1 && (col == 1 || col == 3);
    }

    @Test
    void tabSaltaNoEditablesYFilasCerradas() {
        assertArrayEquals(new int[]{0, 3}, EdicionTabla.siguiente(0, 1, 3, 5, EdicionTablaTest::editable, false));
        // De la última editable de la fila 0 pasa a la fila 2 (la 1 está cerrada).
        assertArrayEquals(new int[]{2, 1}, EdicionTabla.siguiente(0, 3, 3, 5, EdicionTablaTest::editable, false));
        assertNull(EdicionTabla.siguiente(2, 3, 3, 5, EdicionTablaTest::editable, false));
        // Mayús+Tab
        assertArrayEquals(new int[]{0, 3}, EdicionTabla.siguiente(2, 1, 3, 5, EdicionTablaTest::editable, true));
        assertNull(EdicionTabla.siguiente(0, 1, 3, 5, EdicionTablaTest::editable, true));
        // Sin posición (columna -1): la primera editable
        assertArrayEquals(new int[]{0, 1}, EdicionTabla.siguiente(0, -1, 3, 5, EdicionTablaTest::editable, false));
    }

    @Test
    void flechasYCercana() {
        assertEquals(3, EdicionTabla.enFila(1, 5, c -> editable(0, c), false));
        assertEquals(-1, EdicionTabla.enFila(3, 5, c -> editable(0, c), false));
        assertEquals(1, EdicionTabla.enFila(3, 5, c -> editable(0, c), true));
        assertEquals(1, EdicionTabla.cercana(0, 5, c -> editable(0, c)));
        assertEquals(3, EdicionTabla.cercana(4, 5, c -> editable(0, c)));
        assertEquals(3, EdicionTabla.cercana(2, 5, c -> editable(0, c)));   // empate: primero a la derecha
        assertEquals(-1, EdicionTabla.cercana(2, 5, c -> editable(1, c)));
    }

    @Test
    void numerosComoSeEditan() {
        assertEquals("1234.5", EdicionTabla.textoDecimal(1234.5, 2));
        assertEquals("0.33", EdicionTabla.textoDecimal(1.0 / 3, 2));
        assertEquals("0", EdicionTabla.textoDecimal(0.0, 2));
        assertEquals("80", EdicionTabla.textoDecimal(80.0, 2));
        assertEquals("", EdicionTabla.textoDecimal(null, 2));
        assertEquals(0.0, EdicionTabla.leerDecimal(""));
        assertEquals(0.0, EdicionTabla.leerDecimal("."));
        assertEquals(12.5, EdicionTabla.leerDecimal("12.5"));
        assertEquals(-3.0, EdicionTabla.leerDecimal("-3"));
        assertEquals(0, EdicionTabla.leerEntero(" "));
        assertEquals(45000, EdicionTabla.leerEntero("45000"));
        assertThrows(IllegalArgumentException.class, () -> EdicionTabla.leerEntero("99999999999"));
    }

    @Test
    void fechas() {
        assertEquals(LocalDate.of(2026, 12, 5), EdicionTabla.leerFecha("05/12/2026"));
        assertEquals(LocalDate.of(2026, 12, 5), EdicionTabla.leerFecha("5/12/26"));
        assertEquals(LocalDate.of(2026, 2, 1), EdicionTabla.leerFecha("1-2-2026"));
        assertNull(EdicionTabla.leerFecha(""));
        assertThrows(IllegalArgumentException.class, () -> EdicionTabla.leerFecha("31/02/2026"));
        assertThrows(IllegalArgumentException.class, () -> EdicionTabla.leerFecha("12/2026"));
        assertEquals("05/12/2026", EdicionTabla.textoFecha(LocalDate.of(2026, 12, 5)));
        assertEquals("", EdicionTabla.textoFecha(null));
    }
}
