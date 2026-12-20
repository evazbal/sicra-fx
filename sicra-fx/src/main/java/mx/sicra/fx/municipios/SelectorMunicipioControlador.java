package mx.sicra.fx.municipios;

import java.util.List;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import mx.sicra.core.municipios.Estado;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.municipios.MunicipioServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Selector de municipio (predios, personal): muestra todos, preselecciona el actual y permite dar de alta uno
 * nuevo con el {@link FormularioMunicipio} del catálogo, que queda elegido. Devuelve la elección con
 * {@link VentanaFX#cerrarCon(Object)}; lo abre {@link SelectorMunicipioFX}.
 */
public class SelectorMunicipioControlador {

    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Municipio> tabla;
    @FXML private Button btnNuevo;
    @FXML private Button btnElegir;

    private final MunicipioServicio servicio = new MunicipioServicio();
    private List<Estado> estados = List.of();
    private List<Municipio> todos = List.of();

    /** Llamar justo después de cargar el FXML. */
    void configurar(int idActual) {
        cargar(idActual);
    }

    @FXML
    private void initialize() {
        tabla.columnaTexto("Municipio", Municipio::nombre).setPrefWidth(220);
        tabla.columnaTexto("Estado", m -> m.estado() == null ? "— sin estado —" : m.estado()).setPrefWidth(140);
        tabla.columnaEntero("Predios", m -> m.usos().predios());
        tabla.columnaEntero("Personal", m -> m.usos().personal());
        tabla.filtrarCon(txtBuscar.textProperty(), m -> m.nombre() + " " + (m.estado() == null ? "" : m.estado()));
        tabla.setMensajeVacio("Cargando municipios…");
        tabla.setAlActivar(this::devolver);
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " municipio" : " municipios");
        }, tabla.filasVisibles()));
        btnElegir.disableProperty().bind(tabla.seleccionado().isNull());
        btnNuevo.setDisable(true);   // hasta tener los estados

        txtBuscar.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && !tabla.getItems().isEmpty()) {
                devolver(tabla.getItems().get(0));
                e.consume();
            } else if (e.getCode() == KeyCode.DOWN && !tabla.getItems().isEmpty()) {
                tabla.requestFocus();
                if (tabla.getSelectionModel().isEmpty()) {
                    tabla.getSelectionModel().selectFirst();
                }
                e.consume();
            }
        });
    }

    private void cargar(int idSeleccionar) {
        TareaFX.ejecutar(() -> new Object[]{servicio.estados(), servicio.listar()}, r -> {
            @SuppressWarnings("unchecked") List<Estado> e = (List<Estado>) r[0];
            @SuppressWarnings("unchecked") List<Municipio> m = (List<Municipio>) r[1];
            estados = e;
            todos = m;
            tabla.setDatos(m);
            tabla.setMensajeVacio(m.isEmpty() ? "Aún no hay municipios: registre uno con «Nuevo…»"
                    : "Ningún municipio coincide con la búsqueda");
            btnNuevo.setDisable(false);
            if (idSeleccionar != 0 && tabla.seleccionar(x -> x.id() == idSeleccionar)) {
                Platform.runLater(tabla::requestFocus);
            } else {
                Platform.runLater(txtBuscar::requestFocus);
            }
        }, error -> {
            tabla.setMensajeVacio("No se pudieron cargar los municipios");
            DialogosFX.fallo(tabla, "cargar los municipios", error);
        });
    }

    @FXML
    private void nuevo() {
        FormularioMunicipio f = new FormularioMunicipio();
        f.estados().setAll(estados);
        f.existentes().setAll(todos);
        FormularioMunicipioFX vista = new FormularioMunicipioFX();
        vista.setEstados(estados);
        vista.enlazar(f);
        f.cargar(null, null);
        // Si se escribió algo en la búsqueda, se propone como nombre.
        if (!txtBuscar.getText().isBlank()) {
            f.nombreProperty().set(txtBuscar.getText());
        }
        DialogosFX.formulario(tabla, "Nuevo municipio", vista, "Registrar y elegir",
                f.cambiadoProperty().and(f.mensajeProperty().isEmpty()), () -> {
                    var datos = f.datos().orElseThrow();
                    TareaFX.ejecutar(() -> servicio.crear(datos), this::devolver,
                            error -> DialogosFX.fallo(tabla, "registrar el municipio", error));
                });
        Platform.runLater(vista.campoNombre()::requestFocus);
    }

    @FXML
    private void elegir() {
        Municipio m = tabla.seleccionado().get();
        if (m != null) {
            devolver(m);
        }
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(tabla);
    }

    private void devolver(Municipio m) {
        VentanaFX.de(tabla).ifPresent(w -> w.cerrarCon(m));
    }
}
