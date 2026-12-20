package mx.sicra.fx.actividades;

import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import mx.sicra.fx.componentes.FormatosFX;

/** Campos de una categoría de inversión (vista de {@link FormularioCategoria}). */
public class FormularioCategoriaFX extends GridPane {

    private final TextField txtNombre = new TextField();
    private final TextField txtDescripcion = new TextField();
    private final CheckBox chkDistribuible = new CheckBox("Distribuible (gasto general)");
    private final Label lblAyuda = new Label();
    private final Label lblMensaje = new Label();

    public FormularioCategoriaFX() {
        setHgap(8);
        setVgap(8);
        ColumnConstraints c0 = new ColumnConstraints(95);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        getColumnConstraints().addAll(c0, c1);
        txtNombre.setPromptText("p. ej. CONTROL DE MALEZAS");
        txtNombre.setTextFormatter(FormatosFX.texto(60, true));
        txtDescripcion.setPromptText("Opcional");
        txtDescripcion.setTextFormatter(FormatosFX.texto(150, false));
        lblAyuda.getStyleClass().add("text-muted");
        lblAyuda.setWrapText(true);
        lblAyuda.setMinHeight(Region.USE_PREF_SIZE);
        fila(0, "Nombre *", txtNombre);
        fila(1, "Descripción", txtDescripcion);
        add(chkDistribuible, 1, 2);
        add(lblAyuda, 1, 3);
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        add(lblMensaje, 0, 4, 2, 1);
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());
    }

    public void enlazar(FormularioCategoria f) {
        txtNombre.textProperty().bindBidirectional(f.nombreProperty());
        txtDescripcion.textProperty().bindBidirectional(f.descripcionProperty());
        chkDistribuible.selectedProperty().bindBidirectional(f.distribuibleProperty());
        chkDistribuible.disableProperty().bind(f.distribuibleEditableProperty().not());
        lblAyuda.textProperty().bind(f.ayudaDistribuibleProperty());
        lblMensaje.textProperty().bind(f.mensajeProperty());
    }

    public TextField campoNombre() { return txtNombre; }

    private void fila(int r, String etiqueta, Region campo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        add(l, 0, r);
        add(campo, 1, r);
    }
}
