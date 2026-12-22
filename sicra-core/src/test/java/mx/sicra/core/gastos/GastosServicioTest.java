package mx.sicra.core.gastos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de captura del gasto y guardado con su reparto. */
class GastosServicioTest {

    static class Falso implements GastosRepositorio {
        GastoActividad guardado = GastoActividad.VACIO;
        List<FilaReparto> filas = new ArrayList<>();
        List<LoteVigencia> lotes = RepartoGastoTest.LOTES;

        public GastoActividad gasto(int id) { return guardado; }
        public List<LoteVigencia> lotes(int e) { return lotes; }
        public void guardar(int id, GastoActividad g, List<FilaReparto> f) { guardado = g; filas = f; }
    }

    static RenglonManoObra persona(double unidades) {
        return new RenglonManoObra(0, 7, "JUAN", 50, "JORNAL", 9, 300, unidades);
    }

    @Test
    void renglonesSeValidan() {
        assertThrows(ErrorNegocio.class, () -> GastosServicio.validar(new GastoActividad(List.of(persona(0)),
                List.of(), List.of())));
        assertTrue(assertThrows(ErrorNegocio.class, () -> GastosServicio.validar(new GastoActividad(
                List.of(persona(1), persona(2)), List.of(), List.of()))).getMessage().contains("dos veces"));
        assertThrows(ErrorNegocio.class, () -> GastosServicio.validar(new GastoActividad(List.of(),
                List.of(new RenglonInsumo(0, 80, "DIESEL", "", 0, 25)), List.of())));
        LocalDate d = LocalDate.of(2026, 12, 1);
        assertThrows(ErrorNegocio.class, () -> GastosServicio.validar(new GastoActividad(List.of(), List.of(),
                List.of(new RenglonServicio(0, 90, "TALLER", "", 1, 0, d, d)))));
        assertThrows(ErrorNegocio.class, () -> GastosServicio.validar(new GastoActividad(List.of(), List.of(),
                List.of(new RenglonServicio(0, 90, "TALLER", "", 1, 10, d, d.minusDays(1))))));
        assertThrows(ErrorNegocio.class, () -> GastosServicio.validar(new GastoActividad(List.of(), List.of(),
                List.of(new RenglonServicio(0, 90, "TALLER", "", 1, 10, d, d.plusDays(400))))));
        GastoActividad v = GastosServicio.validar(new GastoActividad(List.of(persona(1.234)),
                List.of(new RenglonInsumo(0, 80, "DIESEL", "  fac   12 ", 10.005, 25.5)), List.of()));
        assertEquals(1.23, v.manoObra().get(0).unidades(), 1e-9);
        assertEquals("FAC 12", v.insumos().get(0).documento());
    }

    @Test
    void guardarRepartePorLaFechaYRepartirDeNuevoUsaLaNueva() throws Exception {
        Falso repo = new Falso();
        GastosServicio srv = new GastosServicio(repo);
        srv.guardar(8, 1, LocalDate.of(2026, 12, 1), RepartoGastoTest.gasto());
        assertEquals(3, repo.guardado.manoObra().size() + repo.guardado.insumos().size()
                + repo.guardado.servicios().size());
        assertTrue(repo.filas.stream().anyMatch(f -> f.idLote() == 2 && f.tipo() == TipoGasto.MANO_OBRA));
        srv.repartirDeNuevo(8, 1, LocalDate.of(2026, 12, 20));      // el lote 2 ya cerró
        assertTrue(repo.filas.stream().noneMatch(f -> f.idLote() == 2 && f.tipo() == TipoGasto.MANO_OBRA));
        repo.lotes = List.of();
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 1, LocalDate.of(2026, 12, 1), RepartoGastoTest.gasto()));
        srv.guardar(8, 1, LocalDate.of(2026, 12, 1), GastoActividad.VACIO);   // sin gasto no hace falta lote
        assertTrue(repo.filas.isEmpty());
    }
}
