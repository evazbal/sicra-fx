package mx.sicra.fx.municipios;

import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import mx.sicra.core.municipios.Estado;
import mx.sicra.fx.componentes.FormatosFX;

/**
 * Campos de un municipio (vista de {@link FormularioMunicipio}): nombre, estado y el mensaje de validación. Se
 * usa en el panel del catálogo y en el alta rápida del selector.
 * En FXML: {@code <FormularioMunicipioFX fx:id="formulario"/>}, y en el controlador {@link #enlazar}.
 */
public class FormularioMunicipioFX extends GridPane {

    private final TextField txtNombre = new TextField();
    private final ComboBox<Estado> cmbEstado = new ComboBox<>();
    private final Label lblMensaje = new Label();

    public FormularioMunicipioFX() {
        setHgap(8);
        setVgap(8);
        getColumnConstraints().addAll(new ColumnConstraints(110), columnaQueCrece());

        txtNombre.setPromptText("Sin el estado, p. ej. ISLA");
        txtNombre.setTextFormatter(FormatosFX.texto(80, true));
        cmbEstado.setPromptText("Elija el estado");
        cmbEstado.setVisibleRowCount(12);

        fila(0, "Nombre", txtNombre);
        fila(1, "Estado", cmbEstado);
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        lblMensaje.setPadding(new Insets(2, 0, 0, 0));
        add(lblMensaje, 0, 2, 2, 1);
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());
    }

    /** Pone los estados del combo. Llamar antes de {@link #enlazar}. */
    public void setEstados(List<Estado> estados) {
        cmbEstado.getItems().setAll(estados);
    }

    /** Enlaza los campos al modelo. Llamar una vez, tras {@link #setEstados}. */
    public void enlazar(FormularioMunicipio f) {
        txtNombre.textProperty().bindBidirectional(f.nombreProperty());
        cmbEstado.valueProperty().bindBidirectional(f.estadoProperty());
        lblMensaje.textProperty().bind(f.mensajeProperty());
    }

    public TextField campoNombre() {
        return txtNombre;
    }

    private void fila(int r, String etiqueta, Region campo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        add(l, 0, r);
        add(campo, 1, r);
    }

    private static ColumnConstraints columnaQueCrece() {
        ColumnConstraints c = new ColumnConstraints();
        c.setHgrow(Priority.ALWAYS);
        return c;
    }
}
