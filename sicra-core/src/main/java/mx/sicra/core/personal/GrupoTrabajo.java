package mx.sicra.core.personal;

/** Grupo de trabajo (cuadrilla), para filtrar el personal. */
public record GrupoTrabajo(int id, String nombre) {

    @Override
    public String toString() {
        return nombre;
    }
}
