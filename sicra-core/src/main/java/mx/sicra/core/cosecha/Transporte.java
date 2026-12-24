package mx.sicra.core.cosecha;

/** Tipo de transporte del embarque (columna {@code embarques.TipoTransporte}, con el texto histórico). */
public enum Transporte {
    PICK_UP("PICK UP", "Pick Up"), CAM_3_TON("CAM 3 TON", "3.5 Ton"), RABON("RABON", "Rabón"),
    TORTON("TORTON", "Torton"), TRAILER("TRAILER", "Trailer"), TERMO("TERMO", "Termo"),
    REMOLQUE("REMOLQUE", "Remolque"), OTRO("OTRO", "Otro");

    private final String bd;
    private final String etiqueta;

    Transporte(String bd, String etiqueta) {
        this.bd = bd;
        this.etiqueta = etiqueta;
    }

    public String bd() {
        return bd;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** null si no es un valor conocido. */
    public static Transporte de(String bd) {
        if (bd != null) {
            for (Transporte t : values()) {
                if (t.bd.equals(bd.trim())) {
                    return t;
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
