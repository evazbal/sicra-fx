package mx.sicra.fx.componentes;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.util.Locale;

/** Utilidades de texto y números de los componentes (sin JavaFX: se prueban sin pantalla). */
public final class Textos {

    private Textos() {
    }

    /** Para buscar: sin acentos, en minúsculas y sin espacios al inicio o al final. */
    public static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    /**
     * ¿{@code texto} contiene TODAS las palabras de {@code buscado}, en cualquier orden? Sin acentos ni
     * mayúsculas: «jornada 5 hue» encuentra «JORNADA 5 HORAS (HUEYAPAN)». Búsqueda vacía = sí.
     */
    public static boolean coincide(String texto, String buscado) {
        String b = normalizar(buscado);
        if (b.isEmpty()) {
            return true;
        }
        String t = normalizar(texto);
        for (String palabra : b.split("\\s+")) {
            if (!t.contains(palabra)) {
                return false;
            }
        }
        return true;
    }

    /** "#,##0.00" con formato de México; {@code decimales} 0 = entero con separador de miles. */
    static DecimalFormat formatoNumero(int decimales) {
        String patron = decimales <= 0 ? "#,##0" : "#,##0." + "0".repeat(decimales);
        return new DecimalFormat(patron, DecimalFormatSymbols.getInstance(Locale.of("es", "MX")));
    }
}
