package mx.sicra.core.insumos.catalogo;

/**
 * Composición de un insumo (tabla {@code nutrientes}), tal como se guarda: P, K, Ca y Mg en ÓXIDO (P₂O₅, K₂O,
 * CaO, MgO); N, S y micros en elemento; todo en %. {@code nNo3}, {@code nNh4} y {@code nUreico} son % DEL
 * NITRÓGENO total (suman ~100 o los tres en 0); Cl, Na y HCO3 en % del producto.
 */
public record Nutrientes(double n, double p, double k, double ca, double mg, double s, double zn, double b,
        double fe, double cu, double mn, double mo, double co, double si, double humicos, double fulvicos,
        double nNo3, double nNh4, double nUreico, double cl, double na, double hco3) {

    public static final Nutrientes VACIOS = new Nutrientes(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0,
            0, 0, 0);

    /** Los 22 valores en el orden del registro (y de las columnas de la tabla). */
    public double[] valores() {
        return new double[]{n, p, k, ca, mg, s, zn, b, fe, cu, mn, mo, co, si, humicos, fulvicos, nNo3, nNh4,
            nUreico, cl, na, hco3};
    }

    public static Nutrientes de(double[] v) {
        if (v.length != 22) {
            throw new IllegalArgumentException("Se esperaban 22 valores");
        }
        return new Nutrientes(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], v[13],
                v[14], v[15], v[16], v[17], v[18], v[19], v[20], v[21]);
    }

    /** Algún valor de composición (los 16 nutrientes y ácidos; no cuentan formas de N, Cl, Na ni HCO3). */
    public boolean tieneComposicion() {
        double[] v = valores();
        for (int i = 0; i < 16; i++) {
            if (v[i] != 0) {
                return true;
            }
        }
        return false;
    }

    public double sumaFormasN() {
        return nNo3 + nNh4 + nUreico;
    }
}
