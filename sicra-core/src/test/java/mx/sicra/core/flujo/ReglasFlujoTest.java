package mx.sicra.core.flujo;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Escenario;
import mx.sicra.core.flujo.FlujoEfectivoDAO.SiembraPlaneada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import mx.sicra.core.flujo.FlujoEfectivoLogica.Recurrencia;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class ReglasFlujoTest {

    static String falla(Runnable r) {
        return assertThrows(ErrorNegocio.class, r::run).getMessage();
    }

    @Test
    void escenario() {
        Escenario e = new Escenario();
        assertEquals("Nombre, Desde y Hasta son obligatorios.", falla(() -> ReglasFlujo.validarEscenario(e)));
        e.nombre = "Flujo";
        e.fechaInicio = LocalDate.of(2027, 1, 1);
        e.fechaFin = LocalDate.of(2026, 1, 1);
        assertEquals("La fecha Desde debe ser anterior a Hasta.", falla(() -> ReglasFlujo.validarEscenario(e)));
        e.fechaFin = LocalDate.of(2027, 12, 31);
        e.mesesPromedioDistribuible = 40;
        assertTrue(falla(() -> ReglasFlujo.validarEscenario(e)).contains("0 a 36"));
        e.mesesPromedioDistribuible = 6;
        ReglasFlujo.validarEscenario(e);
        assertEquals(36, ReglasFlujo.mesesPromedio(99));
        assertEquals(0, ReglasFlujo.mesesPromedio(-1));
    }

    @Test
    void movimientoCosechaYSiembra() {
        MovimientoManual m = new MovimientoManual(true, 10, null, Recurrencia.MENSUAL, null, "Renta");
        assertEquals("selecciona un concepto.", falla(() -> ReglasFlujo.validarMovimiento(m)));
        m.idConcepto = 3;
        assertTrue(falla(() -> ReglasFlujo.validarMovimiento(m)).startsWith("captura la fecha"));
        m.fecha = LocalDate.of(2026, 5, 1);
        m.fechaFinRecurrencia = LocalDate.of(2026, 4, 1);
        assertTrue(falla(() -> ReglasFlujo.validarMovimiento(m)).contains("fin del término"));
        m.fechaFinRecurrencia = null;
        m.monto = -1;
        assertTrue(falla(() -> ReglasFlujo.validarMovimiento(m)).contains("negativo"));
        m.monto = 0;
        ReglasFlujo.validarMovimiento(m);

        CosechaEstimada c = new CosechaEstimada();
        c.mermaPct = 120;
        assertEquals("la merma va de 0 a 100 %.", falla(() -> ReglasFlujo.validarCosecha(c)));
        c.mermaPct = 100;
        ReglasFlujo.validarCosecha(c);

        SiembraPlaneada s = new SiembraPlaneada();
        assertTrue(falla(() -> ReglasFlujo.validarSiembra(s)).contains("fecha de siembra"));
        s.fechaSiembra = LocalDate.of(2026, 8, 1);
        s.fechaInduccion = LocalDate.of(2026, 7, 1);
        assertEquals("la inducción no puede ser anterior a la siembra.", falla(() -> ReglasFlujo.validarSiembra(s)));
        s.fechaInduccion = null;
        ReglasFlujo.validarSiembra(s);
    }

    @Test
    void tasaSemanalDelOverhead() {
        assertEquals(100, ReglasFlujo.tasaSemanalOverhead(700, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 2, 19)), 1e-9);
        assertEquals(0, ReglasFlujo.tasaSemanalOverhead(700, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 1)));
    }
}
