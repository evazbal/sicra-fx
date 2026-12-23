package mx.sicra.core.requisicion;

/** Un componente de la receta de una mezcla, con la unidad en que está la cantidad. */
public record ComponenteReceta(int idInsumo, String nombre, double cantidad, String unidad) {
}
