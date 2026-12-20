package mx.sicra.core.insumos.catalogo;

/** Unidad de medida del insumo ({@code cat_unidad_insumo}): de la dosis por hectárea y de la existencia. */
public record UnidadMedida(int id, String clave, String nombre, String abreviatura) {

    /** «(sin especificar)», id 0. */
    public static final UnidadMedida SIN_ESPECIFICAR = new UnidadMedida(0, "", "(sin especificar)", "");

    @Override
    public String toString() {
        if (id == 0) {
            return nombre;
        }
        return nombre + (abreviatura == null || abreviatura.isEmpty() ? "" : " (" + abreviatura + ")");
    }
}
