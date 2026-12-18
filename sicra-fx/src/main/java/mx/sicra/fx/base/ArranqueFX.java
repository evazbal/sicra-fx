package mx.sicra.fx.base;

import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;

/**
 * Arranque único del motor de JavaFX dentro de una aplicación que puede ser Swing (Pineapple) o JavaFX.
 *
 * <p>Reglas:</p>
 * <ul>
 *   <li>Se llama a {@link #asegurar()} antes de crear cualquier nodo JavaFX desde Swing.</li>
 *   <li>{@code implicitExit=false}: cerrar la última ventana JavaFX NO apaga el motor, porque la aplicación
 *       Swing sigue viva y puede abrir otra ventana FX después.</li>
 * </ul>
 */
public final class ArranqueFX {

    private static final AtomicBoolean INICIADO = new AtomicBoolean();

    private ArranqueFX() {
    }

    /** Inicia el motor de JavaFX si aún no está corriendo. Se puede llamar desde cualquier hilo. */
    public static void asegurar() {
        if (INICIADO.compareAndSet(false, true)) {
            try {
                Platform.startup(() -> { });
            } catch (IllegalStateException yaIniciado) {
                // Ya lo inició un JFXPanel o Application.launch: no hay nada que hacer.
            }
            Platform.setImplicitExit(false);
        }
    }

    /** Ejecuta la tarea en el hilo de JavaFX (directo si ya se está en él). */
    public static void enFX(Runnable tarea) {
        if (Platform.isFxApplicationThread()) {
            tarea.run();
        } else {
            Platform.runLater(tarea);
        }
    }
}
