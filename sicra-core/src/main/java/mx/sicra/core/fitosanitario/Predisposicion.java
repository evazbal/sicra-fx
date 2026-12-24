package mx.sicra.core.fitosanitario;

/** Factor nutricional o ambiental que predispone al agente, con su nivel. Fila de {@code fito_ficha_predisposicion}. */
public record Predisposicion(String factor, String nivel, String notas) {

    public Predisposicion {
        factor = Textos.limpio(factor);
        nivel = Textos.limpio(nivel).isEmpty() ? ReglasFito.NIVEL_POR_OMISION : nivel.strip();
        notas = Textos.limpio(notas);
    }

    public boolean vacio() {
        return factor.isEmpty();
    }
}
