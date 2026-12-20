package mx.sicra.core.insumos.catalogo;

/** Un ingrediente activo del catálogo {@code cat_ingrediente_activo} (hormona, bioestimulante, regulador…). */
public record IngredienteActivo(int id, String nombre, String abreviatura, String grupo, boolean activo) {

    @Override
    public String toString() {
        return nombre;
    }
}
