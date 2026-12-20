package mx.sicra.fx.tiposplanta;

import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import mx.sicra.fx.componentes.ComboCultivoFX;
import mx.sicra.fx.componentes.FormatosFX;

/**
 * Campos de un tipo de planta (vista de {@link FormularioTipoPlanta}): nombre, cultivo, peso medio y el mensaje
 * de validación. Se usa en el panel del catálogo y en el alta rápida del selector.
 * En FXML: {@code <FormularioTipoPlantaFX fx:id="formulario"/>}, y en el controlador {@link #enlazar}.
 */
public class FormularioTipoPlantaFX extends GridPane {

    private final TextField txtNombre = new TextField();
    private final ComboCultivoFX cmbCultivo = new ComboCultivoFX();
    private final TextField txtPeso = new TextField();
    private final Label lblMensaje = new Label();
    private final Label lblCultivoFijo = new Label();

    public FormularioTipoPlantaFX() {
        setHgap(8);
        setVgap(8);
        getColumnConstraints().addAll(new ColumnConstraints(110), columnaQueCrece());

        txtNombre.setPromptText("p. ej. CLAVO MEDIANO");
        txtNombre.setTextFormatter(FormatosFX.texto(45, true));
        txtPeso.setPromptText("Gramos (opcional)");
        txtPeso.setTextFormatter(FormatosFX.decimal(2, false));
        txtPeso.getStyleClass().add("alinear-derecha");

        fila(0, "Nombre", txtNombre);
        fila(1, "Cultivo", cmbCultivo);
        lblCultivoFijo.getStyleClass().add("text-muted");
        lblCultivoFijo.setWrapText(true);
        lblCultivoFijo.setMinHeight(Region.USE_PREF_SIZE);
        add(lblCultivoFijo, 1, 2);
        fila(3, "Peso medio (g)", txtPeso);
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        lblMensaje.setPadding(new Insets(2, 0, 0, 0));
        add(lblMensaje, 0, 4, 2, 1);
        ocultarSiVacio(lblMensaje);
        ocultarSiVacio(lblCultivoFijo);
    }

    /** Enlaza los campos al modelo. Llamar una vez, tras cargar los cultivos en el combo. */
    public void enlazar(FormularioTipoPlanta f) {
        txtNombre.textProperty().bindBidirectional(f.nombreProperty());
        cmbCultivo.valueProperty().bindBidirectional(f.cultivoProperty());
        cmbCultivo.disableProperty().bind(f.cultivoBloqueadoProperty());
        txtPeso.textProperty().bindBidirectional(f.pesoProperty());
        lblMensaje.textProperty().bind(f.mensajeProperty());
    }

    /** Texto bajo el combo de cultivo cuando está bloqueado (por qué). */
    public void setMotivoCultivoFijo(String motivo) {
        lblCultivoFijo.setText(motivo == null ? "" : motivo);
    }

    public ComboCultivoFX comboCultivo() {
        return cmbCultivo;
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

    private static void ocultarSiVacio(Label l) {
        l.managedProperty().bind(l.textProperty().isNotEmpty());
        l.visibleProperty().bind(l.managedProperty());
    }
}
