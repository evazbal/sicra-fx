package mx.sicra.core.cobranza;

import mx.sicra.core.cosecha.CalculoCosecha;

/**
 * FUENTE ÚNICA de los cálculos de cobranza en Java: facturado, saldo y estado de un embarque. En SQL la misma regla
 * vive en la vista {@code v_embarque_cobranza} (migración V249), que leen los reportes RP-130..141 y el núcleo; la
 * prueba {@code VistasCosechaCobranzaTest} comprueba que ambas den lo mismo con los datos reales.
 *
 * <ul>
 * <li>Facturado = importe del embarque (peso neto × precio, {@link CalculoCosecha#importe}) redondeado a centavos.</li>
 * <li>Saldo = facturado − cobrado, en centavos.</li>
 * <li>Estado: PENDIENTE sin cobro; PAGADO si lo cobrado cubre lo facturado; si no, PARCIAL.</li>
 * </ul>
 */
public final class CalculoCobranza {

    private CalculoCobranza() {
    }

    /**
     * Redondeo a centavos igual al de MySQL para números DOUBLE ({@code ROUND(x, 2)}: escala y redondea al par más
     * cercano en empates exactos), para que pantalla y reportes coincidan al centavo.
     */
    public static double centavos(double v) {
        return Math.rint(v * 100) / 100;
    }

    /** Facturado del embarque: peso neto × precio, en centavos. */
    public static double facturado(double pesoNeto, double precio) {
        return centavos(CalculoCosecha.importe(pesoNeto, precio));
    }

    /** Saldo por cobrar (negativo si se cobró de más, lo que es un error de captura). */
    public static double saldo(double facturado, double cobrado) {
        return centavos(facturado - cobrado);
    }

    /** Estado de cobro según lo facturado y lo cobrado. */
    public static EstadoCobro estado(double facturado, double cobrado) {
        if (cobrado <= 0) {
            return EstadoCobro.PENDIENTE;
        }
        return cobrado >= facturado ? EstadoCobro.PAGADO : EstadoCobro.PARCIAL;
    }
}
