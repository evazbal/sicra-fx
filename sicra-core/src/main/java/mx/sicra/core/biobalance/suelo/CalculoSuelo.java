package mx.sicra.core.biobalance.suelo;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Cálculos derivados del análisis de suelo (fuente única; la Swing {@code Procesos.BioBalance.CalculadoraSuelo}
 * delega aquí). A partir de los cationes intercambiables en meq/100g: CIC efectiva (suma de bases), saturación de cada
 * catión y relaciones catiónicas. Además, la congruencia entre las bases leídas en ppm y en meq.
 */
public final class CalculoSuelo {

    /** Pesos equivalentes (mg por meq/100g) para convertir bases de ppm a meq/100g. */
    public static final double EQW_CA = 200.4, EQW_MG = 121.5, EQW_K = 391.0;

    /** Tolerancia relativa (25 %) para considerar congruentes las lecturas en ppm y en meq. */
    public static final double TOL_PPM_MEQ = 0.25;

    private CalculoSuelo() {
    }

    /** CIC, saturaciones (% sobre la CIC) y relaciones. Todo en 0 si la CIC no es positiva. */
    public record Cationes(double cic, double caPorc, double mgPorc, double kPorc, double naPorc, double alPorc,
            double hPorc, double cicPorc, double caK, double mgK, double caMgK, double caMg) {
    }

    /**
     * @param ca,mg,k,na,al,h cationes intercambiables en meq/100g
     * @return CIC = Ca+Mg+K+Na+Al+H; saturaciones (cicPorc = 100 si CIC &gt; 0); Ca/K, Mg/K y (Ca+Mg)/K solo con
     *         K &gt; 0; Ca/Mg solo con Mg &gt; 0
     */
    public static Cationes cationes(double ca, double mg, double k, double na, double al, double h) {
        double cic = ca + mg + k + na + al + h;
        if (cic <= 0) {
            return new Cationes(cic, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
        double caK = 0, mgK = 0, caMgK = 0, caMg = 0;
        if (k > 0) {
            caK = ca / k;
            mgK = mg / k;
            caMgK = (ca + mg) / k;
        }
        if (mg > 0) {
            caMg = ca / mg;
        }
        return new Cationes(cic, ca / cic * 100, mg / cic * 100, k / cic * 100, na / cic * 100, al / cic * 100,
                h / cic * 100, 100, caK, mgK, caMgK, caMg);
    }

    /** Los derivados de un juego de valores capturados (CIC, % y relaciones), listos para guardar o mostrar. */
    public static Map<CampoSuelo, Double> derivados(Map<CampoSuelo, Double> v) {
        Cationes c = cationes(val(v, CampoSuelo.CA_MEQ), val(v, CampoSuelo.MG_MEQ), val(v, CampoSuelo.K_MEQ),
                val(v, CampoSuelo.NA_MEQ), val(v, CampoSuelo.AL_MEQ), val(v, CampoSuelo.H_MEQ));
        Map<CampoSuelo, Double> d = new EnumMap<>(CampoSuelo.class);
        d.put(CampoSuelo.CIC_MEQ, c.cic());
        d.put(CampoSuelo.CA_PORC, c.caPorc());
        d.put(CampoSuelo.MG_PORC, c.mgPorc());
        d.put(CampoSuelo.K_PORC, c.kPorc());
        d.put(CampoSuelo.NA_PORC, c.naPorc());
        d.put(CampoSuelo.AL_PORC, c.alPorc());
        d.put(CampoSuelo.H_PORC, c.hPorc());
        d.put(CampoSuelo.CIC_PORC, c.cicPorc());
        d.put(CampoSuelo.CA_K, c.caK());
        d.put(CampoSuelo.MG_K, c.mgK());
        d.put(CampoSuelo.CAMG_K, c.caMgK());
        d.put(CampoSuelo.CA_MG, c.caMg());
        return d;
    }

    /**
     * Congruencia entre las bases capturadas en ppm y en meq/100g (dos lecturas independientes del laboratorio). Para
     * cada catión con AMBOS valores &gt; 0 compara el meq esperado (ppm / peso equivalente) con el capturado; si
     * difieren más de {@link #TOL_PPM_MEQ}, lo reporta. Vacía si todo concuerda o falta un dato para comparar.
     */
    public static List<String> congruenciaBases(double caPpm, double caMeq, double mgPpm, double mgMeq, double kPpm,
            double kMeq) {
        List<String> out = new ArrayList<>();
        revisar(out, "Ca", caPpm, caMeq, EQW_CA);
        revisar(out, "Mg", mgPpm, mgMeq, EQW_MG);
        revisar(out, "K", kPpm, kMeq, EQW_K);
        return out;
    }

    /** {@link #congruenciaBases} sobre un juego de valores. */
    public static List<String> congruenciaBases(Map<CampoSuelo, Double> v) {
        return congruenciaBases(val(v, CampoSuelo.CA_PPM), val(v, CampoSuelo.CA_MEQ), val(v, CampoSuelo.MG_PPM),
                val(v, CampoSuelo.MG_MEQ), val(v, CampoSuelo.K_PPM), val(v, CampoSuelo.K_MEQ));
    }

    private static void revisar(List<String> out, String cat, double ppm, double meqCap, double eqw) {
        if (ppm <= 0 || meqCap <= 0) {
            return;
        }
        double meqEsp = ppm / eqw;
        double difRel = Math.abs(meqCap - meqEsp) / meqEsp;
        if (difRel > TOL_PPM_MEQ) {
            out.add(String.format(Locale.US,
                    "%s: %.0f ppm equivalen a %.2f meq/100g, pero se capturó %.2f meq (%.0f%% de diferencia).",
                    cat, ppm, meqEsp, meqCap, difRel * 100));
        }
    }

    static double val(Map<CampoSuelo, Double> v, CampoSuelo c) {
        Double d = v.get(c);
        return d == null ? 0 : d;
    }
}
