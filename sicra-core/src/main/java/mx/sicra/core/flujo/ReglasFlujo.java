package mx.sicra.core.flujo;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Escenario;
import mx.sicra.core.flujo.FlujoEfectivoDAO.SiembraPlaneada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Validaciones de captura del flujo de efectivo, las mismas para la pantalla JavaFX y la de Swing. Un dato raro es un
 * error de captura: se rechaza con un mensaje claro en lugar de dejar que el flujo lo ignore en silencio.
 */
public final class ReglasFlujo {

    /** Tope de la ventana para promediar distribuibles (meses hacia atrás desde el corte). */
    public static final int MAX_MESES_PROMEDIO = 36;

    private ReglasFlujo() {
    }

    /** Escenario: nombre, Desde y Hasta obligatorios, Desde antes de Hasta, ventana de promedio 0–36 meses. */
    public static void validarEscenario(Escenario e) {
        if (e.nombre == null || e.nombre.isBlank() || e.fechaInicio == null || e.fechaFin == null) {
            throw new ErrorNegocio("Nombre, Desde y Hasta son obligatorios.");
        }
        if (!e.fechaInicio.isBefore(e.fechaFin)) {
            throw new ErrorNegocio("La fecha Desde debe ser anterior a Hasta.");
        }
        if (e.mesesPromedioDistribuible < 0 || e.mesesPromedioDistribuible > MAX_MESES_PROMEDIO) {
            throw new ErrorNegocio("Los meses para promediar los distribuibles van de 0 a " + MAX_MESES_PROMEDIO + ".");
        }
    }

    /** Otro movimiento: concepto y fecha de inicio obligatorios, monto no negativo, término no antes del inicio. */
    public static void validarMovimiento(MovimientoManual m) {
        if (m.idConcepto <= 0) {
            throw new ErrorNegocio("selecciona un concepto.");
        }
        if (m.fecha == null) {
            throw new ErrorNegocio("captura la fecha de inicio (dd/MM/yyyy).");
        }
        if (m.monto < 0) {
            throw new ErrorNegocio("el monto no puede ser negativo (el concepto ya dice si es ingreso o gasto).");
        }
        if (m.fechaFinRecurrencia != null && m.fechaFinRecurrencia.isBefore(m.fecha)) {
            throw new ErrorNegocio("el fin del término no puede ser anterior a la fecha de inicio.");
        }
    }

    /** Cosecha estimada: rendimiento y precio no negativos, merma de 0 a 100 %. */
    public static void validarCosecha(CosechaEstimada c) {
        validarVenta(c.rendimientoPorPlanta, c.precioPorUnidad, c.mermaPct);
    }

    /** Siembra planificada: fecha de siembra obligatoria, inducción no antes de la siembra, cifras válidas. */
    public static void validarSiembra(SiembraPlaneada s) {
        if (s.fechaSiembra == null) {
            throw new ErrorNegocio("captura la fecha de siembra (dd/MM/yyyy).");
        }
        if (s.fechaInduccion != null && s.fechaInduccion.isBefore(s.fechaSiembra)) {
            throw new ErrorNegocio("la inducción no puede ser anterior a la siembra.");
        }
        if (s.superficie < 0 || s.plantas < 0) {
            throw new ErrorNegocio("la superficie y las plantas no pueden ser negativas.");
        }
        validarVenta(s.rendimientoPorPlanta, s.precioPorUnidad, s.mermaPct);
    }

    private static void validarVenta(double rendimiento, double precio, double merma) {
        if (rendimiento < 0 || precio < 0) {
            throw new ErrorNegocio("el rendimiento y el precio no pueden ser negativos.");
        }
        if (merma < 0 || merma > 100) {
            throw new ErrorNegocio("la merma va de 0 a 100 %.");
        }
    }

    /**
     * Tasa SEMANAL del overhead (gastos distribuibles): Σ distribuibles de la ventana ÷ semanas de la ventana
     * {@code [desde, hasta]}; 0 si la ventana no tiene días.
     */
    public static double tasaSemanalOverhead(double sumaDistribuibles, LocalDate desde, LocalDate hasta) {
        double semanas = ChronoUnit.DAYS.between(desde, hasta) / 7.0;
        return semanas > 0 ? sumaDistribuibles / semanas : 0;
    }

    /** Ventana de promedio efectiva: la capturada, recortada a 0–36 meses. */
    public static int mesesPromedio(int capturados) {
        return Math.max(0, Math.min(MAX_MESES_PROMEDIO, capturados));
    }
}
