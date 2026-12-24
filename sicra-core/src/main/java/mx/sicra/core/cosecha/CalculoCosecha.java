package mx.sicra.core.cosecha;

/**
 * FUENTE ÚNICA de los cálculos de cosecha: piezas por bloque, importe, peso promedio y reparto del peso (e importe) de
 * un embarque entre sus bloques. La pantalla de Cosecha, los reportes y la IA deben usar estos métodos (o los
 * fragmentos SQL de aquí) para que todos den el mismo número.
 *
 * <p>Modelo de estibas: piezas = estibas × tendidos de alto × piezas por tendido (así se apila la fruta de piña al
 * cosecharla). Reparto: los kg del embarque se reparten entre bloques en proporción a sus piezas; un embarque sin piezas
 * no reparte (null en SQL, 0 aquí) — un bloque con 0 piezas es un error de captura que las reglas no dejan guardar.</p>
 */
public final class CalculoCosecha {

    private CalculoCosecha() {
    }

    /** Piezas (frutas) de un bloque. */
    public static double piezas(double estibas, double altoEstiba, int piezasPorTendido) {
        return estibas * altoEstiba * piezasPorTendido;
    }

    /** Importe del embarque: peso neto × precio por kg. */
    public static double importe(double pesoNeto, double precio) {
        return pesoNeto * precio;
    }

    /** Peso promedio por pieza; 0 sin piezas. */
    public static double pesoPromedio(double pesoNeto, double piezas) {
        return piezas > 0 ? pesoNeto / piezas : 0;
    }

    /** Kg del embarque que corresponden a un bloque, en proporción a sus piezas; 0 si el embarque no tiene piezas. */
    public static double kgDeBloque(double pesoNetoEmbarque, double piezasBloque, double piezasEmbarque) {
        return piezasEmbarque > 0 ? pesoNetoEmbarque * piezasBloque / piezasEmbarque : 0;
    }

    /** Importe que corresponde a un bloque: sus kg repartidos × el precio del embarque. */
    public static double importeDeBloque(double pesoNetoEmbarque, double precio, double piezasBloque,
            double piezasEmbarque) {
        return kgDeBloque(pesoNetoEmbarque, piezasBloque, piezasEmbarque) * precio;
    }

    /** Piezas de un renglón de {@code cosechadetalle} en SQL, p. ej. {@code piezasSql("cd")}. */
    public static String piezasSql(String aliasDetalle) {
        String a = aliasDetalle == null || aliasDetalle.isBlank() ? "" : aliasDetalle + ".";
        return "(" + a + "NoEstibas * " + a + "AltoEstiba * " + a + "FrutaXTendido)";
    }

    /** Piezas totales de un embarque en SQL (subconsulta sobre {@code cosechadetalle}). */
    public static String piezasEmbarqueSql(String aliasEmbarque) {
        return "(SELECT SUM(" + piezasSql("cdx") + ") FROM cosechadetalle cdx WHERE cdx.idEmbarques = "
                + aliasEmbarque + ".idEmbarques)";
    }

    /**
     * Kg del embarque que corresponden al renglón de detalle, en SQL (null si el embarque no tiene piezas), p. ej.
     * {@code kgDeBloqueSql("e", "cd")}.
     */
    public static String kgDeBloqueSql(String aliasEmbarque, String aliasDetalle) {
        return "(" + aliasEmbarque + ".PesoNeto * " + piezasSql(aliasDetalle) + " / NULLIF("
                + piezasEmbarqueSql(aliasEmbarque) + ", 0))";
    }
}
