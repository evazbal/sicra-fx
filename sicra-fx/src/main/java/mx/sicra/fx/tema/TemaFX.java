package mx.sicra.fx.tema;

import atlantafx.base.theme.PrimerDark;
import atlantafx.base.theme.PrimerLight;
import javafx.application.Application;

/**
 * Tema visual de las pantallas JavaFX de SiCRA (AtlantaFX, claro/oscuro).
 *
 * <p>Pendiente (Fase 0): generar los colores de acento desde {@code Paleta}, que se mudará a
 * {@code sicra-core}, y ligar claro/oscuro a la preferencia del usuario ({@code TemaSiCRA}).</p>
 */
public final class TemaFX {

    private static volatile boolean oscuro;

    private TemaFX() {
    }

    /** Aplica el tema a todas las ventanas JavaFX. Debe llamarse en el hilo de JavaFX. */
    public static void aplicar(boolean temaOscuro) {
        oscuro = temaOscuro;
        Application.setUserAgentStylesheet(temaOscuro
                ? new PrimerDark().getUserAgentStylesheet()
                : new PrimerLight().getUserAgentStylesheet());
    }

    public static boolean esOscuro() {
        return oscuro;
    }
}
