package mx.sicra.core.cultivos;

/** Cuántos registros de una tabla usan el cultivo (para explicar por qué no se puede eliminar). */
public record UsoCultivo(String tabla, String singular, String plural, int registros) {

    /** «3 lotes», «1 variedad»… */
    public String texto() {
        return registros + " " + (registros == 1 ? singular : plural);
    }
}
