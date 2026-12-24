package mx.sicra.core.eventos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.MelgasSeleccionRepositorio;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class AplicacionMultipleServicioTest {

    static final LocalDate HOY = EventosServicioTest.HOY;

    static MelgaElegible melga(int id, int plantas, boolean distribuible) {
        return new MelgaElegible(id, distribuible ? "DISTRIBUIBLE" : "A-" + id, 9, "LOTE", "PREDIO", "2026", 1,
                "PIÑA", 1.5, plantas, HOY.minusMonths(6), false, distribuible, false, false);
    }

    static final List<MelgaElegible> LOTE = List.of(melga(1, 60000, false), melga(2, 30000, false),
            melga(3, 10000, false), melga(4, 1, true), melga(5, 0, false));

    static MelgasSeleccionRepositorio melgas() {
        return new MelgasSeleccionRepositorio() {
            @Override public List<MelgaElegible> listar(int idLote, boolean cerrados) {
                return LOTE;
            }
            @Override public Optional<MelgaElegible> buscar(int idMelga) {
                return LOTE.stream().filter(m -> m.id() == idMelga).findFirst();
            }
        };
    }

    static RenglonAplicacion aplicacion(double unidades) {
        return new RenglonAplicacion(0, 850, "FOLIAR", unidades, 3000,
                List.of(new RenglonInsumoCampo(0, 41, "KNO3", "kg", 11, 20, 2.0, unidades, 850)));
    }

    /** Un solo criterio: la fracción por plantas × % reparte aplicación, mano de obra e insumos; se conserva el total. */
    @Test
    void repartoPorPlantasConservaElTotal() {
        List<Double> f = RepartoMultiple.fracciones(List.of(
                RepartoMultiple.plantasEquivalentes(60000, 100), RepartoMultiple.plantasEquivalentes(30000, 50),
                RepartoMultiple.plantasEquivalentes(25000, 100)));   // 60,000 + 15,000 + 25,000
        assertEquals(0.6, f.get(0), 1e-12);
        assertEquals(0.15, f.get(1), 1e-12);
        assertEquals(0.25, f.get(2), 1e-12);
        CapturaActividad total = new CapturaActividad(List.of(EventosServicioTest.persona(1, 2, 3)),
                List.of(EventosServicioTest.insumo(0, 50, 1)), List.of(aplicacion(10)));
        List<CapturaActividad> partes = RepartoMultiple.repartir(total, f);
        assertEquals(total.total(), partes.stream().mapToDouble(CapturaActividad::total).sum(), 1e-9);
        assertEquals(6.0, partes.get(0).aplicaciones().get(0).unidades(), 1e-12);
        assertEquals(6.0, partes.get(0).aplicaciones().get(0).insumos().get(0).fraccion(), 1e-12);
        assertEquals(1.8, partes.get(0).personas().get(0).unidades(), 1e-12);
        assertTrue(partes.stream().allMatch(c -> c.personas().stream().allMatch(RenglonPersona::porTarea)),
                "en la AM la mano de obra siempre va por tarea");
        assertEquals(50, partes.get(0).insumos().get(0).cantidad(), 1e-12);      // cantidad total
        assertEquals(0.6, partes.get(0).insumos().get(0).fraccion(), 1e-12);     // × su fracción
        double consumo = partes.stream().mapToDouble(p -> p.insumos().get(0).consumo()).sum();
        assertEquals(50, consumo, 1e-9);
    }

    @Test
    void melgasValidas() {
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarDestinos(List.of(), LOTE));
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarDestinos(
                List.of(DestinoMultiple.completa(1), DestinoMultiple.completa(1)), LOTE));
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarDestinos(
                List.of(new DestinoMultiple(1, 0)), LOTE));
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarDestinos(
                List.of(new DestinoMultiple(1, 101)), LOTE));
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarDestinos(
                List.of(DestinoMultiple.completa(5)), LOTE));                    // sin plantas
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarDestinos(
                List.of(DestinoMultiple.completa(99)), LOTE));                   // no es del lote
        // la DISTRIBUIBLE solo sola
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarDestinos(
                List.of(DestinoMultiple.completa(1), DestinoMultiple.completa(4)), LOTE));
        AplicacionMultipleServicio.validarDestinos(List.of(DestinoMultiple.completa(4)), LOTE);
        AplicacionMultipleServicio.validarDestinos(List.of(DestinoMultiple.completa(1), new DestinoMultiple(2, 40)),
                LOTE);
    }

    @Test
    void capturaTotalSinRepetirInsumosNiAplicaciones() {
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarCaptura(CapturaActividad.VACIA));
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarCaptura(new CapturaActividad(
                List.of(), List.of(EventosServicioTest.insumo(0, 5, 1), EventosServicioTest.insumo(0, 3, 1)),
                List.of())));
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarCaptura(new CapturaActividad(
                List.of(EventosServicioTest.persona(1, 2, 1), EventosServicioTest.persona(1, 2, 2)), List.of(),
                List.of())));
        var dos = new RenglonAplicacion(0, 851, "OTRA", 1, 10,
                List.of(new RenglonInsumoCampo(0, 42, "X", "kg", 12, 1, 1, 1, 851)));
        // varias aplicaciones del programa sí (p. ej. un reporte del móvil, 24-dic-2026); la misma dos veces no
        AplicacionMultipleServicio.validarCaptura(new CapturaActividad(List.of(), List.of(),
                List.of(aplicacion(1), dos)));
        assertThrows(ErrorNegocio.class, () -> AplicacionMultipleServicio.validarCaptura(new CapturaActividad(
                List.of(), List.of(), List.of(dos, dos))));
    }

    @Test
    void procesaUnaActividadPorMelgaConLaMismaBoleta() throws Exception {
        EventosServicioTest.Falso repo = new EventosServicioTest.Falso();
        AplicacionMultipleServicio s = new AplicacionMultipleServicio(repo, melgas());
        CapturaActividad total = new CapturaActividad(List.of(EventosServicioTest.persona(1, 2, 4)), List.of(),
                List.of(aplicacion(8)));
        var p = s.procesar(9, EventosServicioTest.cab(HOY, 700),
                List.of(DestinoMultiple.completa(1), DestinoMultiple.completa(2), DestinoMultiple.completa(3)), total,
                HOY, true);
        assertEquals(3, p.ids().size());
        assertEquals(700, p.boleta());
        assertEquals("", p.aviso());
        assertEquals(total.total(), p.capturas().stream().mapToDouble(CapturaActividad::total).sum(), 1e-9);
        assertEquals(List.of(1, 2, 3), p.ids().stream().map(id -> repo.actividades.get(id).idMelga()).toList());
        // fecha futura y la distribuible con otras: no
        assertThrows(ErrorNegocio.class, () -> s.procesar(9, EventosServicioTest.cab(HOY.plusDays(1), 701),
                List.of(DestinoMultiple.completa(1)), total, HOY, false));
        assertThrows(ErrorNegocio.class, () -> s.procesar(9, EventosServicioTest.cab(HOY, 701),
                List.of(DestinoMultiple.completa(1), DestinoMultiple.completa(4)), total, HOY, false));
        // la boleta sugerida ya usada: la siguiente, con aviso
        var otra = s.procesar(9, EventosServicioTest.cab(HOY, 700), List.of(DestinoMultiple.completa(4)), total,
                HOY, true);
        assertEquals(701, otra.boleta());
        assertEquals(false, otra.aviso().isEmpty());
    }
}
