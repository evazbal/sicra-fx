package mx.sicra.fx.variedades;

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
import mx.sicra.core.variedades.Variedad;
import mx.sicra.core.variedades.VariedadServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Selector de variedad para un lote: muestra las del cultivo del lote (o todas si no se conoce), preselecciona
 * la actual y permite dar de alta una nueva con el {@link FormularioVariedad} del catálogo, que queda elegida.
 * Devuelve la elección con {@link VentanaFX#cerrarCon(Object)}; lo abre {@link SelectorVariedadFX}.
 */
public class SelectorVariedadControlador {

    @FXML private Label lblTitulo;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Variedad> tabla;
    @FXML private Button btnNueva;
    @FXML private Button btnElegir;

    private final VariedadServicio servicio = new VariedadServicio();
    private final CatalogoCultivos catalogoCultivos = new CatalogoCultivos();
    private int idCultivo;
    private String nombreCultivo;
    private int idPreseleccion;
    private List<Cultivo> cultivos = List.of();
    private List<Variedad> todas = List.of();

    /** Llamar justo después de cargar el FXML. {@code idCultivo} ≤ 0 = todas las variedades. */
    void configurar(int idCultivo, String nombreCultivo, int idActual) {
        this.idCultivo = idCultivo;
        this.nombreCultivo = nombreCultivo;
        this.idPreseleccion = idActual;
        lblTitulo.setText(idCultivo > 0 && nombreCultivo != null
                ? "Seleccione la variedad de " + nombreCultivo : "Seleccione la variedad");
        if (idCultivo <= 0) {
            var columna = tabla.columnaTexto("Cultivo", Variedad::cultivo);   // la agrega al final…
            tabla.getColumns().remove(columna);
            tabla.getColumns().add(1, columna);                              // …y va después de Variedad
        }
        cargar(idPreseleccion);
    }

    @FXML
    private void initialize() {
        tabla.columnaTexto("Variedad", Variedad::nombre).setPrefWidth(200);
        tabla.columnaTexto("Tipo", v -> v.tipo().etiqueta());
        tabla.columnaEntero("Días", Variedad::diasAMadurez);
        tabla.columnaEntero("Melgas", Variedad::melgas);
        tabla.filtrarCon(txtBuscar.textProperty(), Variedad::nombre);
        tabla.setMensajeVacio("Cargando variedades…");
        tabla.setAlActivar(this::devolver);
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " variedad" : " variedades");
        }, tabla.filasVisibles()));
        btnElegir.disableProperty().bind(tabla.seleccionado().isNull());
        btnNueva.setDisable(true);   // hasta tener los cultivos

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
            List<Cultivo> c = catalogoCultivos.activos();
            return new Object[]{c, servicio.listar(idCultivo > 0 ? idCultivo : null)};
        }, r -> {
            @SuppressWarnings("unchecked") List<Cultivo> c = (List<Cultivo>) r[0];
            @SuppressWarnings("unchecked") List<Variedad> v = (List<Variedad>) r[1];
            cultivos = c;
            todas = v;
            tabla.setDatos(v);
            tabla.setMensajeVacio(v.isEmpty() ? "No hay variedades de este cultivo: registre una con «Nueva…»"
                    : "Ninguna variedad coincide con la búsqueda");
            btnNueva.setDisable(false);
            if (idSeleccionar != 0 && tabla.seleccionar(x -> x.id() == idSeleccionar)) {
                Platform.runLater(tabla::requestFocus);
            } else {
                Platform.runLater(txtBuscar::requestFocus);
            }
        }, error -> {
            tabla.setMensajeVacio("No se pudieron cargar las variedades");
            DialogosFX.fallo(tabla, "cargar las variedades", error);
        });
    }

    @FXML
    private void nueva() {
        FormularioVariedad f = new FormularioVariedad();
        f.catalogo().setAll(cultivos);
        f.existentes().setAll(todas);
        Cultivo delLote = cultivos.stream().filter(c -> c.id() == idCultivo).findFirst().orElse(null);
        FormularioVariedadFX vista = new FormularioVariedadFX();
        vista.comboCultivo().setCultivos(cultivos);
        vista.enlazar(f);
        f.cargar(null, delLote);
        f.cultivoBloqueadoProperty().set(delLote != null);   // la variedad es del cultivo del lote
        if (delLote != null) {
            vista.setMotivoCultivoFijo("Es el cultivo del lote.");
        }
        // Si se escribió algo en la búsqueda, se propone como nombre.
        if (!txtBuscar.getText().isBlank()) {
            f.nombreProperty().set(txtBuscar.getText());
        }
        DialogosFX.formulario(tabla, "Nueva variedad" + (delLote != null ? " de " + delLote.nombre() : ""), vista,
                "Registrar y elegir", f.cambiadoProperty().and(f.mensajeProperty().isEmpty()), () -> {
                    var datos = f.datos().orElseThrow();
                    TareaFX.ejecutar(() -> servicio.crear(datos), this::devolver,
                            error -> DialogosFX.fallo(tabla, "registrar la variedad", error));
                });
        Platform.runLater(vista.campoNombre()::requestFocus);
    }

    @FXML
    private void elegir() {
        Variedad v = tabla.seleccionado().get();
        if (v != null) {
            devolver(v);
        }
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(tabla);
    }

    private void devolver(Variedad v) {
        VentanaFX.de(tabla).ifPresent(w -> w.cerrarCon(v));
    }

    /** Nombre del cultivo del lote (para pruebas). */
    String nombreCultivo() {
        return nombreCultivo;
    }
}
