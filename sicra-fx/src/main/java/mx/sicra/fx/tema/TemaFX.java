package mx.sicra.fx.tema;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Window;
import mx.sicra.core.tema.PaletaSiCRA;

/**
 * Tema visual de las pantallas JavaFX de SiCRA: AtlantaFX (Primer claro/oscuro) recoloreado con el
 * {@link TemaVisual} del usuario, el mismo que usa Swing. Los tonos intermedios se derivan con las MISMAS
 * fórmulas que {@code pineapple.TemaSiCRA.aplicarPaleta}, así una pantalla JavaFX y una Swing con el mismo
 * tema se ven iguales. La hoja se GENERA (no hay colores escritos en CSS); el semáforo sale de
 * {@link PaletaSiCRA}.
 */
public final class TemaFX {

    private static volatile TemaVisual tema = TemaVisual.POR_DEFECTO;

    private TemaFX() {
    }

    /**
     * Aplica el tema del usuario a todas las ventanas JavaFX (también a las ya abiertas). Debe llamarse en
     * el hilo de JavaFX.
     */
    public static void aplicar(TemaVisual nuevo) {
        tema = nuevo == null ? TemaVisual.POR_DEFECTO : nuevo;
        Application.setUserAgentStylesheet(tema.oscuro()
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
        for (Window w : List.copyOf(Window.getWindows())) {
            if (w.getScene() != null) {
                estilizar(w.getScene());
            }
        }
    }

    /** Compatibilidad: tema por defecto claro u oscuro, sin el tema del usuario. */
    public static void aplicar(boolean temaOscuro) {
        aplicar(temaOscuro ? TemaVisual.OSCURO : TemaVisual.POR_DEFECTO);
    }

    public static TemaVisual tema() {
        return tema;
    }

    public static boolean esOscuro() {
        return tema.oscuro();
    }

    /** Agrega a la escena la hoja del tema y la de los componentes, sin duplicarlas. */
    public static void estilizar(Scene escena) {
        escena.getStylesheets().removeIf(h -> h.startsWith("data:text/css") || h.equals(HOJA_COMPONENTES));
        escena.getStylesheets().addAll(hojaSiCRA(), HOJA_COMPONENTES);
    }

    /** Estilos de los componentes (diálogos, avisos, tablas, barra de acciones); solo variables del tema. */
    static final String HOJA_COMPONENTES = TemaFX.class.getResource("componentes.css").toExternalForm();

    // ------------------------------------------------------------------ derivación (igual que TemaSiCRA)

    /** Tonos derivados del tema; nombres y fórmulas de {@code TemaSiCRA.aplicarPaleta}. */
    record Tonos(String texto, String textoTenue, String fondoTabla, String campoFondo, String cabeceraBg,
            String cabeceraFg, String lineaTabla, String borde, String botonBg, String hoverBtn, String filaAlterna,
            String selInactiva) {
    }

    static Tonos tonos(TemaVisual t) {
        String acento = t.acento();
        String sel = t.seleccion();
        String panel = t.fondoPanel();
        if (!t.oscuro()) {
            return new Tonos("#212121", "#46504B", "#FFFFFF", "#FFFFFF",
                    mezclar(panel, "#000000", 0.05), "#46504B", "#E0E4E2", mezclar(panel, "#000000", 0.18),
                    "#F5F6F5", mezclar(acento, "#FFFFFF", 0.82), mezclar(sel, "#FFFFFF", 0.80),
                    mezclar(sel, "#FFFFFF", 0.45));
        }
        String fondoTabla = mezclar(panel, "#000000", 0.06);
        return new Tonos("#DCDFE3", "#A9AFB5", fondoTabla, mezclar(panel, "#000000", 0.04),
                mezclar(panel, "#FFFFFF", 0.07), "#C8CCD0", mezclar(panel, "#FFFFFF", 0.14),
                mezclar(panel, "#FFFFFF", 0.22), mezclar(panel, "#FFFFFF", 0.09), mezclar(acento, "#000000", 0.30),
                mezclar(fondoTabla, "#FFFFFF", 0.05), mezclar(sel, "#000000", 0.20));
    }

    /**
     * Escala de 10 tonos del acento (0 = más claro … 9 = más oscuro), como la que define AtlantaFX para su
     * azul; el 5 es el acento del tema.
     */
    static String[] escalaAcento(String base) {
        double[] aclarar = {0.92, 0.80, 0.62, 0.42, 0.20};
        double[] oscurecer = {0.15, 0.30, 0.45, 0.60};
        String[] e = new String[10];
        for (int i = 0; i < 5; i++) {
            e[i] = mezclar(base, "#FFFFFF", aclarar[i]);
        }
        e[5] = base.toUpperCase();
        for (int i = 0; i < 4; i++) {
            e[6 + i] = mezclar(base, "#000000", oscurecer[i]);
        }
        return e;
    }

    /** Mezcla {@code base} hacia {@code hacia} en la fracción {@code f} (0..1), como TemaSiCRA.mezclar. */
    static String mezclar(String base, String hacia, double f) {
        f = Math.max(0, Math.min(1, f));
        int a = Integer.parseInt(base.substring(1), 16);
        int b = Integer.parseInt(hacia.substring(1), 16);
        int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - f) + ((b >> 16) & 0xFF) * f);
        int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - f) + ((b >> 8) & 0xFF) * f);
        int bl = (int) Math.round((a & 0xFF) * (1 - f) + (b & 0xFF) * f);
        return String.format("#%02X%02X%02X", r, g, bl);
    }

    /** Hoja de estilo del tema actual, como URL {@code data:}. */
    public static String hojaSiCRA() {
        return "data:text/css;base64,"
                + Base64.getEncoder().encodeToString(css(tema).getBytes(StandardCharsets.UTF_8));
    }

    /** El CSS del tema (visible para pruebas). */
    static String css(TemaVisual t) {
        String[] e = escalaAcento(t.acento());
        Tonos n = tonos(t);
        boolean o = t.oscuro();
        StringBuilder css = new StringBuilder(".root {\n");
        // Misma letra que Swing (TemaSiCRA: Segoe UI 13); si no está instalada, JavaFX usa la del sistema.
        var(css, "-fx-font-family", "\"Segoe UI\"");
        var(css, "-fx-font-size", "13px");
        for (int i = 0; i < e.length; i++) {
            var(css, "-color-accent-" + i, e[i]);
        }
        // Claro: texto de acento oscuro sobre fondo claro. Oscuro: texto de acento claro sobre fondo oscuro.
        var(css, "-color-accent-fg", o ? e[3] : e[6]);
        var(css, "-color-accent-emphasis", e[5]);
        var(css, "-color-accent-muted", o ? e[7] : e[2]);
        var(css, "-color-accent-subtle", o ? e[8] : e[0]);
        // Neutros, como Swing.
        var(css, "-color-fg-default", n.texto());
        var(css, "-color-fg-muted", n.textoTenue());
        var(css, "-color-bg-default", n.fondoTabla());
        var(css, "-color-bg-overlay", n.campoFondo());
        var(css, "-color-bg-subtle", n.botonBg());
        var(css, "-color-border-default", n.borde());
        var(css, "-color-border-muted", n.lineaTabla());
        var(css, "-color-border-subtle", n.lineaTabla());
        // Propias de SiCRA (las usa componentes.css).
        var(css, "-sicra-panel", t.fondoPanel());
        var(css, "-sicra-seleccion", t.seleccion());
        var(css, "-sicra-seleccion-inactiva", n.selInactiva());
        var(css, "-sicra-fila-alterna", n.filaAlterna());
        var(css, "-sicra-cabecera-bg", n.cabeceraBg());
        var(css, "-sicra-cabecera-fg", n.cabeceraFg());
        var(css, "-sicra-linea", n.lineaTabla());
        var(css, "-sicra-hover-boton", n.hoverBtn());
        // Fondo del área de documento (visor PDF): un tono más profundo que el panel, para que la página blanca
        // resalte sin salirse del tema; con su texto (número de página) legible encima.
        var(css, "-sicra-fondo-documento", o ? mezclar(t.fondoPanel(), "#000000", 0.35)
                : mezclar(t.fondoPanel(), "#000000", 0.22));
        var(css, "-sicra-texto-documento", o ? "#C8CCD0" : "#2F3532");
        // Semáforo de la Paleta; en oscuro, aclarado para que el texto se lea sobre fondo oscuro.
        var(css, "-color-success-fg", o ? mezclar(PaletaSiCRA.OK, "#FFFFFF", 0.35) : PaletaSiCRA.OK);
        var(css, "-color-warning-fg", PaletaSiCRA.ALERTA);
        var(css, "-color-danger-fg", o ? mezclar(PaletaSiCRA.RIESGO, "#FFFFFF", 0.40) : PaletaSiCRA.RIESGO);
        // Semáforo de balance como RELLENO (celdas): los tonos exactos de la Paleta, iguales en claro y oscuro,
        // con su texto fijo para que contraste en ambos.
        var(css, "-sicra-ok", PaletaSiCRA.OK);
        var(css, "-sicra-alerta", PaletaSiCRA.ALERTA);
        var(css, "-sicra-riesgo", PaletaSiCRA.RIESGO);
        var(css, "-sicra-texto-sobre-claro", PaletaSiCRA.TEXTO);
        var(css, "-sicra-texto-sobre-oscuro", PaletaSiCRA.BLANCO);
        var(css, "-sicra-cafe", o ? mezclar(PaletaSiCRA.CAFE, "#FFFFFF", 0.45) : PaletaSiCRA.CAFE);
        var(css, "-sicra-teal", PaletaSiCRA.TEAL);
        var(css, "-sicra-azul", o ? mezclar(PaletaSiCRA.AZUL, "#FFFFFF", 0.35) : PaletaSiCRA.AZUL);
        var(css, "-sicra-gris", PaletaSiCRA.GRIS);
        return css.append("}\n").toString();
    }

    private static void var(StringBuilder css, String nombre, String valor) {
        css.append("  ").append(nombre).append(": ").append(valor).append(";\n");
    }
}
