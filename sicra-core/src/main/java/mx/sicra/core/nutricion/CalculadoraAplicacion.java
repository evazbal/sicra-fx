package mx.sicra.core.nutricion;

import java.text.DecimalFormat;
import java.util.List;

/**
 * Totales y semáforo de una aplicación y de un programa de nutrición. Fuente única: Pineapple
 * ({@code Procesos.Nutricion.CalculadoraPrograma}) delega aquí, así que la pantalla, los reportes, la IA y los
 * protocolos calculan con la misma regla. Aritmética en {@code float}, en el mismo orden de siempre, para no mover
 * ningún número.
 */
public final class CalculadoraAplicacion {

    private CalculadoraAplicacion() {
    }

    /**
     * Totales de una aplicación: macros = Σ fracción × dosis; micros y otros = Σ fracción × dosis × 1000 (g);
     * costo = Σ costo × dosis; SAT = Σ dosis de nutrientes ÷ agua × 100; ppm = macro × 10⁶ ÷ agua.
     *
     * @param volAgua litros de agua (si es ≤ 0, SAT y ppm quedan en 0)
     */
    public static TotalesAplicacion totales(List<InsumoAplicado> insumos, int volAgua) {
        float nt = 0, pt = 0, kt = 0, cat = 0, mgt = 0, st = 0;
        float znt = 0, bt = 0, fet = 0, cut = 0, mnt = 0, mot = 0;
        float cot = 0, sit = 0, humt = 0, fult = 0;
        float costo = 0, unidades = 0, nutriente = 0;
        if (insumos != null) {
            for (InsumoAplicado d : insumos) {
                Elementos e = d.contenido();
                float dosis = d.dosis();
                nt += e.n() * dosis;
                pt += e.p() * dosis;
                kt += e.k() * dosis;
                cat += e.ca() * dosis;
                mgt += e.mg() * dosis;
                st += e.s() * dosis;
                znt += e.zn() * dosis * 1000;
                bt += e.b() * dosis * 1000;
                fet += e.fe() * dosis * 1000;
                cut += e.cu() * dosis * 1000;
                mnt += e.mn() * dosis * 1000;
                mot += e.mo() * dosis * 1000;
                cot += e.co() * dosis * 1000;
                sit += e.si() * dosis * 1000;
                humt += e.hum() * dosis * 1000;
                fult += e.ful() * dosis * 1000;
                costo += d.costo() * dosis;
                unidades += dosis;
                if (d.esNutriente()) {
                    nutriente += dosis;
                }
            }
        }
        float sat = 0, ppmN = 0, ppmP = 0, ppmK = 0, ppmCa = 0, ppmMg = 0, ppmS = 0;
        if (volAgua > 0) {
            sat = nutriente / volAgua * 100;
            ppmN = (nt * 1000000.0f) / volAgua;
            ppmP = (pt * 1000000.0f) / volAgua;
            ppmK = (kt * 1000000.0f) / volAgua;
            ppmCa = (cat * 1000000.0f) / volAgua;
            ppmMg = (mgt * 1000000.0f) / volAgua;
            ppmS = (st * 1000000.0f) / volAgua;
        }
        return new TotalesAplicacion(new Elementos(nt, pt, kt, cat, mgt, st, znt, bt, fet, cut, mnt, mot, cot, sit,
                humt, fult), costo, unidades, nutriente, sat, ppmN, ppmP, ppmK, ppmCa, ppmMg, ppmS);
    }

    /** Lo que aporta un insumo de una aplicación del programa: cantidades crudas (micros aún en kg) y su costo. */
    public record AporteRenglon(Elementos crudo, float costo) {
    }

    /** Suma de los aportes de todas las aplicaciones de un programa: macros = Σ; micros y otros = Σ × 1000 (g). */
    public static TotalesPrograma totalesPrograma(List<AporteRenglon> aportes) {
        float nt = 0, pt = 0, kt = 0, cat = 0, mgt = 0, st = 0;
        float znt = 0, bt = 0, fet = 0, cut = 0, mnt = 0, mot = 0;
        float cot = 0, sit = 0, humt = 0, fult = 0;
        float costo = 0;
        if (aportes != null) {
            for (AporteRenglon a : aportes) {
                Elementos r = a.crudo();
                nt += r.n();
                pt += r.p();
                kt += r.k();
                cat += r.ca();
                mgt += r.mg();
                st += r.s();
                znt += r.zn() * 1000;
                bt += r.b() * 1000;
                fet += r.fe() * 1000;
                cut += r.cu() * 1000;
                mnt += r.mn() * 1000;
                mot += r.mo() * 1000;
                cot += r.co() * 1000;
                sit += r.si() * 1000;
                humt += r.hum() * 1000;
                fult += r.ful() * 1000;
                costo += a.costo();
            }
        }
        return new TotalesPrograma(new Elementos(nt, pt, kt, cat, mgt, st, znt, bt, fet, cut, mnt, mot, cot, sit, humt,
                fult), costo);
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
    public static Semaforo semaforo(float nt, float pt, float kt, float cat, float mgt, float st, RangosBalance zona,
            boolean redondear) {
        Semaforo.Celda k = kt > 0.0f ? new Semaforo.Celda(Semaforo.Color.VERDE, "1.00")
                : new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.00");
        DecimalFormat f = new DecimalFormat("#,##0.00");
        return new Semaforo(k,
                celda(nt, kt, zona.nMin(), zona.nMax(), redondear, f),
                celda(pt, kt, zona.pMin(), zona.pMax(), redondear, f),
                celda(cat, kt, zona.caMin(), zona.caMax(), redondear, f),
                celda(mgt, kt, zona.mgMin(), zona.mgMax(), redondear, f),
                celda(st, kt, zona.sMin(), zona.sMax(), redondear, f));
    }

    private static Semaforo.Celda celda(float xt, float kt, float min, float max, boolean redondear,
            DecimalFormat f) {
        if (kt > 0.0f) {
            if (xt > 0.0f) {
                float ratio = xt / kt;
                float bal = redondear ? redondear2(ratio) : ratio;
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
        return xt > 0.0f ? new Semaforo.Celda(Semaforo.Color.ROJO, ">>K")
                : new Semaforo.Celda(Semaforo.Color.AMARILLO, "0.00");
    }

    private static float redondear2(float valor) {
        return (float) (Math.round((double) valor * 100.0) / 100.0);
    }
}
