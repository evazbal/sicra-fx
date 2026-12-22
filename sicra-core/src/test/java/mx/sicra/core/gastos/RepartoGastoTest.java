package mx.sicra.core.gastos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reparto del gasto entre lotes (fuente única). */
class RepartoGastoTest {

    static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    // Lote 1: 3 ha todo diciembre; lote 2: 1 ha, cierra el 10/12.
    static final List<LoteVigencia> LOTES = List.of(new LoteVigencia(1, 3, LocalDate.of(2026, 1, 1), null),
            new LoteVigencia(2, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 10)),
            new LoteVigencia(3, 0, LocalDate.of(2026, 1, 1), null));          // sin superficie: no cuenta

    static GastoActividad gasto() {
        return new GastoActividad(List.of(new RenglonManoObra(0, 7, "JUAN", 50, "JORNAL", 9, 300, 2)),
                List.of(new RenglonInsumo(0, 80, "DIESEL", "F-1", 100, 25)),
                List.of(new RenglonServicio(0, 90, "TALLER", "", 1, 1000, LocalDate.of(2026, 12, 9),
                        LocalDate.of(2026, 12, 12))));
    }

    @Test
    void proporcionPorSuperficieYCantidadSegunElTipo() {
        Reparto r = RepartoGasto.repartir(D1, gasto(), LOTES);
        assertEquals(600, r.importe(TipoGasto.MANO_OBRA), 1e-9);
        assertEquals(2500, r.importe(TipoGasto.INSUMO), 1e-9);
        FilaReparto mo = r.filas().stream().filter(f -> f.tipo() == TipoGasto.MANO_OBRA && f.idLote() == 2)
                .findFirst().orElseThrow();
        assertEquals(150, mo.importe(), 1e-9);
        assertEquals(2, mo.cantidad(), 1e-9);                     // mano de obra: cantidad completa
        FilaReparto ins = r.filas().stream().filter(f -> f.tipo() == TipoGasto.INSUMO && f.idLote() == 1)
                .findFirst().orElseThrow();
        assertEquals(75, ins.cantidad(), 1e-9);                   // insumo: la parte del lote
        assertEquals(0.75, ins.proporcion(), 1e-9);
    }

    @Test
    void serviciosDiaPorDiaConLotesDeCadaDia() {
        Reparto r = RepartoGasto.repartir(D1, gasto(), LOTES);
        assertEquals(1000, r.importe(TipoGasto.SERVICIO), 1e-6);
        // 9 y 10: los dos lotes; 11 y 12: solo el 1
        assertEquals(6, r.filas().stream().filter(f -> f.tipo() == TipoGasto.SERVICIO).count());
        assertEquals(250, r.filas().stream().filter(f -> f.tipo() == TipoGasto.SERVICIO
                && f.fecha().equals(LocalDate.of(2026, 12, 12))).findFirst().orElseThrow().importe(), 1e-9);
        assertTrue(r.avisos().isEmpty());
    }

    @Test
    void sinLotesNoSeReparteYDiasOmitidosSeAvisan() {
        var abiertos = List.of(new LoteVigencia(1, 3, LocalDate.of(2026, 12, 11), null));
        assertTrue(assertThrows(ErrorNegocio.class, () -> RepartoGasto.repartir(D1, gasto(), abiertos)).getMessage()
                .contains("01/12/2026"));
        var soloServicio = new GastoActividad(List.of(), List.of(), gasto().servicios());
        Reparto r = RepartoGasto.repartir(D1, soloServicio, abiertos);
        assertEquals(1000, r.importe(TipoGasto.SERVICIO), 1e-6);    // todo en el 11 y el 12
        assertEquals(List.of(LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 10)), r.avisos().get(0).diasOmitidos());
        var tarde = new GastoActividad(List.of(), List.of(), List.of(new RenglonServicio(0, 90, "TALLER", "", 1, 10,
                D1, D1)));
        assertThrows(ErrorNegocio.class, () -> RepartoGasto.repartir(D1, tarde, abiertos));
        assertEquals(0, RepartoGasto.repartir(D1, GastoActividad.VACIO, List.of()).filas().size());
    }
}
