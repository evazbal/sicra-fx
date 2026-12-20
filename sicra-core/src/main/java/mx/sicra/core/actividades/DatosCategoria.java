package mx.sicra.core.actividades;

/**
 * Lo que se captura de una categoría de inversión.
 *
 * @param nombre       MAYÚSCULAS, único
 * @param descripcion  opcional ('' si no hay)
 * @param distribuible sus actividades son gastos distribuibles globales (no se cargan a una melga)
 */
public record DatosCategoria(String nombre, String descripcion, boolean distribuible) {
}
