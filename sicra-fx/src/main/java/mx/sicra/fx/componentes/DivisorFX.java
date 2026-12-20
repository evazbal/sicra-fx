package mx.sicra.fx.componentes;

import java.util.List;
import java.util.prefs.Preferences;
import javafx.scene.control.SplitPane;

/**
 * Recuerda dónde dejó el usuario los divisores de un {@link SplitPane} (preferencias locales, por pantalla).
 * Uso: {@code DivisorFX.recordar(split, "categorias", 0.45);} en el {@code initialize()} del controlador.
 */
public final class DivisorFX {

    private static final Preferences NODO = Preferences.userRoot().node("mx/sicra/fx/divisores");

    private DivisorFX() {
    }

    /**
     * Aplica las posiciones guardadas (o las iniciales si no hay) y guarda cada cambio que haga el usuario.
     *
     * @param clave     nombre único de la pantalla/split
     * @param iniciales una posición (0..1) por divisor, para la primera vez
     */
    public static void recordar(SplitPane split, String clave, double... iniciales) {
        double[] pos = iniciales.clone();
        for (int i = 0; i < pos.length; i++) {
            double guardada = NODO.getDouble(clave + "." + i, pos[i]);
            if (guardada > 0.05 && guardada < 0.95) {
                pos[i] = guardada;
            }
        }
        split.setDividerPositions(pos);
        List<SplitPane.Divider> divisores = split.getDividers();
        for (int i = 0; i < divisores.size(); i++) {
            String k = clave + "." + i;
            divisores.get(i).positionProperty().addListener((o, a, b) -> {
                // Solo cuando la ventana ya está a la vista: el primer acomodo no cuenta como elección del usuario.
                if (split.getScene() != null && split.getScene().getWindow() != null
                        && split.getScene().getWindow().isShowing()) {
                    NODO.putDouble(k, b.doubleValue());
                }
            });
        }
    }
}
