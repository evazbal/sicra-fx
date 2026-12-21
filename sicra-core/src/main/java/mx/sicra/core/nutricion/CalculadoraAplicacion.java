package mx.sicra.core.nutricion;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.List;

/**
 * Totales y semáforo de una aplicación y de un programa de nutrición. Fuente única: Pineapple
 * ({@code Procesos.Nutricion.CalculadoraPrograma}) delega aquí, así que la pantalla, los reportes, la IA y los
 * protocolos calculan con la misma regla. Aritmética en {@code double} con cada aporte y total redondeado a 6
 * decimales, igual que la vista {@code v_aporte_insumo_aplicado} y el SQL de los reportes: pantalla y reporte
 * muestran el mismo número.
 */
public final class CalculadoraAplicacion {

    private CalculadoraAplicacion() {
    }

    /**
     * Redondeo a 6 decimales (mitad hacia arriba) de cada aporte y cada total, en el núcleo y en el SQL de los
     * reportes ({@code ROUND(…, 6)}): así la pantalla y el reporte muestran el mismo número aunque sumen en distinto
     * orden.
     */
    public static double redondear6(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v)) {
            return v;
        }
        return BigDecimal.valueOf(v).setScale(6, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * Totales de una aplicación: aporte de cada insumo = fracción × dosis (kg, a 6 decimales, como la vista
     * {@code v_aporte_insumo_aplicado}); macros = Σ kg; micros y otros = Σ kg × 1000 (g); costo = Σ costo × dosis;
     * SAT = Σ dosis de nutrientes ÷ agua × 100; ppm = macro × 10⁶ ÷ agua. Cada total a 6 decimales.
     *
     * @param volAgua litros de agua (si es ≤ 0, SAT y ppm quedan en 0)
     */
    public static TotalesAplicacion totales(List<InsumoAplicado> insumos, int volAgua) {
        double[] t = new double[16];
        double costo = 0, unidades = 0, nutriente = 0;
        if (insumos != null) {
            for (InsumoAplicado d : insumos) {
                sumar(t, d.contenido().por(d.dosis()));
                costo += redondear6(d.costo() * d.dosis());
                unidades += d.dosis();
                if (d.esNutriente()) {
                    nutriente += d.dosis();
                }
            }
        }
        Elementos a = total(t);
        double sat = 0, ppmN = 0, ppmP = 0, ppmK = 0, ppmCa = 0, ppmMg = 0, ppmS = 0;
        if (volAgua > 0) {
            sat = redondear6(nutriente / volAgua * 100);
            ppmN = redondear6(a.n() * 1000000.0 / volAgua);
            ppmP = redondear6(a.p() * 1000000.0 / volAgua);
            ppmK = redondear6(a.k() * 1000000.0 / volAgua);
            ppmCa = redondear6(a.ca() * 1000000.0 / volAgua);
            ppmMg = redondear6(a.mg() * 1000000.0 / volAgua);
            ppmS = redondear6(a.s() * 1000000.0 / volAgua);
        }
        return new TotalesAplicacion(a, redondear6(costo), redondear6(unidades), redondear6(nutriente), sat, ppmN,
                ppmP, ppmK, ppmCa, ppmMg, ppmS);
    }

    /** Lo que aporta un insumo de una aplicación del programa: cantidades en kg (6 decimales) y su costo. */
    public record AporteRenglon(Elementos kg, double costo) {
    }

    /** Suma de los aportes de todas las aplicaciones de un programa: macros = Σ kg; micros y otros = Σ kg × 1000 (g). */
    public static TotalesPrograma totalesPrograma(List<AporteRenglon> aportes) {
        double[] t = new double[16];
        double costo = 0;
        if (aportes != null) {
            for (AporteRenglon a : aportes) {
                sumar(t, a.kg());
                costo += a.costo();
            }
        }
        return new TotalesPrograma(total(t), redondear6(costo));
    }

    /** Lo que aporta un insumo de una aplicación del programa, con la fecha de la aplicación. */
    public record AporteFechado(java.time.LocalDate fecha, AporteRenglon aporte) {
    }

    /** Acumulado del programa hasta una fecha (incluye todas las aplicaciones de ese día). */
    public record PuntoAcumulado(java.time.LocalDate fecha, TotalesPrograma acumulado) {
    }

    /**
     * Acumulado del programa fecha por fecha (para las gráficas de acumulados): en cada fecha, los totales de todas
     * las aplicaciones hasta ese día, con la misma regla que {@link #totalesPrograma} — el último punto ES el total
     * del programa. Los aportes deben venir ordenados por fecha.
     */
    public static List<PuntoAcumulado> acumuladoPorFecha(List<AporteFechado> aportes) {
        List<PuntoAcumulado> l = new java.util.ArrayList<>();
        double[] t = new double[16];
        double costo = 0;
        java.time.LocalDate actual = null;
        if (aportes != null) {
            for (AporteFechado a : aportes) {
                if (actual != null && !actual.equals(a.fecha())) {
                    l.add(new PuntoAcumulado(actual, new TotalesPrograma(total(t), redondear6(costo))));
                }
                actual = a.fecha();
                sumar(t, a.aporte().kg());
                costo += a.aporte().costo();
            }
        }
        if (actual != null) {
            l.add(new PuntoAcumulado(actual, new TotalesPrograma(total(t), redondear6(costo))));
        }
        return l;
    }

    private static void sumar(double[] t, Elementos e) {
        double[] v = {e.n(), e.p(), e.k(), e.ca(), e.mg(), e.s(), e.zn(), e.b(), e.fe(), e.cu(), e.mn(), e.mo(), e.co(),
            e.si(), e.hum(), e.ful()};
        for (int i = 0; i < 16; i++) {
            t[i] += v[i];
        }
    }

    /** Totales a 6 decimales; micros y otros (desde Zn) pasados a gramos. */
    private static Elementos total(double[] t) {
        double[] r = new double[16];
        for (int i = 0; i < 16; i++) {
            double kg = redondear6(t[i]);
            r[i] = i < 6 ? kg : redondear6(kg * 1000);
        }
        return new Elementos(r[0], r[1], r[2], r[3], r[4], r[5], r[6], r[7], r[8], r[9], r[10], r[11], r[12], r[13],
                r[14], r[15]);
    }

    /** Semáforo de una aplicación: la relación se redondea a 2 decimales antes de compararla con la banda. */
    public static Semaforo semaforoAplicacion(TotalesAplicacion t, RangosBalance zona) {
        Elementos a = t.aporte();
        return semaforo(a.n(), a.p(), a.k(), a.ca(), a.mg(), a.s(), zona, true);
    }

    /** Semáforo de un programa: compara la relación cruda, sin redondear. */
    public static Semaforo semaforoPrograma(TotalesPrograma t, RangosBalance zona) {
        Elementos a = t.aporte();
        return semaforo(a.n(), a.p(), a.k(), a.ca(), a.mg(), a.s(), zona, false);
    }

    /**
     * Semáforo de balance. K: verde «1.00» si hay K, amarillo «0.00» si no. Cada relación X/K: sin K y con X →
     * rojo «>>K»; sin X → amarillo «0.00»; debajo del mínimo → amarillo; en el máximo o arriba → rojo; dentro →
     * verde. El texto es la relación cruda con 2 decimales.
     *
     * @param redondear si se redondea la relación a 2 decimales antes de comparar (aplicación) o no (programa)
     */
    public static Semaforo semaforo(double nt, double pt, double kt, double cat, double mgt, double st,
            RangosBalance zona, boolean redondear) {
        Semaforo.Celda k = kt > 0.0 ? new Semaforo.Celda(Semaforo.Color.VERDE, "1.00")
                : new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.00");
        DecimalFormat f = new DecimalFormat("#,##0.00");
        return new Semaforo(k,
                celda(nt, kt, zona.nMin(), zona.nMax(), redondear, f),
                celda(pt, kt, zona.pMin(), zona.pMax(), redondear, f),
                celda(cat, kt, zona.caMin(), zona.caMax(), redondear, f),
                celda(mgt, kt, zona.mgMin(), zona.mgMax(), redondear, f),
                celda(st, kt, zona.sMin(), zona.sMax(), redondear, f));
    }

    private static Semaforo.Celda celda(double xt, double kt, float min, float max, boolean redondear,
            DecimalFormat f) {
        if (kt > 0.0) {
            if (xt > 0.0) {
                double ratio = xt / kt;
                // La banda es FLOAT en la BD: se compara en float, como siempre (0.87 de la banda = 0.87 calculado).
                float bal = redondear ? redondear2(ratio) : (float) ratio;
                String texto = f.format(ratio);
                if (bal < min) {
                    return new Semaforo.Celda(Semaforo.Color.AMARILLO, texto);
                } else if (bal >= max) {
                    return new Semaforo.Celda(Semaforo.Color.ROJO, texto);
                } else if (bal >= min && bal <= max) {
                    return new Semaforo.Celda(Semaforo.Color.VERDE, texto);
                } else {
                    return new Semaforo.Celda(Semaforo.Color.BLANCO, "");
                }
            }
            return new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.00");
        }
        return xt > 0.0 ? new Semaforo.Celda(Semaforo.Color.ROJO, ">>K")
                : new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.00");
    }

    private static float redondear2(double valor) {
        return (float) (Math.round(valor * 100.0) / 100.0);
    }
}
