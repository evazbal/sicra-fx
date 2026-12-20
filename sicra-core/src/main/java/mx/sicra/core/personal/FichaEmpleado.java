package mx.sicra.core.personal;

import java.time.LocalDate;

/**
 * Un empleado en el catálogo (activo o de baja), con dónde ha participado.
 *
 * @param municipio            nombre con la abreviatura del estado («SOTEAPAN, Ver.»), o '' si no existe
 * @param participaciones      renglones de mano de obra (actividades de campo, distribuibles y reportes
 *                             del móvil): si es 0 se puede eliminar
 * @param ultimaParticipacion  fecha de su última actividad de campo o distribuible ({@code null} = nunca)
 */
public record FichaEmpleado(int id, String nombre, int idMunicipio, String municipio, String localidad,
        String telParticular, String telContacto, String rfc, String curp, int idGrupo, String grupo,
        boolean activo, int participaciones, LocalDate ultimaParticipacion) {

    /** Lo capturable, para editarlo. */
    public DatosEmpleado datos() {
        return new DatosEmpleado(nombre, idMunicipio, localidad, telParticular, telContacto, rfc, curp, idGrupo);
    }

    @Override
    public String toString() {
        return nombre + " (ID " + id + ")";
    }
}
