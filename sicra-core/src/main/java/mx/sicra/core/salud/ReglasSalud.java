package mx.sicra.core.salud;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import mx.sicra.core.salud.Hallazgo.Severidad;

/**
 * Umbrales y criterios de Salud de datos, sin base de datos. Acordados con el usuario (15-dic-2026): estación–lote
 * 50 km; superficie del lote vs suma de melgas 2 %; densidad contra la mediana del cultivo (±35 % informa, el doble o
 * la mitad es crítico).
 */
public final class ReglasSalud {

    public static final double UMBRAL_KM = 50.0;
    public static final double TOLERANCIA_SUPERFICIE = 0.02;
    public static final double TOLERANCIA_DENSIDAD = 0.35;
    public static final int DIAS_PRONOSTICO_VIEJO = 2;
    /** Melgas mínimas del mismo cultivo para usar su mediana como referencia de densidad. */
    public static final int MIN_MELGAS_MEDIANA = 4;

    private ReglasSalud() {
    }

    /**
     * L3: densidad contra su referencia. {@code null} = dentro de la tolerancia. El doble o la mitad (o más) es casi
     * seguro un error de captura (crítico); entre ±35 % y eso puede ser real (alta densidad, semillero, replante).
     */
    public static Severidad densidad(double densidad, double referencia) {
        if (referencia <= 0 || Math.abs(densidad - referencia) / referencia <= TOLERANCIA_DENSIDAD) {
            return null;
        }
        double razon = densidad / referencia;
        return (razon >= 2.0 || razon <= 0.5) ? Severidad.CRITICO : Severidad.INFO;
    }

    /**
     * L1: suma de las melgas contra la superficie del lote. Más que el lote es imposible (crítico); menos es lo normal
     * en superficie bruta o si falta plantar (informativo). {@code null} = dentro de la tolerancia.
     */
    public static Severidad superficie(double sumaMelgas, double superficieLote) {
        if (superficieLote <= 0) {
            return null;
        }
        double dif = (sumaMelgas - superficieLote) / superficieLote;
        if (dif > TOLERANCIA_SUPERFICIE) {
            return Severidad.CRITICO;
        }
        return -dif > TOLERANCIA_SUPERFICIE ? Severidad.INFO : null;
    }

    /** G5: el pronóstico guardado es viejo (o no hay) a la fecha {@code hoy}. */
    public static boolean pronosticoViejo(LocalDate ultima, LocalDate hoy) {
        return ultima == null || ultima.isBefore(hoy.minusDays(DIAS_PRONOSTICO_VIEJO));
    }

    /** I5: precios repetidos en una fecha. Distintos en la fecha más reciente = el costo de hoy puede estar mal. */
    public static Severidad preciosRepetidos(boolean iguales, boolean fechaMasReciente) {
        return !iguales && fechaMasReciente ? Severidad.CRITICO : Severidad.AVISO;
    }

    public static double mediana(double[] v) {
        double[] c = v.clone();
        Arrays.sort(c);
        int n = c.length;
        return n % 2 == 1 ? c[n / 2] : (c[n / 2 - 1] + c[n / 2]) / 2.0;
    }

    /** «a, b y c»; uno solo tal cual. */
    public static String listaY(List<String> v) {
        if (v.size() <= 1) {
            return String.join("", v);
        }
        return String.join(", ", v.subList(0, v.size() - 1)) + " y " + v.get(v.size() - 1);
    }

    /** Hasta tres nombres y «y N más». */
    public static String primeros(List<String> nombres) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nombres.size() && i < 3; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(nombres.get(i));
        }
        if (nombres.size() > 3) {
            sb.append(" y ").append(nombres.size() - 3).append(" más");
        }
        return sb.toString();
    }
}
