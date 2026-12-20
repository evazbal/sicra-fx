package mx.sicra.core.aplicaciones;

/**
 * Un insumo de la aplicación con su dosis y su último precio.
 *
 * @param precio último precio (fecha más reciente; empate → registro más reciente), o {@code null} si no tiene
 */
public record InsumoDeAplicacion(int idInsumo, String nombre, double dosis, String unidad, Double precio) {

    /** dosis × precio (0 sin precio). */
    public double importe() {
        return precio == null ? 0 : dosis * precio;
    }
}
