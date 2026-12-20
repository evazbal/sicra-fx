package mx.sicra.fx.componentes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Casillas del {@link SelectorFX}, sin pantalla. */
class SeleccionMultipleTest {

    record P(int id, String grupo) {
    }

    final P a = new P(1, "SOTEAPAN"), b = new P(2, "SOTEAPAN"), c = new P(3, "HUEYAPAN"), d = new P(4, "HUEYAPAN");
    final List<P> todos = List.of(a, b, c, d);

    @Test
    void marcarVisiblesConservaLosOcultos() {
        SeleccionMultiple<P> s = new SeleccionMultiple<>(P::id);
        s.marcar(c, true);                                    // marcado con otro filtro
        s.marcarTodos(List.of(a, b));                         // «Marcar todos los visibles» con filtro SOTEAPAN
        assertEquals(List.of(a, b, c), s.marcadas(todos));
        assertEquals(3, s.cantidadProperty().get());
        s.desmarcarTodos(List.of(a, b));                      // «Desmarcar» solo afecta lo visible
        assertEquals(List.of(c), s.marcadas(todos));
    }

    @Test
    void bloqueadasNuncaSeMarcan() {
        SeleccionMultiple<P> s = new SeleccionMultiple<>(P::id);
        s.marcar(d, true);
        s.setBloqueados(Set.of(2, 4));                        // «ya agregadas»: se desmarcan si lo estaban
        assertFalse(s.marcado(d));
        s.marcarTodos(todos);
        assertEquals(List.of(a, c), s.marcadas(todos));
        s.alternar(b);
        assertFalse(s.marcado(b));
        assertTrue(s.bloqueado(b));
    }

    @Test
    void alternarYLimpiar() {
        SeleccionMultiple<P> s = new SeleccionMultiple<>(P::id);
        s.alternar(a);
        s.alternar(b);
        s.alternar(a);
        assertEquals(List.of(b), s.marcadas(todos));
        s.limpiar();
        assertEquals(0, s.cantidadProperty().get());
    }
}
