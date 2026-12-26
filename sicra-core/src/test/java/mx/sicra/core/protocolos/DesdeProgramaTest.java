package mx.sicra.core.protocolos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de «Crear desde programa», sin base. */
class DesdeProgramaTest {

    private static DesdePrograma.Aplicacion ap(int id, String desc, LocalDate f, int agua,
            DesdePrograma.Insumo... ins) {
        return new DesdePrograma.Aplicacion(id, desc, f, agua, List.of(ins));
    }

    private static DesdePrograma.Insumo in(int id, double dosis) {
        return new DesdePrograma.Insumo(id, dosis);
    }

    @Test
    void ddsInsumosSumadosYPreSiembra() {
        LocalDate siembra = LocalDate.of(2025, 4, 18);
        var plan = DesdePrograma.plan(List.of(
                ap(1, "Preparación", LocalDate.of(2025, 4, 8), 0),
                ap(2, "Fertilización", LocalDate.of(2025, 6, 17), 2000, in(10, 5), in(11, 2), in(10, 1.5)),
                ap(3, " ", LocalDate.of(2025, 7, 1), 1500, in(12, 3))), siembra);
        assertEquals(3, plan.eventos().size());
        assertEquals(-10, plan.eventos().get(0).dds());
        assertEquals(60, plan.eventos().get(1).dds());
        assertEquals(6.5, plan.eventos().get(1).insumos().get(10), 1e-9);
        assertEquals(List.of(10, 11), List.copyOf(plan.eventos().get(1).insumos().keySet()), "orden del programa");
        assertEquals("Aplicación del 01/07/2025", plan.eventos().get(2).descripcion());
        assertEquals(3, plan.insumos());
        assertEquals(1, plan.sumados());
        assertEquals(1, plan.preSiembra());
    }

    @Test
    void datosRarosSeSenalan() {
        LocalDate f = LocalDate.of(2026, 1, 10);
        assertThrows(ErrorNegocio.class, () -> DesdePrograma.plan(List.of(), f), "sin aplicaciones");
        assertThrows(ErrorNegocio.class, () -> DesdePrograma.plan(List.of(ap(1, "x", f, 0)), null), "sin siembra");
        ErrorNegocio despues = assertThrows(ErrorNegocio.class,
                () -> DesdePrograma.plan(List.of(ap(1, "x", f, 0)), f.plusDays(1)));
        assertTrue(despues.getMessage().contains("ORIGINAL"), despues.getMessage());
        assertThrows(ErrorNegocio.class, () -> DesdePrograma.plan(List.of(ap(1, "x", f, 0),
                ap(2, "y", f.plusDays(400), 0)), f.plusDays(800)), "DDS < -365");
        assertThrows(ErrorNegocio.class, () -> DesdePrograma.plan(List.of(ap(1, "x", f, -1)), f), "agua negativa");
        assertThrows(ErrorNegocio.class, () -> DesdePrograma.plan(List.of(ap(1, "x", f, 0, in(1, -2))), f));
        assertThrows(ErrorNegocio.class, () -> DesdePrograma.plan(List.of(ap(1, "x", f, 0, in(1, 60000),
                in(1, 60000))), f), "suma mayor que el máximo");
        String larga = "d".repeat(200);
        assertEquals(ProtocolosServicio.MAX_DESC_EVENTO,
                DesdePrograma.plan(List.of(ap(1, larga, f, 0)), f).eventos().get(0).descripcion().length());
    }
}
