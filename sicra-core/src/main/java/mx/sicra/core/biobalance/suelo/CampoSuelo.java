package mx.sicra.core.biobalance.suelo;

import java.util.ArrayList;
import java.util.List;

/**
 * Los valores numéricos de un análisis de suelo (tabla {@code bio_analisis_suelo}): columna, rótulo, unidad, bloque
 * del formulario y tope que cabe en la columna. Los {@link #derivado() derivados} (CIC, saturaciones y relaciones) no
 * se capturan: los calcula {@link CalculoSuelo} a partir de los cationes en meq/100g.
 */
public enum CampoSuelo {
    // ---- físicas / textura
    PUNTO_SATURACION("punto_saturacion", "Punto de saturación", "%", Bloque.FISICAS, 9999.99, false),
    CC("cc", "Capacidad de campo", "%", Bloque.FISICAS, 9999.99, false),
    PMP("pmp", "Punto de marchitez permanente", "%", Bloque.FISICAS, 9999.99, false),
    COND_HIDRAULICA("cond_hidraulica", "Conductividad hidráulica", "cm/h", Bloque.FISICAS, 9999.99, false),
    DENSIDAD_APARENTE("densidad_aparente", "Densidad aparente", "g/cm³", Bloque.FISICAS, 9999.99, false),
    // ---- pH y salinidad
    PH("ph", "pH (agua)", "", Bloque.PH, 14, false),
    PH_BUFFER("ph_buffer", "pH buffer", "", Bloque.PH, 14, false),
    CARBONATOS("carbonatos", "Carbonatos", "%", Bloque.PH, 9999.99, false),
    SALINIDAD("salinidad", "Salinidad", "dS/m", Bloque.PH, 9999.99, false),
    // ---- fertilidad (M.O. en %, el resto en ppm)
    MO("mo", "M.O.", "%", Bloque.FERTILIDAD, 9999.99, false),
    P_BRAY("p_bray", "P Bray", "ppm", Bloque.FERTILIDAD, 9999.99, false),
    N_NO3("n_no3_ppm", "N-NO₃", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    K_PPM("k_ppm", "K", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    CA_PPM("ca_ppm", "Ca", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    MG_PPM("mg_ppm", "Mg", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    NA_PPM("na_ppm", "Na", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    S_PPM("s_ppm", "S", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    AL_PPM("al_ppm", "Al", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    FE_PPM("fe_ppm", "Fe", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    ZN_PPM("zn_ppm", "Zn", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    MN_PPM("mn_ppm", "Mn", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    CU_PPM("cu_ppm", "Cu", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    B_PPM("b_ppm", "B", "ppm", Bloque.FERTILIDAD, 999999.99, false),
    // ---- cationes intercambiables (meq/100g capturados; % y CIC derivados)
    CA_MEQ("ca_meq", "Ca", "meq/100g", Bloque.CATIONES, 9999.99, false),
    MG_MEQ("mg_meq", "Mg", "meq/100g", Bloque.CATIONES, 9999.99, false),
    K_MEQ("k_meq", "K", "meq/100g", Bloque.CATIONES, 9999.99, false),
    NA_MEQ("na_meq", "Na", "meq/100g", Bloque.CATIONES, 9999.99, false),
    AL_MEQ("al_meq", "Al", "meq/100g", Bloque.CATIONES, 9999.99, false),
    H_MEQ("h_meq", "H", "meq/100g", Bloque.CATIONES, 9999.99, false),
    CIC_MEQ("cic_meq", "CIC", "meq/100g", Bloque.CATIONES, 9999.99, true),
    CA_PORC("ca_porc", "Ca", "%", Bloque.CATIONES, 9999.99, true),
    MG_PORC("mg_porc", "Mg", "%", Bloque.CATIONES, 9999.99, true),
    K_PORC("k_porc", "K", "%", Bloque.CATIONES, 9999.99, true),
    NA_PORC("na_porc", "Na", "%", Bloque.CATIONES, 9999.99, true),
    AL_PORC("al_porc", "Al", "%", Bloque.CATIONES, 9999.99, true),
    H_PORC("h_porc", "H", "%", Bloque.CATIONES, 9999.99, true),
    CIC_PORC("cic_porc", "CIC", "%", Bloque.CATIONES, 9999.99, true),
    // ---- relaciones catiónicas (derivadas)
    CA_K("ca_k", "Ca/K", "", Bloque.RELACIONES, 9999.99, true),
    MG_K("mg_k", "Mg/K", "", Bloque.RELACIONES, 9999.99, true),
    CAMG_K("camg_k", "(Ca+Mg)/K", "", Bloque.RELACIONES, 9999.99, true),
    CA_MG("ca_mg", "Ca/Mg", "", Bloque.RELACIONES, 9999.99, true);

    /** Bloque del formulario. */
    public enum Bloque {
        FISICAS("Propiedades físicas / textura"), PH("pH y salinidad"),
        FERTILIDAD("Fertilidad (M.O. en %, resto en ppm)"), CATIONES("Cationes intercambiables"),
        RELACIONES("Relaciones catiónicas (calculadas)");

        private final String titulo;

        Bloque(String titulo) {
            this.titulo = titulo;
        }

        public String titulo() {
            return titulo;
        }
    }

    private final String columna, etiqueta, unidad;
    private final Bloque bloque;
    private final double maximo;
    private final boolean derivado;

    CampoSuelo(String columna, String etiqueta, String unidad, Bloque bloque, double maximo, boolean derivado) {
        this.columna = columna;
        this.etiqueta = etiqueta;
        this.unidad = unidad;
        this.bloque = bloque;
        this.maximo = maximo;
        this.derivado = derivado;
    }

    public String columna() {
        return columna;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public String unidad() {
        return unidad;
    }

    /** «Etiqueta (unidad)», o solo la etiqueta si no tiene unidad. */
    public String rotulo() {
        return unidad.isEmpty() ? etiqueta : etiqueta + " (" + unidad + ")";
    }

    public Bloque bloque() {
        return bloque;
    }

    /** Lo más que cabe en la columna (o el límite agronómico, como el pH). */
    public double maximo() {
        return maximo;
    }

    /** Calculado por {@link CalculoSuelo}; no se captura. */
    public boolean derivado() {
        return derivado;
    }

    /** Los campos de un bloque, en orden. */
    public static List<CampoSuelo> de(Bloque b) {
        List<CampoSuelo> l = new ArrayList<>();
        for (CampoSuelo c : values()) {
            if (c.bloque == b) {
                l.add(c);
            }
        }
        return l;
    }
}
