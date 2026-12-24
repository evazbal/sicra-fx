package mx.sicra.core.movil;

/** Estado de un reporte de campo en la bandeja ({@code movil_actividad_reportada.estado}). */
public enum EstadoReporte {
    PENDIENTE("Pendiente"), VALIDADA("Aplicada"), RECHAZADA("Rechazada");

    private final String etiqueta;

    EstadoReporte(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public static EstadoReporte de(String bd) {
        for (EstadoReporte e : values()) {
            if (e.name().equalsIgnoreCase(bd == null ? "" : bd.trim())) {
                return e;
            }
        }
        return PENDIENTE;
    }
}
