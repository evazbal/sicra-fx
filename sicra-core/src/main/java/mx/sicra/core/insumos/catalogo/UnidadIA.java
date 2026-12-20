package mx.sicra.core.insumos.catalogo;

/** Unidad de la concentración de un ingrediente activo (ENUM {@code insumo_ingrediente_activo.Unidad}). */
public enum UnidadIA {
    PPM("ppm", "ppm"), G_L("g_L", "g/L"), PORCENTAJE("porcentaje", "%");

    private final String clave;
    private final String etiqueta;

    UnidadIA(String clave, String etiqueta) {
        this.clave = clave;
        this.etiqueta = etiqueta;
    }

    /** Valor en la base. */
    public String clave() {
        return clave;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** De la base; desconocida o vacía = ppm. */
    public static UnidadIA deClave(String c) {
        for (UnidadIA u : values()) {
            if (u.clave.equals(c)) {
                return u;
            }
        }
        return PPM;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
