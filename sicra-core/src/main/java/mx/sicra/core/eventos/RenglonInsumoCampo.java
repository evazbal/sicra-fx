package mx.sicra.core.eventos;

/**
 * Un insumo de la actividad: capturado a mano ({@code idAplicacion = 0}) o arrastrado por una aplicación.
 *
 * @param id        idInsumosActividad (0 = nuevo)
 * @param idPrecio  precio con que se costea (precioinsumos)
 * @param cantidad  cantidad (a mano) o dosis (de aplicación)
 * @param fraccion  UnidadesAplicadas: 1 a mano; unidades de la aplicación; fracción de la melga si lo repartió
 *                  Aplicación Múltiple (por plantas; antes de dic-2026, por superficie)
 */
public record RenglonInsumoCampo(int id, int idInsumo, String nombre, String unidad, int idPrecio, double precio,
        double cantidad, double fraccion, int idAplicacion) {

    public RenglonInsumoCampo {
        nombre = nombre == null ? "" : nombre;
        unidad = unidad == null ? "" : unidad;
    }

    /** Cantidad consumida por la melga: cantidad × fracción (igual que los reportes). */
    public double consumo() {
        return cantidad * fraccion;
    }

    public double importe() {
        return precio * consumo();
    }

    public boolean deAplicacion() {
        return idAplicacion != 0;
    }

    /** Lo repartió Aplicación Múltiple entre varias melgas: su cantidad no se cambia aquí. */
    public boolean deAplicacionMultiple() {
        return idAplicacion == 0 && fraccion != 1.0;
    }

    public RenglonInsumoCampo conCantidad(double c) {
        return new RenglonInsumoCampo(id, idInsumo, nombre, unidad, idPrecio, precio, c, fraccion, idAplicacion);
    }

    public RenglonInsumoCampo conFraccion(double f) {
        return new RenglonInsumoCampo(id, idInsumo, nombre, unidad, idPrecio, precio, cantidad, f, idAplicacion);
    }
}
