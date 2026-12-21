package mx.sicra.fx.componentes;

import atlantafx.base.theme.Styles;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.HBox;
import mx.sicra.fx.base.VentanaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Barra estándar de un catálogo: Nuevo · Borrar · Guardar · Cerrar. Las propiedades
 * {@code guardarHabilitado}/{@code borrarHabilitado}/{@code nuevoHabilitado} se enlazan al modelo de la
 * pantalla. Atajos: Ctrl+N nuevo, Ctrl+S guardar. "Cerrar" cierra la ventana si no se indica otra acción.
 * En FXML: {@code <BarraAccionesFX fx:id="barra"/>}.
 */
public class BarraAccionesFX extends HBox {

    private final Button nuevo = boton("Nuevo", "mdi2f-file-plus-outline", "Nuevo (Ctrl+N)");
    private final Button borrar = boton("Borrar", "mdi2d-delete-outline", "Borrar el registro seleccionado");
    private final Button guardar = boton("Guardar", "mdi2c-content-save-outline", "Guardar (Ctrl+S)");
    private final Button cerrar = boton("Cerrar", "mdi2c-close", null);

    private final BooleanProperty nuevoHabilitado = new SimpleBooleanProperty(this, "nuevoHabilitado", true);
    private final BooleanProperty borrarHabilitado = new SimpleBooleanProperty(this, "borrarHabilitado", false);
    private final BooleanProperty guardarHabilitado = new SimpleBooleanProperty(this, "guardarHabilitado", false);

    public BarraAccionesFX() {
        getStyleClass().add("barra-acciones");
        borrar.getStyleClass().addAll(Styles.DANGER, Styles.BUTTON_OUTLINED);
        guardar.getStyleClass().add(Styles.ACCENT);
        guardar.setDefaultButton(false);
        nuevo.disableProperty().bind(nuevoHabilitado.not());
        borrar.disableProperty().bind(borrarHabilitado.not());
        guardar.disableProperty().bind(guardarHabilitado.not());
        cerrar.setOnAction(e -> VentanaFX.cerrarVentanaDe(this));
        getChildren().addAll(nuevo, borrar, guardar, cerrar);
        sceneProperty().addListener((o, antes, escena) -> atajos(escena));
    }

    /**
     * Ctrl+N / Ctrl+S. Con un filtro por barra (no los aceleradores de la escena, que solo guardan uno por tecla):
     * así, si la ventana tiene varias barras (una por pestaña), actúa la que se ve.
     */
    private void atajos(Scene escena) {
        if (escena == null || escena.getProperties().containsKey(this)) {
            return;
        }
        escena.getProperties().put(this, Boolean.TRUE);
        KeyCombination ctrlN = new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN);
        KeyCombination ctrlS = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);
        escena.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (getScene() != escena) {
                return;
            }
            Button b = ctrlN.match(e) ? nuevo : ctrlS.match(e) ? guardar : null;
            if (b != null && !b.isDisabled() && visibleEnArbol(b)) {
                b.fire();
                e.consume();
            }
        });
    }

    private static boolean visibleEnArbol(javafx.scene.Node n) {
        for (javafx.scene.Node x = n; x != null; x = x.getParent()) {
            if (!x.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static Button boton(String texto, String icono, String ayuda) {
        Button b = new Button(texto, new FontIcon(icono));
        if (ayuda != null) {
            b.setTooltip(new Tooltip(ayuda));
        }
        return b;
    }

    public void setOnNuevo(Runnable r) { nuevo.setOnAction(e -> r.run()); }
    public void setOnBorrar(Runnable r) { borrar.setOnAction(e -> r.run()); }
    public void setOnGuardar(Runnable r) { guardar.setOnAction(e -> r.run()); }
    public void setOnCerrar(Runnable r) { cerrar.setOnAction(e -> r.run()); }

    /** Oculta un botón que la pantalla no usa (sin dejar hueco). */
    public static void ocultar(Button b) {
        b.setVisible(false);
        b.setManaged(false);
    }

    public Button getNuevo() { return nuevo; }
    public Button getBorrar() { return borrar; }
    public Button getGuardar() { return guardar; }
    public Button getCerrar() { return cerrar; }

    public BooleanProperty nuevoHabilitadoProperty() { return nuevoHabilitado; }
    public BooleanProperty borrarHabilitadoProperty() { return borrarHabilitado; }
    public BooleanProperty guardarHabilitadoProperty() { return guardarHabilitado; }
}
