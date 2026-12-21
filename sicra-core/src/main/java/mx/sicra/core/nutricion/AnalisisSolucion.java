package mx.sicra.core.nutricion;

import java.util.ArrayList;
import java.util.List;

/**
 * Lo que muestra la calculadora de la aplicación: CE y pH estimados y las alertas, cada una con su nivel. Misma
 * regla que la calculadora de {@code ProgNutUI}: mezcla = los insumos NUTRIENTE; sin agua se calcula sobre 1000 L;
 * CE ≥ 40 dS/m es riesgo y ≥ 30 precaución; el nivel sale del contenido del texto.
 */
public record AnalisisSolucion(float ce, float ph, List<Alerta> alertas) {

    /** Gravedad de una alerta (la pantalla le pone su color de la Paleta). */
    public enum Nivel {
        /** Riesgo, precipitación, solubilidad excedida, balance descompensado, exceso de amonio. */
        RIESGO,
        /** Precaución, antagonismo, desbalance. */
        PRECAUCION,
        /** Otra alerta de compatibilidad. */
        AVISO,
        /** Relación adecuada o balance bueno. */
        ADECUADA,
        /** Informativa. */
        INFO,
        /** Sin clasificar. */
        NEUTRA
    }

    public record Alerta(Nivel nivel, String texto) {
    }

    /**
     * @param mezcla  los insumos NUTRIENTE con sus kg
     * @param volAgua litros de agua (≤ 0 → 1000)
     */
    public static AnalisisSolucion de(List<QuimicaSolucion.Componente> mezcla, int volAgua) {
        int va = volAgua > 0 ? volAgua : 1000;
        float ce = QuimicaSolucion.calcularCETotal(mezcla, va, 0.0f);
        float ph = QuimicaSolucion.estimarPH(mezcla, va, 7.0f);
        List<String> compat = new ArrayList<>(QuimicaSolucion.analizarMezclaCompleta(mezcla, va));
        String alertaCe = alertaCE(ce);
        if (alertaCe != null) {
            compat.add(alertaCe);
        }
        List<Alerta> l = new ArrayList<>();
        for (String a : compat) {
            Nivel n = a.contains("CE Alta") || a.contains("ALTA") || a.contains("precipitación")
                    || a.contains("Riesgo") ? Nivel.RIESGO : a.contains("Precaución") ? Nivel.PRECAUCION : Nivel.AVISO;
            l.add(new Alerta(n, a));
        }
        for (String s : QuimicaSolucion.verificarSolubilidad(mezcla, va)) {
            l.add(new Alerta(Nivel.RIESGO, s));
        }
        for (String r : QuimicaSolucion.analizarRelacionesIonicas(mezcla, va)) {
            Nivel n;
            if (r.contains("Descompensado") || r.contains("ADVERTENCIA")) {
                n = Nivel.RIESGO;
            } else if (r.contains("[Antagonismo]") || r.contains("ALTA ") || r.contains("BAJA ")) {
                n = Nivel.PRECAUCION;
            } else if (r.contains("ADECUADA") || r.contains("Bueno") || r.contains("Balanceado")) {
                n = Nivel.ADECUADA;
            } else if (r.contains("Info")) {
                n = Nivel.INFO;
            } else {
                n = Nivel.NEUTRA;
            }
            l.add(new Alerta(n, r));
        }
        return new AnalisisSolucion(ce, ph, List.copyOf(l));
    }

    /** Alerta por CE alta de la solución, o {@code null} si está bien. */
    public static String alertaCE(float ce) {
        if (ce >= 40.0f) {
            return "[Riesgo] CE Crítica (" + String.format("%.1f", ce) + " dS/m): riesgo alto de fitotoxicidad.";
        }
        if (ce >= 30.0f) {
            return "[Precaución] CE Elevada (" + String.format("%.1f", ce) + " dS/m): aplicar por la noche.";
        }
        return null;
    }
}
