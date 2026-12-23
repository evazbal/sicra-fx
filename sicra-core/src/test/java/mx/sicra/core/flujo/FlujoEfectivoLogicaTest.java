package mx.sicra.core.flujo;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import mx.sicra.core.flujo.FlujoEfectivoDAO.FilaPeriodo;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Periodicidad;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.FilaFlujo;
import mx.sicra.core.flujo.FlujoEfectivoLogica.ModoProyeccion;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import mx.sicra.core.flujo.FlujoEfectivoLogica.Recurrencia;
import org.junit.jupiter.api.Test;

/** Las reglas puras del flujo: periodos, recurrencias, ingreso de cosecha y armado con saldo acumulado. */
class FlujoEfectivoLogicaTest {

    static LocalDate d(int a, int m, int dia) {
        return LocalDate.of(a, m, dia);
    }

    @Test
    void periodosArrancanEnDesde() {
        LocalDate origen = d(2026, 11, 1);   // domingo
        assertEquals(origen, Periodicidad.SEMANAL.inicio(d(2026, 11, 3), origen));
        assertEquals(d(2026, 11, 8), Periodicidad.SEMANAL.inicio(d(2026, 11, 8), origen));
        assertEquals(origen.minusDays(1), Periodicidad.SEMANAL.inicio(d(2026, 10, 30), origen), "antes = fuera");
        assertEquals(d(2026, 11, 16), Periodicidad.QUINCENAL.inicio(d(2026, 11, 20), origen));
        assertEquals(d(2026, 12, 1), Periodicidad.QUINCENAL.siguienteInicio(d(2026, 11, 16)));
        assertEquals(d(2027, 2, 1), Periodicidad.MENSUAL.inicio(d(2027, 2, 28), origen));
        assertEquals(d(2026, 11, 8), Periodicidad.SEMANAL.primerPeriodoFuturo(d(2026, 11, 4), origen));
        assertEquals(origen, Periodicidad.SEMANAL.primerPeriodoFuturo(d(2026, 10, 1), origen));
    }

    @Test
    void recurrencias() {
        MovimientoManual renta = new MovimientoManual(true, 1000, d(2026, 10, 15), Recurrencia.MENSUAL, d(2027, 1, 20), "Renta");
        assertEquals(List.of(d(2026, 11, 15), d(2026, 12, 15), d(2027, 1, 15)),
                FlujoEfectivoLogica.expandir(renta, d(2026, 11, 1), d(2027, 6, 30)), "respeta inicio del flujo y fin");
        MovimientoManual unico = new MovimientoManual(false, 5, d(2026, 12, 1), Recurrencia.UNICA, null, "Crédito");
        assertEquals(List.of(d(2026, 12, 1)), FlujoEfectivoLogica.expandir(unico, d(2026, 11, 1), d(2027, 1, 1)));
        assertEquals(d(2026, 12, 15), Recurrencia.QUINCENAL.siguiente(d(2026, 12, 1)));
        assertNull(Recurrencia.UNICA.siguiente(d(2026, 12, 1)));
        assertEquals(ModoProyeccion.NINGUNO, ModoProyeccion.parse("raro"));
    }

    @Test
    void ingresoDeCosecha() {
        assertEquals(42000, FlujoEfectivoLogica.ingreso(true, 10000, 2, 65, 6), 1e-6);
        assertEquals(0, FlujoEfectivoLogica.ingreso(false, 10000, 2, 0, 6));
        assertEquals(0, FlujoEfectivoLogica.ingreso(true, 10000, 2, 0, 0), "sin precio no hay ingreso");
        assertEquals(0, FlujoEfectivoLogica.factorMerma(150), "la merma nunca da factor negativo");
        CosechaEstimada c = new CosechaEstimada();
        c.plantas = 1000; c.rendimientoPorPlanta = 1; c.precioPorUnidad = 10; c.mermaPct = 10;
        assertEquals(9000, c.ingreso(), 1e-6);
    }

    @Test
    void armaSaldoAcumuladoSinHuecos() {
        LocalDate desde = d(2026, 11, 1), hasta = d(2027, 1, 31);
        FilaPeriodo real = new FilaPeriodo();
        real.inicio = desde; real.manoObra = 100; real.insumos = 50; real.distribuibles = 30;
        CosechaEstimada c = new CosechaEstimada();
        c.fechaCosecha = d(2027, 1, 10); c.plantas = 100; c.rendimientoPorPlanta = 1; c.precioPorUnidad = 10;
        MovimientoManual renta = new MovimientoManual(true, 20, d(2026, 11, 5), Recurrencia.MENSUAL, null, "Renta");
        List<FilaFlujo> f = FlujoEfectivoLogica.armar(List.of(real), List.of(c), List.of(renta), 500,
                Periodicidad.MENSUAL, desde, hasta, d(2026, 11, 30), ModoProyeccion.NINGUNO, Map.of(), 0);
        assertEquals(3, f.size());
        assertEquals(180, f.get(0).gastoCultivo, 1e-9);
        assertEquals(20, f.get(1).otrosGastos, 1e-9);
        assertEquals(1000, f.get(2).ingresoCosecha, 1e-9);
        assertEquals(500 - 200, f.get(0).saldoAcumulado, 1e-9);
        assertEquals(300 - 20, f.get(1).saldoAcumulado, 1e-9);
        assertEquals(280 + 980, f.get(2).saldoAcumulado, 1e-9);
    }

    @Test
    void hibridoCompletaElPeriodoDelCorteYNoPisaLoReal() {
        LocalDate desde = d(2026, 11, 2), hasta = d(2026, 11, 29);   // 4 semanas desde lunes
        FilaPeriodo real = new FilaPeriodo();
        real.inicio = desde; real.insumos = 70;
        LocalDate corte = d(2026, 11, 4);   // miércoles de la 1.ª semana: quedan 4 días por proyectar
        Map<LocalDate, Double> directo = Map.of(d(2026, 11, 9), 300.0, d(2026, 11, 16), 0.0);
        List<FilaFlujo> f = FlujoEfectivoLogica.armar(List.of(real), List.of(), List.of(), 0,
                Periodicidad.SEMANAL, desde, hasta, corte, ModoProyeccion.HIBRIDO, directo, 70);
        assertEquals(4, f.size());
        assertEquals(70 + 40, f.get(0).gastoCultivo, 1e-9, "real + overhead de los 4 días restantes");
        assertTrue(f.get(0).gastoProyectado);
        assertEquals(70, f.get(0).gastoCultivoReal(), 1e-9);
        assertEquals(300 + 70, f.get(1).gastoCultivo, 1e-9);
        assertEquals(70, f.get(3).gastoCultivo, 1e-9, "sin plantilla solo el overhead semanal");
    }
}
