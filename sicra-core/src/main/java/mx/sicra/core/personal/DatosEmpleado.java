package mx.sicra.core.personal;

/**
 * Lo capturable de un empleado. Teléfonos solo dígitos; opcionales en {@code null}; localidad '' si no hay.
 */
public record DatosEmpleado(String nombre, int idMunicipio, String localidad, String telParticular,
        String telContacto, String rfc, String curp, int idGrupo) {
}
