package mx.sicra.fx.tiposplanta;

import java.util.List;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import mx.sicra.core.cultivos.CatalogoCultivos;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.tiposplanta.TipoPlanta;
import mx.sicra.core.tiposplanta.TipoPlantaServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Selector de tipo de planta (material de siembra) para una melga: muestra los del cultivo del lote (o todos si
 * no se conoce), preselecciona el actual y permite dar de alta uno nuevo con el {@link FormularioTipoPlanta} del
 * catálogo, que queda elegido. Devuelve la elección con {@link VentanaFX#cerrarCon(Object)}; lo abre
 * {@link SelectorTipoPlantaFX}.
 */
public class SelectorTipoPlantaControlador {

    @FXML private Label lblTitulo;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<TipoPlanta> tabla;
    @FXML private Button btnNuevo;
    @FXML private Button btnElegir;

    private final TipoPlantaServicio servicio = new TipoPlantaServicio();
    private final CatalogoCultivos catalogoCultivos = new CatalogoCultivos();
    private int idCultivo;
    private List<Cultivo> cultivos = List.of();
    private List<TipoPlanta> todos = List.of();

    /** Llamar justo después de cargar el FXML. {@code idCultivo} ≤ 0 = todos los materiales. */
    void configurar(int idCultivo, String nombreCultivo, int idActual) {
        this.idCultivo = idCultivo;
        lblTitulo.setText(idCultivo > 0 && nombreCultivo != null
                ? "Seleccione el material de siembra de " + nombreCultivo : "Seleccione el material de siembra");
        if (idCultivo <= 0) {
            var columna = tabla.columnaTexto("Cultivo", TipoPlanta::cultivo);   // la agrega al final…
            tabla.getColumns().remove(columna);
            tabla.getColumns().add(1, columna);                                 // …y va después del material
        }
        cargar(idActual);
    }

    @FXML
    private void initialize() {
        tabla.columnaTexto("Material de siembra", TipoPlanta::nombre).setPrefWidth(220);
        tabla.columnaDecimal("Peso medio (g)", TipoPlanta::pesoMedio, 2).setPrefWidth(110);
        tabla.columnaEntero("Melgas", TipoPlanta::melgas);
        tabla.filtrarCon(txtBuscar.textProperty(), TipoPlanta::nombre);
        tabla.setMensajeVacio("Cargando tipos de planta…");
        tabla.setAlActivar(this::devolver);
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " material" : " materiales");
        }, tabla.filasVisibles()));
        btnElegir.disableProperty().bind(tabla.seleccionado().isNull());
        btnNuevo.setDisable(true);   // hasta tener los cultivos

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
        TareaFX.ejecutar(() -> {
            List<Cultivo> c = catalogoCultivos.activos().stream().filter(Cultivo::requiereTipoPlanta).toList();
            return new Object[]{c, servicio.listar(idCultivo > 0 ? idCultivo : null)};
        }, r -> {
            @SuppressWarnings("unchecked") List<Cultivo> c = (List<Cultivo>) r[0];
            @SuppressWarnings("unchecked") List<TipoPlanta> t = (List<TipoPlanta>) r[1];
            cultivos = c;
            todos = t;
            tabla.setDatos(t);
            tabla.setMensajeVacio(t.isEmpty() ? "No hay material de siembra de este cultivo: registre uno con «Nuevo…»"
                    : "Ningún material coincide con la búsqueda");
            // «Nuevo…» solo si hay dónde registrarlo: el cultivo del lote debe usar tipo de planta.
            btnNuevo.setDisable(cultivos.isEmpty() || (idCultivo > 0 && delLote() == null));
            if (idSeleccionar != 0 && tabla.seleccionar(x -> x.id() == idSeleccionar)) {
                Platform.runLater(tabla::requestFocus);
            } else {
                Platform.runLater(txtBuscar::requestFocus);
            }
        }, error -> {
            tabla.setMensajeVacio("No se pudieron cargar los tipos de planta");
            DialogosFX.fallo(tabla, "cargar los tipos de planta", error);
        });
    }

    private Cultivo delLote() {
        return cultivos.stream().filter(c -> c.id() == idCultivo).findFirst().orElse(null);
    }

    @FXML
    private void nuevo() {
        FormularioTipoPlanta f = new FormularioTipoPlanta();
        f.catalogo().setAll(cultivos);
        f.existentes().setAll(todos);
        Cultivo delLote = delLote();
        FormularioTipoPlantaFX vista = new FormularioTipoPlantaFX();
        vista.comboCultivo().setCultivos(cultivos);
        vista.enlazar(f);
        f.cargar(null, delLote);
        f.cultivoBloqueadoProperty().set(delLote != null);   // el material es del cultivo del lote
        if (delLote != null) {
            vista.setMotivoCultivoFijo("Es el cultivo del lote.");
        }
        // Si se escribió algo en la búsqueda, se propone como nombre.
        if (!txtBuscar.getText().isBlank()) {
            f.nombreProperty().set(txtBuscar.getText());
        }
        DialogosFX.formulario(tabla, "Nuevo material de siembra" + (delLote != null ? " de " + delLote.nombre() : ""),
                vista, "Registrar y elegir", f.cambiadoProperty().and(f.mensajeProperty().isEmpty()), () -> {
                    var datos = f.datos().orElseThrow();
                    TareaFX.ejecutar(() -> servicio.crear(datos), this::devolver,
                            error -> DialogosFX.fallo(tabla, "registrar el tipo de planta", error));
                });
        Platform.runLater(vista.campoNombre()::requestFocus);
    }

    @FXML
    private void elegir() {
        TipoPlanta t = tabla.seleccionado().get();
        if (t != null) {
            devolver(t);
        }
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(tabla);
    }

    private void devolver(TipoPlanta t) {
        VentanaFX.de(tabla).ifPresent(w -> w.cerrarCon(t));
    }
}
