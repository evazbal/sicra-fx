package mx.sicra.fx.componentes;

import atlantafx.base.controls.ModalPane;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Raíz estándar de una pantalla de SiCRA-FX: el contenido + una capa {@link ModalPane} para los
 * diálogos ({@link DialogosFX}) + una capa de avisos breves. Los diálogos se dibujan DENTRO de la escena:
 * dentro de un JFXPanel (pantalla JavaFX en Swing), una ventana JavaFX aparte no quedaría modal respecto a
 * Swing y pierde el foco en Wayland.
 *
 * <p>{@code VentanaFX} la aplica sola; una aplicación JavaFX pura (demos) llama {@link #envolver}.</p>
 */
public final class RaizFX extends StackPane {

    private final ModalPane modal = new ModalPane();
    private final VBox avisos = new VBox();

    private RaizFX(Parent contenido) {
        getStyleClass().add("raiz-sicra");
        avisos.getStyleClass().add("capa-avisos");
        avisos.setAlignment(Pos.TOP_RIGHT);
        avisos.setPickOnBounds(false);   // la capa vacía no tapa los clics del contenido
        avisos.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        getChildren().addAll(contenido, avisos, modal);
    }

    /** Envuelve el contenido (si ya es una RaizFX la devuelve tal cual). */
    public static RaizFX envolver(Parent contenido) {
        return contenido instanceof RaizFX r ? r : new RaizFX(contenido);
    }

    /** La raíz de la escena del nodo, si es una RaizFX. */
    public static Optional<RaizFX> de(Node nodo) {
        if (nodo == null || nodo.getScene() == null) {
            return Optional.empty();
        }
        return nodo.getScene().getRoot() instanceof RaizFX r ? Optional.of(r) : Optional.empty();
    }

    ModalPane modal() {
        return modal;
    }

    VBox avisos() {
        return avisos;
    }
}
