package mx.sicra.core.aplicaciones;

import java.util.Set;

/**
 * Qué aplicaciones ofrece el selector.
 *
 * @param idPrograma  programa de nutrición del lote
 * @param yaAgregadas aplicaciones que ya están (p. ej. en el reporte de campo): «ya agregada», sin poder elegirse
 */
public record PedidoAplicacion(int idPrograma, Set<Integer> yaAgregadas) {

    public PedidoAplicacion {
        yaAgregadas = Set.copyOf(yaAgregadas);
    }

    public static PedidoAplicacion delPrograma(int idPrograma) {
        return new PedidoAplicacion(idPrograma, Set.of());
    }
}
