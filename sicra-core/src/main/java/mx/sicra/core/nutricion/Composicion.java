package mx.sicra.core.nutricion;

/**
 * Composición de un insumo para los cálculos del programa de nutrición, en %, tal como se guarda en la tabla
 * {@code nutrientes}: P, K, Ca y Mg en ÓXIDO (P₂O₅, K₂O, CaO, MgO); N, S y micros en elemento; {@code nNo3},
 * {@code nNh4} y {@code nUreico} en % DEL N total; Cl, Na y HCO₃ en % del producto.
 *
 * <p>En {@code float} a propósito: es la misma aritmética con la que Pineapple calcula desde siempre los totales,
 * el semáforo y la química de la mezcla, para que la pantalla nueva y los reportes den exactamente lo mismo.</p>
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

    public float pElemental() {
        return p2o5 * F_P2O5_P;
    }

    public float kElemental() {
        return k2o * F_K2O_K;
    }

    public float caElemental() {
        return cao * F_CaO_Ca;
    }

    public float mgElemental() {
        return mgo * F_MgO_Mg;
    }
}
