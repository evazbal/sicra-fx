package mx.sicra.core.nutricion;

/**
 * Los 16 nutrientes y ácidos de una aplicación (N, P, K, Ca, Mg, S; Zn, B, Fe, Cu, Mn, Mo; Co, Si, húmicos,
 * fúlvicos). Según el uso son fracciones de un insumo (÷100, P/K/Ca/Mg en elemento) o cantidades aplicadas.
 * En {@code double}, como calcula MySQL la vista {@code v_aporte_insumo_aplicado}.
 */
public record Elementos(double n, double p, double k, double ca, double mg, double s, double zn, double b, double fe,
        double cu, double mn, double mo, double co, double si, double hum, double ful) {

    public static final Elementos CERO = new Elementos(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    /**
     * Fracción de cada nutriente en un insumo (÷100; P, K, Ca y Mg pasados a elemento). Regla única (igual que la
     * vista {@code v_aporte_insumo_aplicado}): aporta TODO lo declarado — la composición de cualquier categoría (el
     * Cu de un fungicida cúprico, el Ca de una enmienda) más los húmicos, fúlvicos y silicio declarados como
     * ingrediente activo (ya en fracción).
     *
     * @param c composición del insumo, o {@code null} si no tiene
     */
    public static Elementos fracciones(Composicion c, double humIngAct, double fulIngAct, double siIngAct) {
        if (c == null) {
            return new Elementos(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, siIngAct, humIngAct, fulIngAct);
        }
        return new Elementos(c.n() / 100.0, c.pElemental() / 100.0, c.kElemental() / 100.0, c.caElemental() / 100.0,
                c.mgElemental() / 100.0, c.s() / 100.0, c.zn() / 100.0, c.b() / 100.0, c.fe() / 100.0, c.cu() / 100.0,
                c.mn() / 100.0, c.mo() / 100.0, c.co() / 100.0, c.si() / 100.0 + siIngAct,
                c.humicos() / 100.0 + humIngAct, c.fulvicos() / 100.0 + fulIngAct);
    }

    /** Cada valor por {@code f}, redondeado a 6 decimales (el aporte de un renglón, como la vista). */
    public Elementos por(double f) {
        return new Elementos(r(n * f), r(p * f), r(k * f), r(ca * f), r(mg * f), r(s * f), r(zn * f), r(b * f),
                r(fe * f), r(cu * f), r(mn * f), r(mo * f), r(co * f), r(si * f), r(hum * f), r(ful * f));
    }

    private static double r(double v) {
        return CalculadoraAplicacion.redondear6(v);
    }
}
