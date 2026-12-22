package mx.sicra.core.programas;

import java.time.LocalDate;

/**
 * Área de aplicación de una aplicación del programa (pestaña «Melgas destino»): todo el lote, algunas melgas (con
 * cuántas tiene marcadas) o sin definir.
 */
public record AreaAplicacion(int idAplicacion, String descripcion, LocalDate fecha, DestinoAplicacion modo,
        int melgas) {

    /** Definida = todo el lote, o algunas melgas con al menos una marcada (misma regla que ProgNutUI al cerrar). */
    public boolean definida() {
        return modo == DestinoAplicacion.TODO_LOTE || (modo == DestinoAplicacion.ALGUNAS_MELGAS && melgas > 0);
    }

    /** Texto corto para la lista: «Todo el lote», «3 melgas», «Sin definir». */
    public String texto() {
        if (!definida()) {
            return "Sin definir";
        }
        return modo == DestinoAplicacion.TODO_LOTE ? "Todo el lote" : melgas == 1 ? "1 melga" : melgas + " melgas";
    }
}
