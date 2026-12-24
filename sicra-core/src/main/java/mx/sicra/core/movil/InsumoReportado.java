package mx.sicra.core.movil;

/**
 * Un insumo usado a mano en la labor, con su cantidad TOTAL (se reparte entre melgas por plantas al validar).
 *
 * @param id       idReporteInsumo (0 = nuevo)
 * @param idPrecio precio fijado al elegirlo (el último registrado); 0 = sin precio
 */
public record InsumoReportado(int id, int idInsumo, String nombre, String unidad, int idPrecio, double precio,
        double cantidad, String fabricante, String ingrediente, String categoria, String observacion) {

    public InsumoReportado {
        nombre = nombre == null ? "" : nombre;
        unidad = unidad == null ? "" : unidad;
        fabricante = fabricante == null ? "" : fabricante;
        ingrediente = ingrediente == null ? "" : ingrediente;
        categoria = categoria == null ? "" : categoria;
        observacion = observacion == null ? "" : observacion;
    }

    public InsumoReportado conCantidad(double c) {
        return new InsumoReportado(id, idInsumo, nombre, unidad, idPrecio, precio, c, fabricante, ingrediente,
                categoria, observacion);
    }

    boolean mismoContenido(InsumoReportado o) {
        return id == o.id && idInsumo == o.idInsumo && idPrecio == o.idPrecio
                && Math.abs(cantidad - o.cantidad) < 5e-7;
    }
}
