package mx.sicra.core.variedades;

/** Tipo de material vegetal ({@code variedades.Tipo}). */
public enum TipoVariedad {
    VARIEDAD("Variedad"),
    HIBRIDO("Híbrido"),
    CLON("Clon");

    private final String etiqueta;

    TipoVariedad(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
