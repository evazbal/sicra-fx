package mx.sicra.core.personal;

/** Un empleado activo, para elegirlo (tabla {@code personal}). {@code grupo} vacío si su grupo no existe. */
public record Empleado(int id, String nombre, int idGrupo, String grupo) {

    @Override
    public String toString() {
        return nombre;
    }
}
