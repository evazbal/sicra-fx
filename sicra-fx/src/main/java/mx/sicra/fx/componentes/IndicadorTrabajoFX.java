package mx.sicra.fx.componentes;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.util.Duration;

/**
 * Aviso de «trabajando» bien visible (equivalente FX de la barra de carga de Swing): barra animada en el color de
 * acento del tema y el mensaje en negritas con un parpadeo suave. Aparece solo si el trabajo tarda más de un instante
 * (sin destellos en lo rápido) y se oculta solo al terminar. Ligar {@link #ocupadoProperty()} al estado de la pantalla.
 */
public final class IndicadorTrabajoFX extends HBox {

    private static final Duration DEMORA = Duration.millis(250);

    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final Label mensaje = new Label("Trabajando, espere…");
    private final FadeTransition parpadeo;
    private final PauseTransition demora = new PauseTransition(DEMORA);

    public IndicadorTrabajoFX() {
        super(8);
        ProgressBar barra = new ProgressBar(ProgressBar.INDETERMINATE_PROGRESS);
        barra.setPrefWidth(180);
        mensaje.getStyleClass().add("indicador-trabajo-texto");
        getChildren().addAll(barra, mensaje);
        getStyleClass().add("indicador-trabajo");
        setAlignment(Pos.CENTER_LEFT);
        setVisible(false);
        setManaged(false);
        setMouseTransparent(true);

        parpadeo = new FadeTransition(Duration.millis(650), mensaje);
        parpadeo.setFromValue(1.0);
        parpadeo.setToValue(0.45);
        parpadeo.setAutoReverse(true);
        parpadeo.setCycleCount(Animation.INDEFINITE);

        demora.setOnFinished(e -> mostrar(true));
        ocupado.addListener((o, antes, ahora) -> {
            if (ahora) {
                demora.playFromStart();
            } else {
                demora.stop();
                mostrar(false);
            }
        });
    }

    private void mostrar(boolean si) {
        setVisible(si);
        setManaged(si);
        if (si) {
            parpadeo.playFromStart();
        } else {
            parpadeo.stop();
            mensaje.setOpacity(1);
        }
    }

    public BooleanProperty ocupadoProperty() {
        return ocupado;
    }

    /** Qué se está haciendo («Guardando…», «Generando el flujo…»). */
    public void setMensaje(String texto) {
        mensaje.setText(texto == null || texto.isBlank() ? "Trabajando, espere…" : texto);
    }

    /** «guardar el escenario» → «Guardando el escenario»: el texto del aviso para una acción en infinitivo. */
    public static String gerundio(String accion) {
        if (accion == null || accion.isBlank()) {
            return "Trabajando";
        }
        int esp = accion.indexOf(' ');
        String verbo = esp < 0 ? accion : accion.substring(0, esp);
        String resto = esp < 0 ? "" : accion.substring(esp);
        String g;
        if (verbo.endsWith("eer")) {
            g = verbo.substring(0, verbo.length() - 2) + "yendo";
        } else if (verbo.endsWith("ar")) {
            g = verbo.substring(0, verbo.length() - 2) + "ando";
        } else if (verbo.endsWith("er") || verbo.endsWith("ir")) {
            g = verbo.substring(0, verbo.length() - 2) + "iendo";
        } else {
            return "Trabajando: " + accion;
        }
        return Character.toUpperCase(g.charAt(0)) + g.substring(1) + resto;
    }

}
