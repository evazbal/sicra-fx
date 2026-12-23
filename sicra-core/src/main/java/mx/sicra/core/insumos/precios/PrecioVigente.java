package mx.sicra.core.insumos.precios;

/**
 * La regla ÚNICA del precio vigente de un insumo: el de fecha más reciente y, si hay dos el mismo día, el último
 * registrado. Precios, el catálogo de insumos, la selección de insumos y el flujo de efectivo la usan por aquí, para que
 * un mismo insumo cueste lo mismo en todas las pantallas y reportes.
 */
public final class PrecioVigente {

    private PrecioVigente() {
    }

    /** Orden que define el vigente, para consultas sobre {@code precioinsumos} con alias {@code p}. */
    public static String orden(String p) {
        return p + ".fecha DESC, " + p + ".idPrecioInsumos DESC";
    }

    /** Subconsulta escalar: id del precio vigente del insumo de la columna dada (o NULL si nunca tuvo precio). */
    public static String idDe(String columnaIdInsumo) {
        return "(SELECT pv_.idPrecioInsumos FROM precioinsumos pv_ WHERE pv_.idInsumos = " + columnaIdInsumo
                + " ORDER BY " + orden("pv_") + " LIMIT 1)";
    }

    /** Tabla derivada {@code (idInsumos, precio)} con el precio vigente de cada insumo que tiene precio. */
    public static String tabla() {
        return "SELECT pt_.idInsumos, pt_.precio FROM precioinsumos pt_ WHERE pt_.idPrecioInsumos = "
                + idDe("pt_.idInsumos");
    }
}
