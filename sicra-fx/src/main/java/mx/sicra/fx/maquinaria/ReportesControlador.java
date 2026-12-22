package mx.sicra.fx.maquinaria;

import java.time.LocalDate;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import mx.sicra.core.maquinaria.ReportesMaquinariaServicio;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.FormatosFX;

/** Pestaña Reportes: periodo y los reportes de Maquinaria (los genera Pineapple, con los datos del núcleo). */
public class ReportesControlador {

    @FXML private DatePicker dpInicio;
    @FXML private DatePicker dpFin;
    @FXML private Label lblMensaje;
    @FXML private VBox lista;

    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);

    @FXML
    private void initialize() {
        FormatosFX.hastaHoy(dpInicio);
        FormatosFX.hastaHoy(dpFin);
        LocalDate hoy = LocalDate.now();
        dpInicio.setValue(hoy.withDayOfYear(1));
        dpFin.setValue(hoy);
        lblMensaje.textProperty().bind(mensaje());
    }

    void configurar(OpcionesMaquinaria op) {
        this.opciones = op;
        lista.getChildren().clear();
        for (ReporteMaquinaria r : ReporteMaquinaria.values()) {
            lista.getChildren().add(tarjeta(r));
        }
        if (op.reportes() == null) {
            Label l = new Label("Los reportes se generan desde SiCRA.");
            l.getStyleClass().add("text-muted");
            lista.getChildren().add(l);
        }
    }

    /** Regla del núcleo para el periodo; vacío si está bien. */
    private StringBinding mensaje() {
        return Bindings.createStringBinding(() -> {
            try {
                ReportesMaquinariaServicio.validarPeriodo(dpInicio.getValue(), dpFin.getValue());
                return "";
            } catch (ErrorNegocio e) {
                return e.getMessage();
            }
        }, dpInicio.valueProperty(), dpFin.valueProperty());
    }

    private HBox tarjeta(ReporteMaquinaria r) {
        Label titulo = new Label(r.titulo() + "  ·  " + r.clave());
        titulo.getStyleClass().add("etiqueta-campo");
        Label desc = new Label(r.descripcion());
        desc.getStyleClass().add("text-muted");
        desc.setWrapText(true);
        VBox textos = new VBox(2, titulo, desc);
        HBox.setHgrow(textos, Priority.ALWAYS);
        Button generar = new Button("Generar");
        generar.getStyleClass().add("accent");
        generar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        generar.disableProperty().bind(Bindings.createBooleanBinding(() -> opciones.reportes() == null
                || r.conPeriodo() && !lblMensaje.getText().isEmpty(), lblMensaje.textProperty()));
        generar.setOnAction(e -> generar(r));
        HBox h = new HBox(12, textos, generar);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setPadding(new Insets(10, 12, 10, 12));
        h.getStyleClass().add("tarjeta-reporte");
        return h;
    }

    private void generar(ReporteMaquinaria r) {
        if (opciones.reportes() == null) {
            return;
        }
        LocalDate ini = dpInicio.getValue(), fin = dpFin.getValue();
        VentanaFX.de(lista).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(
                () -> opciones.reportes().periodo(v, r, ini, fin)));
    }
}
