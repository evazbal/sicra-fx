package mx.sicra.core.insumos.catalogo;

import java.util.List;

/** Lo que se deriva de la receta: composición, ingredientes activos (ppm), costo $/kg y masa del lote. */
public record ResultadoMezcla(Nutrientes nutrientes, List<ContenidoIA> ingredientes, double precioPorKg,
        double masaTotalKg) {
}
