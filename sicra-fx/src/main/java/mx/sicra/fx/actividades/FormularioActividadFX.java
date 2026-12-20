package mx.sicra.fx.actividades;

import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import mx.sicra.core.actividades.Categoria;
import mx.sicra.fx.componentes.FormatosFX;

/** Campos de una actividad (vista de {@link FormularioActividad}); cambiar la categoría la mueve. */
public class FormularioActividadFX extends GridPane {

    private final TextField txtNombre = new TextField();
    private final TextField txtDescripcion = new TextField();
    private final ComboBox<Categoria> cmbCategoria = new ComboBox<>();
    private final Label lblMueve = new Label("Al guardar, la actividad se mueve a esta categoría.");
    private final Label lblMensaje = new Label();

    public FormularioActividadFX() {
        setHgap(8);
        setVgap(8);
        ColumnConstraints c0 = new ColumnConstraints(95);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        getColumnConstraints().addAll(c0, c1);
        txtNombre.setPromptText("p. ej. APLICACION DE HERBICIDA");
        txtNombre.setTextFormatter(FormatosFX.texto(60, true));
        txtDescripcion.setPromptText("Opcional");
        txtDescripcion.setTextFormatter(FormatosFX.texto(150, false));
        cmbCategoria.setVisibleRowCount(14);
        cmbCategoria.setCellFactory(v -> celda());
        cmbCategoria.setButtonCell(celda());
        lblMueve.getStyleClass().add(atlantafx.base.theme.Styles.WARNING);
        lblMueve.setWrapText(true);
        fila(0, "Nombre *", txtNombre);
        fila(1, "Descripción", txtDescripcion);
        fila(2, "Categoría *", cmbCategoria);
        add(lblMueve, 1, 3);
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        add(lblMensaje, 0, 4, 2, 1);
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());
    }

    private static ListCell<Categoria> celda() {
        return new ListCell<>() {
            @Override
            protected void updateItem(Categoria c, boolean vacia) {
                super.updateItem(c, vacia);
                setText(vacia || c == null ? null : c.nombre() + (c.distribuible() ? "  · distribuible" : "")
                        + (c.activo() ? "" : "  (de baja)"));
            }
        };
    }

    public void enlazar(FormularioActividad f) {
        txtNombre.textProperty().bindBidirectional(f.nombreProperty());
        txtDescripcion.textProperty().bindBidirectional(f.descripcionProperty());
        cmbCategoria.setItems(f.categorias());
        cmbCategoria.valueProperty().bindBidirectional(f.categoriaProperty());
        lblMueve.visibleProperty().bind(f.seMueveProperty());
        lblMueve.managedProperty().bind(lblMueve.visibleProperty());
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
