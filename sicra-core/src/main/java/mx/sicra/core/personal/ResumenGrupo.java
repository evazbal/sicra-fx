package mx.sicra.core.personal;

/** Grupo de trabajo con cuántos empleados activos y de baja tiene. */
public record ResumenGrupo(int id, String nombre, int activos, int bajas) {

    public int total() {
        return activos + bajas;
    }

    public GrupoTrabajo grupo() {
        return new GrupoTrabajo(id, nombre);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
