package mx.sicra.core.tren;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Lo que el modelo necesita para ubicar una melga: la fecha de referencia ({@code hoy}), sus fechas y los umbrales.
 *
 * @param induccion       primer pase de inducción floral; null = sin inducir
 * @param cosechaObjetivo cosecha objetivo EFECTIVA de la melga; null = sin objetivo
 */
public record ContextoFenologico(LocalDate hoy, LocalDate siembra, LocalDate induccion, LocalDate cosechaObjetivo,
        ParametrosTren parametros) {

    /** Inducción objetivo = cosecha objetivo − ciclo post-inducción; null sin objetivo. */
    public LocalDate induccionObjetivo() {
        return cosechaObjetivo == null ? null : cosechaObjetivo.minusDays(parametros.cosechaPostInduccion());
    }

    /** Días de la siembra a la inducción objetivo (la edad a la que habría que inducir); null sin objetivo. */
    public Long diasSiembraAInduccionObjetivo() {
        LocalDate io = induccionObjetivo();
        return io == null || siembra == null ? null : ChronoUnit.DAYS.between(siembra, io);
    }
}
