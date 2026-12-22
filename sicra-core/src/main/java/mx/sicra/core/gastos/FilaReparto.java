package mx.sicra.core.gastos;

import java.time.LocalDate;

/**
 * Lo que le toca a un lote de un renglón de gasto (renglón de {@code gasto_distribuido_lote_detalle}).
 *
 * @param idConcepto persona (mano de obra), insumo o servicio
 * @param cantidad   mano de obra y servicios: la cantidad completa; insumos: la parte del lote
 * @param importe    lo que le toca al lote, a 4 decimales
 */
public record FilaReparto(LocalDate fecha, int idLote, TipoGasto tipo, int idConcepto, double cantidad,
        double precio, double importe, double proporcion) {
}
