package mx.sicra.core.gastos;

import java.time.LocalDate;

/**
 * Un lote que puede recibir gasto: activo, con superficie de melgas en producción (activas, sin cosechar y que no son
 * la melga «a distribuir») y abierto entre {@code apertura} y {@code cierre} ({@code null} = sigue abierto).
 */
public record LoteVigencia(int idLote, double superficie, LocalDate apertura, LocalDate cierre) {

    public boolean vigente(LocalDate fecha) {
        return apertura != null && !apertura.isAfter(fecha) && (cierre == null || !cierre.isBefore(fecha));
    }
}
