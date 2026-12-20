package mx.sicra.core.melgas;

import java.util.List;

/**
 * Lo que muestra el selector de melga.
 *
 * @param melgas    en orden: predio, lote, melga (orden natural: A-2 antes que A-10), la DISTRIBUIBLE al final
 *                  de su lote
 * @param lotes     los del combo, en el mismo orden
 * @param cultivo   nombre del cultivo al que se limitó (al mover), o '' si no se limitó
 */
public record ConsultaMelgas(PedidoMelga pedido, List<MelgaElegible> melgas, List<LoteDeMelgas> lotes, String cultivo) {

    public ConsultaMelgas {
        melgas = List.copyOf(melgas);
        lotes = List.copyOf(lotes);
    }

    /** ¿Se puede elegir? (no es la de origen ni una ya agregada). */
    public boolean elegible(MelgaElegible m) {
        return m.id() != pedido.idMelgaOrigen() && !pedido.yaAgregadas().contains(m.id());
    }

    /** Etiqueta que acompaña al nombre, o {@code null}. */
    public String etiqueta(MelgaElegible m) {
        if (m.id() == pedido.idMelgaOrigen()) {
            return "actual";
        }
        if (pedido.yaAgregadas().contains(m.id())) {
            return "ya agregada";
        }
        String e = m.distribuible() ? "se reparte en el lote" : m.cosechada() ? "cosechada" : null;
        if (m.loteCerrado()) {
            return e == null ? "lote cerrado" : "lote cerrado · " + e;
        }
        return e;
    }
}
