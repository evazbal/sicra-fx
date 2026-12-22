package mx.sicra.core.maquinaria;

/**
 * Actividad distribuible del catálogo con la que se registra el costo de las órdenes de la empresa.
 *
 * @param activa {@code false} si la dieron de baja en el catálogo (hay que configurar otra)
 */
public record ActividadCosto(int id, String nombre, boolean activa) {
}
