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
 * <p>Adorno común (componentes.css): franja del color de acento arriba, el encabezado (el contenedor del
 * {@code .icono-titulo}) como banda con degradado y el ícono en un círculo, subrayado de las cabeceras de tabla y barrita en los títulos de sección
 * ({@code .title-4}); todo con el acento del tema del usuario.</p>
 *
 * <p>{@code VentanaFX} la aplica sola; una aplicación JavaFX pura (demos) llama {@link #envolver}.</p>
 */
public final class RaizFX extends StackPane {

    private final ModalPane modal = new ModalPane();
    private final VBox avisos = new VBox();
    /** El encabezado (ícono + título) de la pantalla, si lo tiene. */
    private javafx.scene.layout.Pane encabezado;

    private RaizFX(Parent contenido) {
        getStyleClass().add("raiz-sicra");
        avisos.getStyleClass().add("capa-avisos");
        avisos.setAlignment(Pos.TOP_RIGHT);
        avisos.setPickOnBounds(false);   // la capa vacía no tapa los clics del contenido
        avisos.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        getChildren().addAll(contenido, avisos, modal);
        // Encabezado de la ventana (ícono + título): el contenedor del ícono de título lleva la línea de acento.
        Node icono = contenido.lookup(".icono-titulo");
        if (icono != null && icono.getParent() instanceof javafx.scene.layout.Pane encabezado) {
            this.encabezado = encabezado;
            encabezado.getStyleClass().add("encabezado-ventana");
            // El ícono va dentro de un círculo del color de acento.
            int i = encabezado.getChildren().indexOf(icono);
            StackPane circulo = new StackPane();
            circulo.getStyleClass().add("circulo-icono");
            encabezado.getChildren().set(i, circulo);
            circulo.getChildren().add(icono);
        }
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

    /**
     * Botón «Maximizar / Restaurar» al final del encabezado (como el de las ventanas Swing) y doble clic en el
     * encabezado para lo mismo. Los diálogos de Java no tienen botón de maximizar en la barra de título; lo hace
     * la ventana ({@code VentanaFX}). Sin encabezado {@code HBox} no se agrega nada.
     *
     * @param alternar   maximiza o regresa al tamaño previo (se llama en el hilo de JavaFX)
     * @param maximizado si la ventana está maximizada (cambia el texto y el ícono del botón)
     */
    public void ponerMaximizar(Runnable alternar, javafx.beans.value.ObservableBooleanValue maximizado) {
        if (!(encabezado instanceof javafx.scene.layout.HBox hb) || hb.lookup(".boton-maximizar") != null) {
            return;
        }
        javafx.scene.control.Button b = new javafx.scene.control.Button();
        b.getStyleClass().addAll("boton-maximizar", atlantafx.base.theme.Styles.SMALL);
        b.setFocusTraversable(false);
        b.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        Runnable pintar = () -> {
            boolean m = maximizado.get();
            b.setText(m ? "Restaurar" : "Maximizar");
            b.setGraphic(new org.kordamp.ikonli.javafx.FontIcon(m ? "mdi2w-window-restore" : "mdi2w-window-maximize"));
            b.setTooltip(new javafx.scene.control.Tooltip(m ? "Regresar la ventana a su tamaño anterior"
                    : "Ocupar toda la pantalla (doble clic en el encabezado hace lo mismo)"));
        };
        pintar.run();
        maximizado.addListener((o, a, n) -> pintar.run());
        b.setOnAction(e -> alternar.run());
        // si nada del encabezado empuja a la derecha, un espaciador deja el botón en la esquina
        boolean empuja = hb.getChildren().stream().anyMatch(n -> javafx.scene.layout.HBox.getHgrow(n)
                == javafx.scene.layout.Priority.ALWAYS);
        if (!empuja) {
            javafx.scene.layout.Region esp = new javafx.scene.layout.Region();
            javafx.scene.layout.HBox.setHgrow(esp, javafx.scene.layout.Priority.ALWAYS);
            hb.getChildren().add(esp);
        }
        hb.getChildren().add(b);
        hb.addEventHandler(javafx.scene.input.MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY && e.getClickCount() == 2
                    && !(e.getTarget() instanceof javafx.scene.Node t && dentroDeControl(t, hb))) {
                alternar.run();
            }
        });
    }

    /** ¿El clic cayó en un control del encabezado (botón, combo, campo)? Entonces no es doble clic de maximizar. */
    private static boolean dentroDeControl(Node n, Node hasta) {
        for (Node x = n; x != null && x != hasta; x = x.getParent()) {
            if (x instanceof javafx.scene.control.Control && !(x instanceof javafx.scene.control.Label)) {
                return true;
            }
        }
        return false;
    }

    ModalPane modal() {
        return modal;
    }

    VBox avisos() {
        return avisos;
    }
}
