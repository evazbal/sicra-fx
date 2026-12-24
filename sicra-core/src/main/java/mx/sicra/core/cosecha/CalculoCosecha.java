package mx.sicra.core.cosecha;

/**
 * FUENTE ÚNICA de los cálculos de cosecha: piezas por bloque, importe, peso promedio y reparto del peso (e importe) de
 * un embarque entre sus bloques. En Java, para lo que la pantalla calcula antes de guardar; en SQL la misma regla vive
 * en las vistas {@code v_embarque_piezas} y {@code v_cosecha_bloque} (migración V249), que leen los reportes y el
 * núcleo. La prueba {@code VistasCosechaCobranzaTest} comprueba que ambas den lo mismo con los datos reales.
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
}
