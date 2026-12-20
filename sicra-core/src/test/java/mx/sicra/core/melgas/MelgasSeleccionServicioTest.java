package mx.sicra.core.melgas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Orden y reglas del selector de melga, con un repositorio en memoria. */
class MelgasSeleccionServicioTest {

    static MelgaElegible m(int id, String nombre, int idLote, String lote, String predio, int idCultivo,
            boolean cosechada, boolean distribuible) {
        return m(id, nombre, idLote, lote, predio, idCultivo, cosechada, distribuible, false);
    }

    static MelgaElegible m(int id, String nombre, int idLote, String lote, String predio, int idCultivo,
            boolean cosechada, boolean distribuible, boolean cerrado) {
        return new MelgaElegible(id, nombre, idLote, lote, predio, "2026", idCultivo, idCultivo == 1 ? "PIÑA" : "MAÍZ",
                1.5, 1000, null, cosechada, distribuible, false, cerrado);
    }

    final List<MelgaElegible> datos = new ArrayList<>(List.of(
            m(1, "A-10", 10, "LOTE 1", "EL CERRO", 1, false, false),
            m(2, "DISTRIBUIBLE", 10, "LOTE 1", "EL CERRO", 1, false, true),
            m(3, "A-2", 10, "LOTE 1", "EL CERRO", 1, true, false),
            m(4, "B-01", 20, "LOTE 2", "ARROYO", 1, false, false),
            m(5, "M-1", 30, "LOTE 3", "ARROYO", 2, false, false),
            m(6, "C-1", 40, "LOTE VIEJO", "AAA", 1, true, false, true),
            m(7, "C-2", 40, "LOTE VIEJO", "AAA", 1, false, false, true)));

    final MelgasSeleccionServicio s = new MelgasSeleccionServicio(new MelgasSeleccionRepositorio() {
        @Override public List<MelgaElegible> listar(int idLote, boolean cerrados) {
            return datos.stream().filter(x -> idLote > 0 ? x.idLote() == idLote : cerrados || !x.loteCerrado()).toList();
        }
        @Override public Optional<MelgaElegible> buscar(int id) {
            return datos.stream().filter(x -> x.id() == id).findFirst();
        }
    });

    static List<Integer> ids(ConsultaMelgas q) {
        return q.melgas().stream().map(MelgaElegible::id).toList();
    }

    @Test
    void ordenPredioLoteNaturalYDistribuibleAlFinal() throws Exception {
        ConsultaMelgas q = s.consultar(new PedidoMelga(0, 0, Set.of()));
        assertEquals(List.of(4, 5, 3, 1, 2), ids(q));
        assertEquals("ARROYO · LOTE 2 · 2026", q.lotes().get(0).toString());
        assertEquals(3, q.lotes().size());
        assertEquals("cosechada", q.etiqueta(datos.get(2)));
        assertEquals("se reparte en el lote", q.etiqueta(datos.get(1)));
        assertNull(q.etiqueta(datos.get(0)));
        assertTrue(q.elegible(datos.get(2)));   // cosechada: se puede elegir
        assertEquals("", q.cultivo());
    }

    @Test
    void moverSoloMismoCultivoYOrigenBloqueado() throws Exception {
        ConsultaMelgas q = s.consultar(PedidoMelga.mover(1));
        assertEquals(List.of(4, 3, 1, 2), ids(q));    // sin la de MAÍZ
        assertEquals("PIÑA", q.cultivo());
        assertFalse(q.elegible(datos.get(0)));
        assertEquals("actual", q.etiqueta(datos.get(0)));
    }

    @Test
    void delLoteSinRepetir() throws Exception {
        ConsultaMelgas q = s.consultar(PedidoMelga.delLote(10, Set.of(3)));
        assertEquals(List.of(3, 1, 2), ids(q));
        assertEquals(1, q.lotes().size());
        assertFalse(q.elegible(datos.get(2)));
        assertEquals("ya agregada", q.etiqueta(datos.get(2)));
    }

    @Test
    void lotesCerradosSoloSiSePidenAlFinalYMarcados() throws Exception {
        ConsultaMelgas q = s.consultar(PedidoMelga.mover(1).conCerrados(true));
        assertEquals(List.of(4, 3, 1, 2, 6, 7), ids(q));   // mismo cultivo; los cerrados al final
        assertEquals("lote cerrado · cosechada", q.etiqueta(datos.get(5)));
        assertEquals("lote cerrado", q.etiqueta(datos.get(6)));
        assertTrue(q.elegible(datos.get(6)));
        assertEquals(List.of(4, 3, 1, 2), ids(s.consultar(PedidoMelga.mover(1))));
    }

    @Test
    void ordenNatural() {
        assertTrue(MelgasSeleccionServicio.natural("A-2", "A-10") < 0);
        assertTrue(MelgasSeleccionServicio.natural("A-02", "A-2") == 0);
        assertTrue(MelgasSeleccionServicio.natural("b-1", "A-9") > 0);
        assertTrue(MelgasSeleccionServicio.natural("A", "A-1") < 0);
    }
}
