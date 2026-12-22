package mx.sicra.core.gastos;

/** Un lote que ya recibió gasto distribuible (para el reporte por lote). */
public record LoteConGasto(int idLote, String nombre) {
}
