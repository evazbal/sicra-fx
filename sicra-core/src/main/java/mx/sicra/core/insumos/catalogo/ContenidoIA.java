package mx.sicra.core.insumos.catalogo;

import java.math.BigDecimal;

/** Lo que trae un insumo de un ingrediente activo: concentración y unidad. */
public record ContenidoIA(int idIngrediente, String nombre, BigDecimal concentracion, UnidadIA unidad) {

    public ContenidoIA {
        concentracion = concentracion == null ? BigDecimal.ZERO : concentracion;
        unidad = unidad == null ? UnidadIA.PPM : unidad;
    }
}
