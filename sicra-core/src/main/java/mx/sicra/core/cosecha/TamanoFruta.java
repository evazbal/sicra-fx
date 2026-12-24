package mx.sicra.core.cosecha;

/** Categoría de {@code cat_tamano_fruta}: la clave es lo que se guarda en {@code cosechadetalle.TamanoFruta}. */
public record TamanoFruta(String clave, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
