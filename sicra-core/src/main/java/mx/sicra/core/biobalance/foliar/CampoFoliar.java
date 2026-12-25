package mx.sicra.core.biobalance.foliar;

/** Los valores de un análisis foliar (tabla {@code bio_analisis_foliar}): macros en % y micros en ppm. */
public enum CampoFoliar {
    N("n_porc", "Nitrógeno (N)", true),
    P("p_porc", "Fósforo (P)", true),
    K("k_porc", "Potasio (K)", true),
    CA("ca_porc", "Calcio (Ca)", true),
    MG("mg_porc", "Magnesio (Mg)", true),
    S("s_porc", "Azufre (S)", true),
    CL("cl_porc", "Cloro (Cl)", true),
    FE("fe_ppm", "Hierro (Fe)", false),
    ZN("zn_ppm", "Zinc (Zn)", false),
    MN("mn_ppm", "Manganeso (Mn)", false),
    CU("cu_ppm", "Cobre (Cu)", false),
    B("b_ppm", "Boro (B)", false),
    MO("mo_ppm", "Molibdeno (Mo)", false);

    private final String columna, etiqueta;
    private final boolean macro;

    CampoFoliar(String columna, String etiqueta, boolean macro) {
        this.columna = columna;
        this.etiqueta = etiqueta;
        this.macro = macro;
    }

    public String columna() {
        return columna;
    }

    public String etiqueta() {
        return etiqueta;
    }

    /** Macronutriente (en %); si no, micronutriente (en ppm). */
    public boolean macro() {
        return macro;
    }

    public String unidad() {
        return macro ? "%" : "ppm";
    }

    /** Tope: 100 % en macros; lo que cabe en la columna (9,999.99) en micros. */
    public double maximo() {
        return macro ? 100 : 9999.99;
    }
}
