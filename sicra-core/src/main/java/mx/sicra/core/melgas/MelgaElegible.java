package mx.sicra.core.melgas;

import java.time.LocalDate;

/**
 * Una melga como la ofrece el selector.
 *
 * @param implicita    melga espejo de un lote sin subdividir (multicultivo): representa «todo el lote»
 * @param distribuible melga «DISTRIBUIBLE» del lote: su costo se reparte entre las melgas del lote
 * @param loteCerrado  su lote ya no está activo (para corregir capturas de ciclos pasados)
 */
public record MelgaElegible(int id, String identificacion, int idLote, String lote, String predio, String ciclo,
        int idCultivo, String cultivo, double superficie, int plantas, LocalDate siembra, boolean cosechada,
        boolean distribuible, boolean implicita, boolean loteCerrado) {

    /** Lo que se muestra como nombre de la melga. */
    public String nombre() {
        return implicita ? "Todo el lote" : identificacion;
    }
}
