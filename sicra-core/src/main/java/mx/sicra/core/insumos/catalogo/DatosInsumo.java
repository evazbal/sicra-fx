package mx.sicra.core.insumos.catalogo;

import java.util.List;

/**
 * Lo que se captura de un insumo.
 *
 * @param categoria    una de {@link CatalogoInsumos#CATEGORIAS} (vacía = sin elegir)
 * @param formulacion  índice en {@link CatalogoInsumos#FORMULACIONES} (0 = sin elegir); se guarda así en
 *                     {@code OrdenMezcla}
 * @param estadoFisico SOLIDO / LIQUIDO, o {@code null} sin capturar
 * @param idUnidad     unidad de medida (0 = sin especificar)
 * @param familia      familia química ("" = sin especificar)
 * @param proteccion   índice en {@link CatalogoInsumos#GRADOS_PROTECCION}
 * @param nutrientes   solo se guardan si la categoría lleva composición (NUTRIENTE, ENMIENDA); en una mezcla se
 *                     derivan
 * @param ingredientes en una mezcla se derivan
 * @param componentes  receta, solo si {@code mezcla}
 */
public record DatosInsumo(String nombre, String fabricante, String categoria, int formulacion, String estadoFisico,
        int idUnidad, String ingredienteActivoTexto, double ce, double solubilidad, double ph, double densidad,
        String familia, int proteccion, Nutrientes nutrientes, List<ContenidoIA> ingredientes, boolean mezcla,
        List<ComponenteMezcla> componentes) {

    public DatosInsumo {
        nutrientes = nutrientes == null ? Nutrientes.VACIOS : nutrientes;
        ingredientes = ingredientes == null ? List.of() : List.copyOf(ingredientes);
        componentes = componentes == null ? List.of() : List.copyOf(componentes);
    }

    public DatosInsumo conNutrientes(Nutrientes n, List<ContenidoIA> ia) {
        return new DatosInsumo(nombre, fabricante, categoria, formulacion, estadoFisico, idUnidad,
                ingredienteActivoTexto, ce, solubilidad, ph, densidad, familia, proteccion, n, ia, mezcla, componentes);
    }
}
