package mx.sicra.core.cosecha;

/** Destino de la fruta del embarque (columna {@code embarques.DestinoFruta}). */
public enum Destino {
    EMPAQUE("Empaque"), NACIONAL("Nacional"), INDUSTRIA("Industria"), OTRA("Otra");

    private final String etiqueta;

    Destino(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public String bd() {
        return name();
    }

    /** null si no es un valor conocido. */
    public static Destino de(String bd) {
        if (bd != null) {
            for (Destino d : values()) {
                if (d.name().equals(bd.trim())) {
                    return d;
                }
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
