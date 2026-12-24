package mx.sicra.core.cobranza;

/** Situación de cobro de un embarque (misma regla que la vista {@code v_embarque_cobranza}, V249). */
public enum EstadoCobro {
    /** Sin ningún abono. */
    PENDIENTE("Pendiente"),
    /** Con abonos, pero aún con saldo. */
    PARCIAL("Parcial"),
    /** Lo cobrado cubre lo facturado. */
    PAGADO("Pagado");

    private final String etiqueta;

    EstadoCobro(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Desde el texto de la base («PENDIENTE», «PARCIAL», «PAGADO»); null si no lo reconoce. */
    public static EstadoCobro de(String bd) {
        if (bd == null) {
            return null;
        }
        for (EstadoCobro e : values()) {
            if (e.name().equalsIgnoreCase(bd.trim())) {
                return e;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
