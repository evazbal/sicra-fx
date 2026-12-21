package mx.sicra.core.programas;

/** Un programa de nutrición en la lista (tabla {@code prognut}), con su cultivo y su zona de producción. */
public record ProgramaListado(int id, String nombre, int idCultivo, String cultivo, String ciclo, int idZona,
        String zona, String variedad, String destino, int densidad) {

    /** «Nombre (Ciclo)», como se muestra en la barra de la pestaña de aplicaciones. */
    public String titulo() {
        return nombre + (ciclo == null || ciclo.isBlank() ? "" : " (" + ciclo + ")");
    }
}
