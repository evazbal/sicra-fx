package mx.sicra.core.movil;

/** Qué reportes muestra la bandeja. */
public enum FiltroBandeja {
    PENDIENTES("Pendientes"), CON_APLICADAS("Pendientes + aplicadas"), TODAS("Todas");

    private final String etiqueta;

    FiltroBandeja(String etiqueta) {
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
