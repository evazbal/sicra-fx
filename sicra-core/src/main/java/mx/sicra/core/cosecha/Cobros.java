package mx.sicra.core.cosecha;

/** Abonos de cobranza registrados a un embarque. */
public record Cobros(int abonos, double importe) {

    public static final Cobros NINGUNO = new Cobros(0, 0);

    public boolean hay() {
        return abonos > 0;
    }
}
