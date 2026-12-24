package mx.sicra.core.cobranza;

/** Medio con que se recibió un abono (columna {@code cobranza_embarques.FuentePago}). */
public enum MedioPago {
    EFECTIVO("Efectivo"),
    CHEQUE("Cheque"),
    TRANSFERENCIA("Transferencia"),
    OTRO("Otro");

    private final String etiqueta;

    MedioPago(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Valor guardado en la base. */
    public String bd() {
        return name();
    }

    /** Desde la base; null si no lo reconoce. */
    public static MedioPago de(String bd) {
        if (bd == null) {
            return null;
        }
        for (MedioPago m : values()) {
            if (m.name().equalsIgnoreCase(bd.trim())) {
                return m;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
