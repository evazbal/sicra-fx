package mx.sicra.fx.componentes;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.Normalizer;
import java.util.Locale;

/** Utilidades de texto y números de los componentes (sin JavaFX: se prueban sin pantalla). */
final class Textos {

    private Textos() {
    }

    /** Para buscar: sin acentos, en minúsculas y sin espacios al inicio o al final. */
    static String normalizar(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    /** "#,##0.00" con formato de México; {@code decimales} 0 = entero con separador de miles. */
    static DecimalFormat formatoNumero(int decimales) {
        String patron = decimales <= 0 ? "#,##0" : "#,##0." + "0".repeat(decimales);
        return new DecimalFormat(patron, DecimalFormatSymbols.getInstance(Locale.of("es", "MX")));
    }
}
