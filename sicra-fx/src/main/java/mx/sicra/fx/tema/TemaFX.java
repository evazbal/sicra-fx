package mx.sicra.fx.tema;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javafx.application.Application;
import javafx.scene.Scene;
import mx.sicra.core.tema.PaletaSiCRA;

/**
 * Tema visual de las pantallas JavaFX de SiCRA: AtlantaFX (Primer claro/oscuro) con los colores de acento de
 * {@link PaletaSiCRA}. La hoja de estilo de SiCRA se GENERA desde la paleta (no hay colores escritos en CSS),
 * para que Swing, PDF, Jasper y JavaFX usen exactamente los mismos.
 */
public final class TemaFX {

    private static volatile boolean oscuro;

    private TemaFX() {
    }

    /** Aplica el tema base a todas las ventanas JavaFX. Debe llamarse en el hilo de JavaFX. */
    public static void aplicar(boolean temaOscuro) {
        oscuro = temaOscuro;
        Application.setUserAgentStylesheet(temaOscuro
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
    }

    public static boolean esOscuro() {
        return oscuro;
    }

    /** Agrega la hoja de estilo de SiCRA (acentos de la Paleta) a la escena, sin duplicarla. */
    public static void estilizar(Scene escena) {
        String hoja = hojaSiCRA();
        escena.getStylesheets().removeIf(h -> h.startsWith("data:text/css"));
        escena.getStylesheets().add(hoja);
    }

    /**
     * Escala de 10 tonos del acento (0 = más claro … 9 = más oscuro), como la que define AtlantaFX para su
     * azul; el 5 es el verde de marca.
     */
    static String[] escalaAcento() {
        String base = PaletaSiCRA.VERDE;
        float[] aclarar = {0.92f, 0.80f, 0.62f, 0.42f, 0.20f};
        float[] oscurecer = {0.15f, 0.30f, 0.45f, 0.60f};
        String[] e = new String[10];
        for (int i = 0; i < 5; i++) {
            e[i] = PaletaSiCRA.mezclarBlanco(base, aclarar[i]);
        }
        e[5] = base;
        for (int i = 0; i < 4; i++) {
            e[6 + i] = PaletaSiCRA.mezclarNegro(base, oscurecer[i]);
        }
        return e;
    }

    /** Hoja de estilo generada desde la Paleta, como URL {@code data:} (claro u oscuro según el tema). */
    public static String hojaSiCRA() {
        String[] e = escalaAcento();
        StringBuilder css = new StringBuilder(".root {\n");
        for (int i = 0; i < e.length; i++) {
            css.append("  -color-accent-").append(i).append(": ").append(e[i]).append(";\n");
        }
        // Claro: texto de acento oscuro sobre fondo claro. Oscuro: texto de acento claro sobre fondo oscuro.
        css.append("  -color-accent-fg: ").append(oscuro ? e[3] : e[6]).append(";\n")
           .append("  -color-accent-emphasis: ").append(e[5]).append(";\n")
           .append("  -color-accent-muted: ").append(oscuro ? e[7] : e[2]).append(";\n")
           .append("  -color-accent-subtle: ").append(oscuro ? e[9] : e[0]).append(";\n")
           .append("  -color-success-fg: ").append(PaletaSiCRA.OK).append(";\n")
           .append("  -color-warning-fg: ").append(PaletaSiCRA.ALERTA).append(";\n")
           .append("  -color-danger-fg: ").append(PaletaSiCRA.RIESGO).append(";\n")
           .append("}\n");
        return "data:text/css;base64,"
                + Base64.getEncoder().encodeToString(css.toString().getBytes(StandardCharsets.UTF_8));
    }
}
