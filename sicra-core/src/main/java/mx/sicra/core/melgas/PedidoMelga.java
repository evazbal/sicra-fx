package mx.sicra.core.melgas;

import java.util.Set;

/**
 * Qué melgas ofrece el selector.
 *
 * @param idLote        solo las de este lote (aunque esté cerrado); 0 = todas las de lotes activos
 * @param idMelgaOrigen al MOVER: la melga actual; limita a su mismo cultivo y ella se muestra «actual» sin poder
 *                      elegirse. 0 = sin origen
 * @param yaAgregadas   melgas que ya están (p. ej. en el reporte): se muestran «ya agregada», sin poder elegirse
 * @param incluirCerrados con {@code idLote}=0, también las melgas de lotes cerrados (marcadas «lote cerrado»)
 */
public record PedidoMelga(int idLote, int idMelgaOrigen, Set<Integer> yaAgregadas, boolean incluirCerrados) {

    public PedidoMelga {
        yaAgregadas = Set.copyOf(yaAgregadas);
    }

    public PedidoMelga(int idLote, int idMelgaOrigen, Set<Integer> yaAgregadas) {
        this(idLote, idMelgaOrigen, yaAgregadas, false);
    }

    /** El mismo pedido, con o sin los lotes cerrados. */
    public PedidoMelga conCerrados(boolean incluir) {
        return new PedidoMelga(idLote, idMelgaOrigen, yaAgregadas, incluir);
    }

    /** Mover algo de una melga a otra del mismo cultivo. */
    public static PedidoMelga mover(int idMelgaOrigen) {
        return new PedidoMelga(0, idMelgaOrigen, Set.of());
    }

    /** Agregar melgas de un lote, sin repetir las que ya están. */
    public static PedidoMelga delLote(int idLote, Set<Integer> yaAgregadas) {
        return new PedidoMelga(idLote, 0, yaAgregadas);
    }
}
