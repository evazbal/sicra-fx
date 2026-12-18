package mx.sicra.core.tema;

import java.util.List;

/**
 * Paleta visual ÚNICA de SiCRA en formato {@code #RRGGBB}: fuente de verdad de los colores de la
 * interfaz (Swing y JavaFX), los reportes PDF y JasperReports. Sin morados ni tonos eléctricos.
 *
 * <p>Aquí solo hay códigos de color, sin AWT, Swing ni JavaFX. Cada interfaz los convierte:
 * {@code utilidades.Paleta} (Swing/PDF, {@code java.awt.Color}) y el tema de JavaFX (CSS).</p>
 */
public final class PaletaSiCRA {

    private PaletaSiCRA() {
    }

    // --- Marca ---
    /** Verde primario de marca (encabezados, barras, botón primario). */
    public static final String VERDE = "#1E7A46";
    /** Verde oscuro (títulos fuertes, totales). */
    public static final String VERDE_OSCURO = "#135E34";
    /** Azul de acento (secundario, subtítulos, enlaces, botón secundario). */
    public static final String AZUL = "#1E5FA8";
    /** Teal de apoyo (acento terciario, series de gráficos). */
    public static final String TEAL = "#2F8F84";
    /** Café suave (dato semántico: suelo / materia orgánica). */
    public static final String CAFE = "#8A5A2B";

    // --- Neutros ---
    /** Texto principal (negro cálido, no #000). */
    public static final String TEXTO = "#1F2A28";
    /** Gris medio (texto secundario, notas, ejes). */
    public static final String GRIS = "#6B7573";
    /** Gris claro (bordes, líneas, separadores). */
    public static final String GRIS_CLARO = "#E0E4E2";
    /** Rejilla de gráficos: gris medio, visible sobre fondos claros o verde suave. */
    public static final String GRILLA = "#8A928F";
    /** Fondo suave de paneles y filas. */
    public static final String FONDO = "#F4F6F5";
    /** Zebra de tablas (fila alterna). */
    public static final String ZEBRA = "#F4F7F5";
    /** Tinte verde claro para fondos de cabecera y totales de tabla. */
    public static final String FONDO_CAB = "#EAF2EC";
    /** Fondo del área de trazo de los gráficos (verde suave histórico de SiCRA). */
    public static final String FONDO_GRAFICO = "#E4F0EE";
    public static final String BLANCO = "#FFFFFF";

    // --- Semáforo ---
    /** Estado correcto / balanceado. */
    public static final String OK = "#2E7D32";
    /** Alerta (ámbar sobrio). */
    public static final String ALERTA = "#E8A100";
    /** Riesgo (rojo sobrio). */
    public static final String RIESGO = "#C62828";
    /** Guinda: estados cerrados o no accionables. */
    public static final String GUINDA = "#8C3A46";

    /** Serie categórica para gráficos (sin morado). */
    public static final List<String> SERIE = List.of(
            "#1E7A46", // verde
            "#1E5FA8", // azul
            "#2F8F84", // teal
            "#E8A100", // ámbar
            "#6B7573", // gris
            "#135E34", // verde oscuro
            "#8A5A2B", // café suave
            "#4E8580"  // teal grisáceo
    );

    /** Fracción de mezcla hacia blanco de la serie pastel (0 = igual, 1 = blanco). */
    public static final float FRACCION_PASTEL = 0.58f;

    // --- Macronutrientes: color semántico por nutriente ---
    public static final String N = "#C44E3D";  // terracota
    public static final String P = CAFE;       // café
    public static final String K = AZUL;       // azul
    public static final String CA = TEAL;      // teal
    public static final String MG = VERDE;     // verde
    public static final String S = "#D4941E";  // ámbar dorado
    /** Macronutrientes en orden N, P, K, Ca, Mg, S. */
    public static final List<String> NUTRIENTE = List.of(N, P, K, CA, MG, S);

    /** Color de la serie por índice (cicla si hay más series que colores). */
    public static String serie(int i) {
        int n = SERIE.size();
        return SERIE.get(((i % n) + n) % n);
    }

    /** Componentes {@code {r, g, b}} (0–255) de un {@code #RRGGBB}. */
    public static int[] rgb(String hex) {
        int v = Integer.parseInt(hex.startsWith("#") ? hex.substring(1) : hex, 16);
        return new int[] {(v >> 16) & 0xFF, (v >> 8) & 0xFF, v & 0xFF};
    }

    /** {@code #RRGGBB} mezclado hacia blanco en la fracción {@code f} (0 = igual, 1 = blanco). */
    public static String mezclarBlanco(String hex, float f) {
        int[] c = rgb(hex);
        StringBuilder sb = new StringBuilder("#");
        for (int x : c) {
            sb.append(String.format("%02X", Math.min(255, Math.round(x + (255 - x) * f))));
        }
        return sb.toString();
    }

    /** {@code #RRGGBB} oscurecido hacia negro en la fracción {@code f} (0 = igual, 1 = negro). */
    public static String mezclarNegro(String hex, float f) {
        int[] c = rgb(hex);
        StringBuilder sb = new StringBuilder("#");
        for (int x : c) {
            sb.append(String.format("%02X", Math.max(0, Math.round(x * (1 - f)))));
        }
        return sb.toString();
    }
}
