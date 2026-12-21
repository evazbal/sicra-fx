package mx.sicra.core.nutricion;

/**
 * Los 16 nutrientes y ácidos de una aplicación (N, P, K, Ca, Mg, S; Zn, B, Fe, Cu, Mn, Mo; Co, Si, húmicos,
 * fúlvicos). Según el uso son fracciones de un insumo (÷100, P/K/Ca/Mg en elemento) o cantidades aplicadas
 * (macros en kg, micros y otros en g).
 */
public record Elementos(float n, float p, float k, float ca, float mg, float s, float zn, float b, float fe, float cu,
        float mn, float mo, float co, float si, float hum, float ful) {

    public static final Elementos CERO = new Elementos(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    /**
     * Fracción de cada nutriente en un insumo (÷100; P, K, Ca y Mg pasados a elemento). Solo aportan los de
     * categoría NUTRIENTE con composición; a todos se les suman los húmicos, fúlvicos y silicio declarados como
     * ingrediente activo (ya en fracción).
     */
    public static Elementos fracciones(Composicion c, boolean esNutriente, float humIngAct, float fulIngAct,
            float siIngAct) {
        float n, p, k, ca, mg, s, zn, b, fe, cu, mn, mo, co, si, hum, ful;
        if (esNutriente && c != null) {
            n = c.n() / 100;
            p = c.pElemental() / 100;
            k = c.kElemental() / 100;
            ca = c.caElemental() / 100;
            mg = c.mgElemental() / 100;
            s = c.s() / 100;
            zn = c.zn() / 100;
            b = c.b() / 100;
            fe = c.fe() / 100;
            cu = c.cu() / 100;
            mn = c.mn() / 100;
            mo = c.mo() / 100;
            co = c.co() / 100;
            si = c.si() / 100;
            hum = c.humicos() / 100;
            ful = c.fulvicos() / 100;
        } else {
            n = p = k = ca = mg = s = zn = b = fe = cu = mn = mo = co = si = hum = ful = 0.0f;
        }
        return new Elementos(n, p, k, ca, mg, s, zn, b, fe, cu, mn, mo, co, si + siIngAct, hum + humIngAct,
                ful + fulIngAct);
    }
}
