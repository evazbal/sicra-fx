package mx.sicra.core.nutricion;

/**
 * Composición de un insumo para los cálculos del programa de nutrición, en %, tal como se guarda en la tabla
 * {@code nutrientes}: P, K, Ca y Mg en ÓXIDO (P₂O₅, K₂O, CaO, MgO); N, S y micros en elemento; {@code nNo3},
 * {@code nNh4} y {@code nUreico} en % DEL N total; Cl, Na y HCO₃ en % del producto.
 *
 * <p>En {@code float} porque así son las columnas de la tabla {@code nutrientes}: se leen sin pérdida.</p>
 */
public record Composicion(float n, float p2o5, float k2o, float cao, float mgo, float s, float zn, float b, float fe,
        float cu, float mn, float mo, float co, float si, float humicos, float fulvicos, float nNo3, float nNh4,
        float nUreico, float cl, float na, float hco3) {

    /** P₂O₅ → P. */
    public static final float F_P2O5_P = 0.4364f;
    /** K₂O → K. */
    public static final float F_K2O_K = 0.8302f;
    /** CaO → Ca. */
    public static final float F_CaO_Ca = 0.7147f;
    /** MgO → Mg. */
    public static final float F_MgO_Mg = 0.6030f;
    /** SO₄ → S. */
    public static final float F_SO4_S = 0.3338f;

    /*
     * P, K, Ca y Mg en elemento exactamente como las columnas virtuales P_elem… de la tabla nutrientes (V182):
     * MySQL multiplica en double por el factor decimal y guarda FLOAT. Así el núcleo y el SQL de los reportes parten
     * del mismo valor.
     */

    public float pElemental() {
        return (float) (p2o5 * 0.4364);
    }

    public float kElemental() {
        return (float) (k2o * 0.8302);
    }

    public float caElemental() {
        return (float) (cao * 0.7147);
    }

    public float mgElemental() {
        return (float) (mgo * 0.6030);
    }
}
