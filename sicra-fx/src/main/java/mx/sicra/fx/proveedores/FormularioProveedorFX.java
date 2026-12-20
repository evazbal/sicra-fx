package mx.sicra.fx.proveedores;

import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import mx.sicra.fx.componentes.FormatosFX;

/** Campos de un proveedor (vista de {@link FormularioProveedor}). */
public class FormularioProveedorFX extends GridPane {

    static final String MASCARA_TEL = "(###) ###-####";

    private final TextField txtRazon = new TextField();
    private final TextField txtRfc = new TextField();
    private final TextField txtDireccion = new TextField();
    private final TextField txtTel1 = new TextField();
    private final TextField txtTel2 = new TextField();
    private final TextField txtCorreo = new TextField();
    private final TextField txtContacto = new TextField();
    private final TextField txtTelContacto = new TextField();
    private final TextField txtCorreoContacto = new TextField();
    private final TextArea txtNotas = new TextArea();
    private final Label lblMensaje = new Label();

    public FormularioProveedorFX() {
        setHgap(8);
        setVgap(8);
        ColumnConstraints c0 = new ColumnConstraints(110);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        getColumnConstraints().addAll(c0, c1);

        txtRazon.setPromptText("Nombre o razón social");
        txtRazon.setTextFormatter(FormatosFX.texto(80, true));
        txtRfc.setPromptText("Opcional · 12 (moral) o 13 (física)");
        txtRfc.setTextFormatter(FormatosFX.texto(13, true));
        txtDireccion.setPromptText("Opcional");
        txtDireccion.setTextFormatter(FormatosFX.texto(80, false));
        for (TextField t : new TextField[]{txtTel1, txtTel2, txtTelContacto}) {
            t.setTextFormatter(FormatosFX.mascara(MASCARA_TEL));
            t.setPromptText("Opcional · 10 dígitos");
        }
        txtCorreo.setPromptText("Opcional · ventas@empresa.com");
        txtCorreo.setTextFormatter(FormatosFX.texto(60, false));
        txtContacto.setPromptText("Opcional · quien atiende");
        txtContacto.setTextFormatter(FormatosFX.texto(60, false));
        txtCorreoContacto.setPromptText("Opcional");
        txtCorreoContacto.setTextFormatter(FormatosFX.texto(60, false));
        txtNotas.setPromptText("Opcional · condiciones de pago, días de entrega, cuenta…");
        txtNotas.setWrapText(true);
        txtNotas.setPrefRowCount(3);
        txtNotas.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().length() <= 500 ? c : null));

        fila(0, "Razón social *", txtRazon);
        fila(1, "RFC", txtRfc);
        fila(2, "Dirección", txtDireccion);
        fila(3, "Tel. oficina 1", txtTel1);
        fila(4, "Tel. oficina 2", txtTel2);
        fila(5, "Correo", txtCorreo);
        fila(6, "Contacto", txtContacto);
        fila(7, "Tel. contacto", txtTelContacto);
        fila(8, "Correo contacto", txtCorreoContacto);
        fila(9, "Notas", txtNotas);
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        lblMensaje.setPadding(new Insets(2, 0, 0, 0));
        add(lblMensaje, 0, 10, 2, 1);
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());
    }

    /** Enlaza los campos al modelo. Llamar una vez. */
    public void enlazar(FormularioProveedor f) {
        txtRazon.textProperty().bindBidirectional(f.razonSocialProperty());
        txtRfc.textProperty().bindBidirectional(f.rfcProperty());
        txtDireccion.textProperty().bindBidirectional(f.direccionProperty());
        txtTel1.textProperty().bindBidirectional(f.telOficina1Property());
        txtTel2.textProperty().bindBidirectional(f.telOficina2Property());
        txtCorreo.textProperty().bindBidirectional(f.correoEmpresaProperty());
        txtContacto.textProperty().bindBidirectional(f.contactoProperty());
        txtTelContacto.textProperty().bindBidirectional(f.telContactoProperty());
        txtCorreoContacto.textProperty().bindBidirectional(f.correoContactoProperty());
        txtNotas.textProperty().bindBidirectional(f.notasProperty());
        lblMensaje.textProperty().bind(f.mensajeProperty());
    }

    public TextField campoRazonSocial() { return txtRazon; }

    private void fila(int r, String etiqueta, Region campo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        add(l, 0, r);
        add(campo, 1, r);
    }
}
