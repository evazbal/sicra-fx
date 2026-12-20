package mx.sicra.fx.proveedores;

import java.util.List;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import mx.sicra.core.proveedores.FichaProveedor;
import mx.sicra.core.proveedores.ProveedoresServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Selector de proveedor (entradas de almacén, devoluciones): solo ACTIVOS, preselecciona el actual y permite
 * dar de alta uno nuevo, que queda elegido. Lo abre {@link SelectorProveedorFX}.
 */
public class SelectorProveedorControlador {

    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<FichaProveedor> tabla;
    @FXML private Button btnNuevo;
    @FXML private Button btnElegir;

    private final ProveedoresServicio servicio = new ProveedoresServicio();
    private List<FichaProveedor> todos = List.of();

    /** Llamar justo después de cargar el FXML. */
    void configurar(int idActual) {
        cargar(idActual);
    }

    @FXML
    private void initialize() {
        tabla.columnaTexto("Razón social", FichaProveedor::razonSocial).setPrefWidth(260);
        tabla.columnaTexto("Teléfono", f -> ProveedoresServicio.formatoTelefono(f.datos().telOficina1())).setPrefWidth(120);
        tabla.columnaTexto("Contacto", f -> f.datos().contacto()).setPrefWidth(150);
        tabla.columnaEntero("Entradas", FichaProveedor::entradas).setPrefWidth(85);
        tabla.filtrarCon(txtBuscar.textProperty(), f -> f.razonSocial() + " " + f.datos().contacto() + " "
                + (f.datos().rfc() == null ? "" : f.datos().rfc()));
        tabla.setMensajeVacio("Cargando proveedores…");
        tabla.setAlActivar(this::devolver);
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " proveedor" : " proveedores");
        }, tabla.filasVisibles()));
        btnElegir.disableProperty().bind(tabla.seleccionado().isNull());
        btnNuevo.setDisable(true);   // hasta tener la lista (para avisar de repetidos)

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
        TareaFX.ejecutar(servicio::listar, lista -> {
            todos = lista;
            List<FichaProveedor> activos = lista.stream().filter(FichaProveedor::activo).toList();
            tabla.setDatos(activos);
            tabla.setMensajeVacio(activos.isEmpty() ? "No hay proveedores activos: registre uno con «Nuevo…»"
                    : "Ningún proveedor coincide con la búsqueda");
            btnNuevo.setDisable(false);
            if (idSeleccionar != 0 && tabla.seleccionar(x -> x.id() == idSeleccionar)) {
                Platform.runLater(tabla::requestFocus);
            } else {
                Platform.runLater(txtBuscar::requestFocus);
            }
        }, error -> {
            tabla.setMensajeVacio("No se pudieron cargar los proveedores");
            DialogosFX.fallo(tabla, "cargar los proveedores", error);
        });
    }

    @FXML
    private void nuevo() {
        FormularioProveedor f = new FormularioProveedor();
        f.existentes().setAll(todos);
        FormularioProveedorFX vista = new FormularioProveedorFX();
        vista.enlazar(f);
        f.cargar(null);
        if (!txtBuscar.getText().isBlank()) {
            f.razonSocialProperty().set(txtBuscar.getText());   // lo buscado se propone como razón social
        }
        DialogosFX.formulario(tabla, "Nuevo proveedor", vista, "Registrar y elegir",
                f.cambiadoProperty().and(f.mensajeProperty().isEmpty()), () -> {
                    var datos = f.datos().orElseThrow();
                    TareaFX.ejecutar(() -> servicio.crear(datos), this::devolver,
                            error -> DialogosFX.fallo(tabla, "registrar el proveedor", error));
                });
        Platform.runLater(vista.campoRazonSocial()::requestFocus);
    }

    @FXML
    private void elegir() {
        FichaProveedor p = tabla.seleccionado().get();
        if (p != null) {
            devolver(p);
        }
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(tabla);
    }

    private void devolver(FichaProveedor p) {
        VentanaFX.de(tabla).ifPresent(w -> w.cerrarCon(p));
    }
}
