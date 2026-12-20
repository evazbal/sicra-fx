package mx.sicra.core.aplicaciones;

import java.util.List;

/**
 * Lo que muestra el selector de aplicación.
 *
 * @param aplicaciones por fecha
 * @param sugerida     la elegible de fecha más cercana a hoy (0 si ninguna)
 */
public record ConsultaAplicaciones(PedidoAplicacion pedido, List<AplicacionElegible> aplicaciones, int sugerida) {

    public ConsultaAplicaciones {
        aplicaciones = List.copyOf(aplicaciones);
    }

    /** ¿Se puede elegir? (tiene insumos y no está ya agregada). */
    public boolean elegible(AplicacionElegible a) {
        return a.insumos() > 0 && !pedido.yaAgregadas().contains(a.id());
    }

    /** Etiqueta que acompaña a la descripción, o {@code null}. */
    public String etiqueta(AplicacionElegible a) {
        if (a.insumos() == 0) {
            return "sin insumos";
        }
        if (pedido.yaAgregadas().contains(a.id())) {
            return "ya agregada";
        }
        if (a.sinPrecio() > 0) {
            return a.sinPrecio() == 1 ? "1 insumo sin precio" : a.sinPrecio() + " insumos sin precio";
        }
        return null;
    }
}
