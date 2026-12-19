package mx.sicra.fx.ciclos;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import mx.sicra.core.ciclos.Ciclo;
import mx.sicra.core.ciclos.CicloServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Selector de ciclo: lista los ciclos (más recientes primero) y devuelve el elegido a la ventana Swing con
 * {@link VentanaFX#cerrarCon(Object)}. Lo abre {@link SelectorCicloFX}.
 */
public class SelectorCicloControlador {

    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Ciclo> tabla;
    @FXML private Button btnCancelar;
    @FXML private Button btnElegir;

    private final CicloServicio servicio = new CicloServicio();
    private int idPreseleccion;

    /** El ciclo que ya estaba elegido en la pantalla que llama (0 = ninguno); se deja seleccionado. */
    void preseleccionar(int idCiclo) {
        this.idPreseleccion = idCiclo;
    }

    @FXML
    private void initialize() {
        tabla.columnaTexto("Ciclo", Ciclo::nombre);
        tabla.columnaEntero("Lotes activos", Ciclo::lotesActivos);
        tabla.columnaDecimal("Superficie (ha)", Ciclo::superficie, 2);
        tabla.filtrarCon(txtBuscar.textProperty(), Ciclo::nombre);
        tabla.setMensajeVacio("Cargando ciclos…");
        tabla.setAlActivar(this::devolver);
        lblConteo.textProperty().bind(Bindings.createStringBinding(
                () -> tabla.filasVisibles().get() + (tabla.filasVisibles().get() == 1 ? " ciclo" : " ciclos"),
                tabla.filasVisibles()));
        btnElegir.disableProperty().bind(tabla.seleccionado().isNull());

        // Desde la búsqueda: Enter elige el primero visible; flecha abajo pasa a la tabla.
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

        TareaFX.ejecutar(servicio::listar, lista -> {
            tabla.setDatos(lista);
            tabla.setMensajeVacio(lista.isEmpty() ? "No hay ciclos registrados" : "Ningún ciclo coincide con la búsqueda");
            if (idPreseleccion != 0 && tabla.seleccionar(c -> c.id() == idPreseleccion)) {
                Platform.runLater(tabla::requestFocus);
            } else {
                Platform.runLater(txtBuscar::requestFocus);
            }
        }, error -> {
            tabla.setMensajeVacio("No se pudieron cargar los ciclos");
            DialogosFX.fallo(tabla, "cargar los ciclos", error);
        });
    }

    @FXML
    private void elegir() {
        Ciclo c = tabla.seleccionado().get();
        if (c != null) {
            devolver(c);
        }
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(tabla);
    }

    private void devolver(Ciclo c) {
        VentanaFX.de(tabla).ifPresent(v -> v.cerrarCon(c));
    }
}
