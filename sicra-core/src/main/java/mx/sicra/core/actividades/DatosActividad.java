package mx.sicra.core.actividades;

/**
 * Lo que se captura de una actividad.
 *
 * @param nombre      MAYÚSCULAS, único dentro de su categoría
 * @param descripcion opcional ('' si no hay)
 * @param idCategoria categoría de inversión a la que pertenece
 */
public record DatosActividad(String nombre, String descripcion, int idCategoria) {
}
