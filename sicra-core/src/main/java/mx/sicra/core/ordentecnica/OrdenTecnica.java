package mx.sicra.core.ordentecnica;

import java.time.LocalDate;

/**
 * Orden técnica: la instrucción a campo para hacer una aplicación del programa en ciertas melgas del lote.
 *
 * @param melgas  identificación de las melgas, separadas por coma (como la imprime la orden)
 * @param plantas plantas de esas melgas
 */
public record OrdenTecnica(int folio, int idLote, int idAplicacion, String aplicacion, LocalDate fecha,
        double tanques, String observaciones, String melgas, int plantas) {

    public OrdenTecnica {
        aplicacion = aplicacion == null ? "" : aplicacion;
        observaciones = observaciones == null ? "" : observaciones;
        melgas = melgas == null ? "" : melgas;
    }
}
