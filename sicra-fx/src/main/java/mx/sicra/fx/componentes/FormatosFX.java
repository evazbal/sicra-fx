package mx.sicra.fx.componentes;

import java.math.BigDecimal;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;

/**
 * Formatos de captura (equivalente JavaFX de FiltroNumerico/DocumentFilter): el campo NO acepta lo que no
 * cumple el formato, ni tecleado ni pegado. Se aplican con {@code campo.setTextFormatter(...)} o con
 * {@link #aplicar(TextField, TextFormatter)}.
 */
public final class FormatosFX {

    private FormatosFX() {
    }

    /**
     * Máscara: {@code #} = dígito, {@code A} = letra, cualquier otro carácter es fijo y se inserta solo
     * (en "####-####" el guion aparece al teclear el 5.º dígito). Acepta pegar "2025-2027" o "20252027".
     */
    public static TextFormatter<String> mascara(String patron) {
        UnaryOperator<TextFormatter.Change> filtro = cambio -> {
            if (!cambio.isContentChange()) {
                return cambio;
            }
            String nuevo = cambio.getControlNewText();
            String formateado = aplicarMascara(patron, nuevo);
            if (formateado == null) {
                return null;   // rechazado: el campo queda como estaba
            }
            int significativosAntes = significativos(patron, nuevo.substring(0, Math.min(cambio.getCaretPosition(), nuevo.length())));
            int caret = posicionTras(patron, formateado, significativosAntes);
            cambio.setRange(0, cambio.getControlText().length());
            cambio.setText(formateado);
            cambio.setCaretPosition(caret);
            cambio.setAnchor(caret);
            return cambio;
        };
        return new TextFormatter<>(filtro);
    }

    /**
     * Aplica la máscara al texto: devuelve el texto formateado (literales insertados), o {@code null} si
     * algún carácter no corresponde o sobra. Visible para las pruebas.
     */
    static String aplicarMascara(String patron, String entrada) {
        StringBuilder chars = new StringBuilder();
        for (char c : entrada.toCharArray()) {
            if (!esLiteralDe(patron, c)) {   // los fijos tecleados o pegados se ignoran: se insertan solos
                chars.append(c);
            }
        }
        StringBuilder salida = new StringBuilder();
        int i = 0;
        int p = 0;
        for (; p < patron.length() && i < chars.length(); p++) {
            char slot = patron.charAt(p);
            if (slot == '#' || slot == 'A') {
                char c = chars.charAt(i++);
                if (slot == '#' ? !Character.isDigit(c) : !Character.isLetter(c)) {
                    return null;
                }
                salida.append(c);
            } else {
                salida.append(slot);
            }
        }
        if (i < chars.length()) {
            return null;   // sobran caracteres
        }
        // Si se tecleó el fijo que sigue ("2025-"), se muestra ya, sin esperar al siguiente dígito.
        if (p < patron.length() && !entrada.isEmpty() && patron.charAt(p) != '#' && patron.charAt(p) != 'A'
                && entrada.charAt(entrada.length() - 1) == patron.charAt(p)) {
            salida.append(patron.charAt(p));
        }
        return salida.toString();
    }

    /** {@code true} si la máscara está completa (todas las posiciones llenas). */
    public static boolean completa(String patron, String texto) {
        return texto != null && texto.length() == patron.length() && aplicarMascara(patron, texto) != null;
    }

    private static boolean esLiteralDe(String patron, char c) {
        for (char s : patron.toCharArray()) {
            if (s != '#' && s != 'A' && s == c) {
                return true;
            }
        }
        return false;
    }

    private static int significativos(String patron, String texto) {
        int n = 0;
        for (char c : texto.toCharArray()) {
            if (!esLiteralDe(patron, c)) {
                n++;
            }
        }
        return n;
    }

    private static int posicionTras(String patron, String formateado, int significativos) {
        int n = 0;
        for (int i = 0; i < formateado.length(); i++) {
            if (n == significativos) {
                return i;
            }
            if (!esLiteralDe(patron, formateado.charAt(i))) {
                n++;
            }
        }
        return formateado.length();
    }

    /**
     * Texto libre de hasta {@code maximo} caracteres; con {@code mayusculas} lo tecleado o pegado se convierte
     * a MAYÚSCULAS al momento (convención de SiCRA en nombres de catálogo).
     */
    public static TextFormatter<String> texto(int maximo, boolean mayusculas) {
        return new TextFormatter<>(c -> {
            if (c.isContentChange() && mayusculas) {
                c.setText(c.getText().toUpperCase(java.util.Locale.ROOT));
            }
            return c.getControlNewText().length() <= maximo ? c : null;
        });
    }

    /** Solo dígitos, hasta {@code maxDigitos}. */
    public static TextFormatter<String> entero(int maxDigitos) {
        Pattern p = Pattern.compile("\\d{0," + maxDigitos + "}");
        return new TextFormatter<>(c -> p.matcher(c.getControlNewText()).matches() ? c : null);
    }

    private static final Pattern ENTERO = Pattern.compile("\\d*");

    /** Solo dígitos (cantidades enteras, p. ej. número de plantas). */
    public static TextFormatter<String> entero() {
        return new TextFormatter<>(c -> ENTERO.matcher(c.getControlNewText()).matches() ? c : null);
    }

    /**
     * Número con hasta {@code decimales} decimales; acepta punto o coma (la coma se guarda como punto) y,
     * si {@code negativos}, el signo menos.
     */
    public static TextFormatter<String> decimal(int decimales, boolean negativos) {
        Pattern p = Pattern.compile((negativos ? "-?" : "") + "\\d*([.]\\d{0," + decimales + "})?");
        return new TextFormatter<>(c -> {
            if (c.isContentChange() && c.getText().contains(",")) {
                c.setText(c.getText().replace(',', '.'));
            }
            return p.matcher(c.getControlNewText()).matches() ? c : null;
        });
    }

    /** Valor de un campo con {@link #decimal}; {@code null} si está vacío o incompleto ("-", "."). */
    public static BigDecimal leerDecimal(String texto) {
        if (texto == null || texto.isBlank() || texto.equals("-") || texto.equals(".") || texto.equals("-.")) {
            return null;
        }
        return new BigDecimal(texto);
    }

    public static void aplicar(TextField campo, TextFormatter<?> formato) {
        campo.setTextFormatter(formato);
    }

    /** En el calendario de {@code dp} no se pueden elegir días futuros (lecturas, precios, capturas de campo). */
    public static void hastaHoy(javafx.scene.control.DatePicker dp) {
        dp.setDayCellFactory(x -> new javafx.scene.control.DateCell() {
            @Override
            public void updateItem(java.time.LocalDate d, boolean vacio) {
                super.updateItem(d, vacio);
                setDisable(vacio || d == null || d.isAfter(java.time.LocalDate.now()));
            }
        });
    }
}
