package mx.sicra.fx.variedades;

import javafx.geometry.Insets;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import mx.sicra.core.variedades.TipoVariedad;
import mx.sicra.fx.componentes.ComboCultivoFX;
import mx.sicra.fx.componentes.FormatosFX;

/**
 * Campos de una variedad (vista de {@link FormularioVariedad}): nombre, cultivo, tipo, obtentor, días a madurez
 * y el mensaje de validación. Se usa en el panel del catálogo y en el alta rápida del selector.
 * En FXML: {@code <FormularioVariedadFX fx:id="formulario"/>}, y en el controlador {@link #enlazar}.
 */
public class FormularioVariedadFX extends GridPane {

    private final TextField txtNombre = new TextField();
    private final ComboCultivoFX cmbCultivo = new ComboCultivoFX();
    private final ComboBox<TipoVariedad> cmbTipo = new ComboBox<>();
    private final TextField txtObtentor = new TextField();
    private final TextField txtDias = new TextField();
    private final Label lblMensaje = new Label();
    private final Label lblCultivoFijo = new Label();

    public FormularioVariedadFX() {
        setHgap(8);
        setVgap(8);
        getColumnConstraints().addAll(new ColumnConstraints(110), columnaQueCrece());

        txtNombre.setPromptText("p. ej. MD2");
        txtNombre.setTextFormatter(FormatosFX.texto(45, true));
        cmbTipo.getItems().setAll(TipoVariedad.values());
        cmbTipo.setMaxWidth(Double.MAX_VALUE);
        txtObtentor.setPromptText("Casa comercial o programa (opcional)");
        txtObtentor.setTextFormatter(FormatosFX.texto(80, false));
        txtDias.setPromptText("Opcional");
        txtDias.setTextFormatter(FormatosFX.entero(4));

        fila(0, "Nombre", txtNombre);
        fila(1, "Cultivo", cmbCultivo);
        lblCultivoFijo.getStyleClass().add("text-muted");
        lblCultivoFijo.setWrapText(true);
        lblCultivoFijo.setMinHeight(Region.USE_PREF_SIZE);
        add(lblCultivoFijo, 1, 2);
        fila(3, "Tipo", cmbTipo);
        fila(4, "Obtentor", txtObtentor);
        fila(5, "Días a madurez", txtDias);
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        lblMensaje.setPadding(new Insets(2, 0, 0, 0));
        add(lblMensaje, 0, 6, 2, 1);
        ocultarSiVacio(lblMensaje);
        ocultarSiVacio(lblCultivoFijo);
    }

    /** Enlaza los campos al modelo. Llamar una vez, tras cargar los cultivos en el combo. */
    public void enlazar(FormularioVariedad f) {
        txtNombre.textProperty().bindBidirectional(f.nombreProperty());
        cmbCultivo.valueProperty().bindBidirectional(f.cultivoProperty());
        cmbCultivo.disableProperty().bind(f.cultivoBloqueadoProperty());
        cmbTipo.valueProperty().bindBidirectional(f.tipoProperty());
        txtObtentor.textProperty().bindBidirectional(f.obtentorProperty());
        txtDias.textProperty().bindBidirectional(f.diasProperty());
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
