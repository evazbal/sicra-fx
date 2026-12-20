package mx.sicra.fx.mapalotes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mx.sicra.core.cultivos.ColorCultivo;
import mx.sicra.core.mapalotes.LoteEnMapa;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Filtros, resumen, leyenda y JSON del Mapa de lotes, sin pantalla. */
class MapaLotesModeloTest {

    final LoteEnMapa l1 = new LoteEnMapa(1, 10, "EL PALMAR", "LOTE 1", "2026-A", 1, "PIÑA", 18.12, -95.76, 4.5, 270000, true);
    final LoteEnMapa l2 = new LoteEnMapa(2, 10, "EL PALMAR", "LOTE 2", "2026-A", 1, "PIÑA", null, null, 0, 0, false);
    final LoteEnMapa l3 = new LoteEnMapa(3, 20, "LA CEIBA", "L-\"3\" <b>", "2025-B", 2, "MAÍZ", 18.3, -95.6, 2.25, 0, false);

    MapaLotesModelo m;

    @BeforeEach
    void preparar() {
        m = new MapaLotesModelo();
        m.todos().setAll(List.of(l1, l2, l3));
    }

    @Test
    void sinFiltrosPinesYPanel() {
        assertEquals(List.of(l1, l3), m.ubicadosVisibles());
        assertEquals(List.of(l2), m.sinUbicacionVisibles());
        assertEquals("2 de 3 lotes en el mapa · 1 sin ubicación", m.resumen());
    }

    @Test
    void filtroPorCultivoYPredio() {
        assertEquals(List.of(MapaLotesModelo.TODOS_CULTIVOS, new FiltroMapa(2, "MAÍZ"), new FiltroMapa(1, "PIÑA")),
                m.opcionesCultivo());
        m.cultivoProperty().set(new FiltroMapa(1, "PIÑA"));
        assertEquals(List.of(l1), m.ubicadosVisibles());
        assertEquals(List.of(MapaLotesModelo.TODOS_PREDIOS, new FiltroMapa(10, "EL PALMAR")), m.opcionesPredio());
        m.predioProperty().set(new FiltroMapa(20, "LA CEIBA"));
        assertTrue(m.ubicadosVisibles().isEmpty());
        assertEquals("Ningún lote con estos filtros", m.resumen());
    }

    @Test
    void leyendaConColorDelCultivo() {
        assertEquals(List.of(new MapaLotesModelo.Leyenda("MAÍZ", ColorCultivo.css("MAÍZ"), 1),
                new MapaLotesModelo.Leyenda("PIÑA", ColorCultivo.css("PIÑA"), 1)), m.leyenda());
        assertEquals("hsl(130, 55%, 36%)", ColorCultivo.css("piña"));     // mismo tono que la píldora de Swing
    }

    @Test
    void jsonSoloUbicadosYTextoSeguro() {
        String j = MapaLotesModelo.json(m.todos());
        assertTrue(j.startsWith("[{\"id\":1,\"lat\":18.12,\"lon\":-95.76,"), j);
        assertTrue(j.contains("\"ha\":\"4.50\""), j);
        assertTrue(j.contains("\"plantas\":\"270,000\""), j);
        assertFalse(j.contains("\"id\":2,"), j);                          // sin ubicación: no es pin
        assertTrue(j.contains("\"etiqueta\":\"L-\\\"3\\\" \\u003cb\\u003e (2025-B)\""), j);
        assertFalse(j.contains("<"));
        assertEquals("null", MapaLotesModelo.texto(null));
    }
}
