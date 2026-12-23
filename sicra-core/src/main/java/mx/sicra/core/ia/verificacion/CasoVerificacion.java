package mx.sicra.core.ia.verificacion;

/**
 * Lo que se verifica ({@code ia_verificacion.tipo_caso}), con su nombre en español. Una sola lista para el filtro de
 * la bitácora, la columna «Caso» y los reportes.
 */
public enum CasoVerificacion {
    SUELO("Suelo (pre-siembra)"),
    FOLIAR("Foliar (DOP)"),
    ALERTAS("Alertas de campo"),
    APLICACION("Aplicación"),
    SEGUIMIENTO("Seguimiento nutricional"),
    TREN("Tren de seguimiento");

    private final String etiqueta;

    CasoVerificacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String clave() {
        return name();
    }

    public String etiqueta() {
        return etiqueta;
    }

    /**
     * El caso en español; un valor que no está en el catálogo se devuelve tal cual (no se le inventa un nombre).
     */
    public static String etiquetaDe(String clave) {
        if (clave == null || clave.isBlank()) {
            return "";
        }
        for (CasoVerificacion c : values()) {
            if (c.name().equals(clave)) {
                return c.etiqueta;
            }
        }
        return clave;
    }
}
