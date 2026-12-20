package mx.sicra.fx.personal;

import java.util.List;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.personal.ResumenGrupo;
import mx.sicra.fx.componentes.ComboBuscableFX;
import mx.sicra.fx.componentes.FormatosFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Campos de un empleado (vista de {@link FormularioEmpleado}). Municipio y grupo con botón «+» para dar de alta
 * uno nuevo sin salir; el controlador decide qué hacen ({@link #botonNuevoMunicipio}, {@link #botonNuevoGrupo}).
 */
public class FormularioEmpleadoFX extends GridPane {

    static final String MASCARA_TEL = "(###) ###-####";

    private final TextField txtNombre = new TextField();
    private final ComboBuscableFX<Municipio> cmbMunicipio = new ComboBuscableFX<>();
    private final Button btnNuevoMunicipio = mas("Registrar un municipio nuevo");
    private final TextField txtLocalidad = new TextField();
    private final TextField txtTelParticular = new TextField();
    private final TextField txtTelContacto = new TextField();
    private final TextField txtRfc = new TextField();
    private final TextField txtCurp = new TextField();
    private final ComboBox<ResumenGrupo> cmbGrupo = new ComboBox<>();
    private final Button btnNuevoGrupo = mas("Registrar un grupo de trabajo nuevo");
    private final Label lblMensaje = new Label();

    public FormularioEmpleadoFX() {
        setHgap(8);
        setVgap(8);
        ColumnConstraints c0 = new ColumnConstraints(105);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        getColumnConstraints().addAll(c0, c1);

        txtNombre.setPromptText("Nombre completo");
        txtNombre.setTextFormatter(FormatosFX.texto(80, true));
        cmbMunicipio.setTexto(Municipio::nombreCompleto);
        cmbMunicipio.setBuscarEn(m -> m.nombre() + " " + (m.estado() == null ? "" : m.estado()));
        cmbMunicipio.setPromptText("Escriba para buscar el municipio…");
        txtLocalidad.setPromptText("Opcional");
        txtLocalidad.setTextFormatter(FormatosFX.texto(65, false));
        txtTelParticular.setTextFormatter(FormatosFX.mascara(MASCARA_TEL));
        txtTelParticular.setPromptText("Opcional · 10 dígitos");
        txtTelContacto.setTextFormatter(FormatosFX.mascara(MASCARA_TEL));
        txtTelContacto.setPromptText("Opcional · 10 dígitos");
        txtRfc.setTextFormatter(FormatosFX.texto(13, true));
        txtRfc.setPromptText("Opcional · 13 caracteres");
        txtCurp.setTextFormatter(FormatosFX.texto(18, true));
        txtCurp.setPromptText("Opcional · 18 caracteres");
        cmbGrupo.setPromptText("Elija el grupo");
        cmbGrupo.setVisibleRowCount(14);
        // Sin esto, el combo pierde el texto de ayuda cuando su valor regresa a vacío (falla conocida de JavaFX).
        cmbGrupo.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(ResumenGrupo g, boolean vacia) {
                super.updateItem(g, vacia);
                setText(vacia || g == null ? cmbGrupo.getPromptText() : g.nombre());
                getStyleClass().remove("text-muted");
                if (vacia || g == null) {
                    getStyleClass().add("text-muted");
                }
            }
        });

        fila(0, "Nombre *", txtNombre);
        fila(1, "Municipio *", conBoton(cmbMunicipio, btnNuevoMunicipio));
        fila(2, "Localidad", txtLocalidad);
        fila(3, "Tel. particular", txtTelParticular);
        fila(4, "Tel. contacto", txtTelContacto);
        fila(5, "RFC", txtRfc);
        fila(6, "CURP", txtCurp);
        fila(7, "Grupo *", conBoton(cmbGrupo, btnNuevoGrupo));
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        lblMensaje.setPadding(new Insets(2, 0, 0, 0));
        add(lblMensaje, 0, 8, 2, 1);
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());
    }

    /** Enlaza los campos al modelo. Llamar una vez. */
    public void enlazar(FormularioEmpleado f) {
        txtNombre.textProperty().bindBidirectional(f.nombreProperty());
        cmbMunicipio.valueProperty().bindBidirectional(f.municipioProperty());
        txtLocalidad.textProperty().bindBidirectional(f.localidadProperty());
        txtTelParticular.textProperty().bindBidirectional(f.telParticularProperty());
        txtTelContacto.textProperty().bindBidirectional(f.telContactoProperty());
        txtRfc.textProperty().bindBidirectional(f.rfcProperty());
        txtCurp.textProperty().bindBidirectional(f.curpProperty());
        cmbGrupo.setItems(f.grupos());
        cmbGrupo.valueProperty().bindBidirectional(f.grupoProperty());
        lblMensaje.textProperty().bind(f.mensajeProperty());
    }

    public void setMunicipios(List<Municipio> municipios) {
        cmbMunicipio.setOpciones(municipios);
    }

    public TextField campoNombre() { return txtNombre; }
    public Button botonNuevoMunicipio() { return btnNuevoMunicipio; }
    public Button botonNuevoGrupo() { return btnNuevoGrupo; }

    private static Button mas(String ayuda) {
        Button b = new Button(null, new FontIcon("mdi2p-plus"));
        b.setTooltip(new Tooltip(ayuda));
        b.setFocusTraversable(false);
        return b;
    }

    private static HBox conBoton(Region campo, Button b) {
        HBox h = new HBox(6, campo, b);
        HBox.setHgrow(campo, Priority.ALWAYS);
        campo.setMaxWidth(Double.MAX_VALUE);
        return h;
    }

    private void fila(int r, String etiqueta, Region campo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        add(l, 0, r);
        add(campo, 1, r);
    }
}
