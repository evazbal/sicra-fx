package mx.sicra.core.cultivos;

/** Cuántos registros de una tabla usan el cultivo (para explicar por qué no se puede eliminar). */
public record UsoCultivo(String tabla, String descripcion, int registros) {

    /** «3 lotes», «1 variedad»… (la descripción ya viene en plural: «lotes», «variedades»). */
    public String texto() {
        return registros + " " + descripcion;
    }
}
