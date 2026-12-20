package mx.sicra.fx.actividades;

import java.util.Comparator;
import java.util.List;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import mx.sicra.core.actividades.Actividad;
import mx.sicra.core.actividades.AlcanceActividades;
import mx.sicra.core.actividades.Categoria;
import mx.sicra.core.actividades.ConsultaActividades;
import mx.sicra.core.actividades.SeleccionActividadesServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.SelectorFX;

/**
 * Selector de una actividad (eventos, gastos distribuibles, maquinaria, informes): combo de categoría (solo las
 * que admite la pantalla, recuerda la última), búsqueda, usos y último uso; «Nueva…» da de alta y la deja
 * elegida. En informes aparecen también las de baja, atenuadas. Lo abre {@link SelectorActividadesFX}.
 */
public class SelectorActividadesControlador {

    @FXML private Label lblTitulo;
    @FXML private SelectorFX<Actividad> selector;
    @FXML private Button btnNueva;
    @FXML private Button btnElegir;

    private final SeleccionActividadesServicio servicio = new SeleccionActividadesServicio();
    private AlcanceActividades alcance;
    private String pantalla;
    private int idUsuario;
    private ConsultaActividades consulta;

    /** Llamar justo después de cargar el FXML. */
    void configurar(AlcanceActividades alcance, String pantalla, int idUsuario, int idActual) {
        this.alcance = alcance;
        this.pantalla = pantalla;
        this.idUsuario = idUsuario;
        lblTitulo.setText(alcance.soloDistribuibles() ? "Seleccione la actividad (solo gastos distribuibles)"
                : "Seleccione la actividad");
        btnNueva.setVisible(alcance.permiteAlta());
        btnNueva.setManaged(alcance.permiteAlta());
        btnNueva.setDisable(true);   // hasta tener la lista (para avisar de repetidos)
        cargar(idActual);
    }

    @FXML
    private void initialize() {
        selector.configurar(a -> a.id() + " " + a.nombre() + " " + a.categoria() + " " + a.datos().descripcion(),
                "actividad", "actividades", true);
        selector.campoBuscar().setPromptText("Buscar actividad, categoría o ID…  (Enter elige la primera)");
        selector.setEtiquetas(a -> a.activo() ? null : "de baja");
        var t = selector.tabla();
        selector.columnaConEstado("Actividad", Actividad::nombre).setPrefWidth(330);
        t.columnaTexto("Categoría", Actividad::categoria).setPrefWidth(230);
        t.columnaEntero("Usos", Actividad::usos).setPrefWidth(75);
        var ult = t.columnaTexto("Último uso", a -> a.ultimoUso() == null ? "" : CategoriasModelo.FECHA.format(a.ultimoUso()));
        ult.setComparator(Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5) + s.substring(0, 2)));
        ult.setPrefWidth(105);
        t.setFilaAtenuada(a -> !a.activo());
        t.setAlActivar(this::devolver);
        t.setMensajeVacio("Cargando actividades…");
        btnElegir.disableProperty().bind(t.seleccionado().isNull());

        selector.campoBuscar().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && !t.getItems().isEmpty()) {
                devolver(t.getItems().get(0));
                e.consume();
            }
        });
    }

    private void cargar(int idSeleccionar) {
        AlcanceActividades a = alcance;
        TareaFX.ejecutar(() -> servicio.consultar(a), q -> {
            consulta = q;
            ponerFiltro(q);
            selector.setDatos(q.actividades());
            selector.tabla().setMensajeVacio(q.actividades().isEmpty()
                    ? (alcance.soloDistribuibles() ? "No hay actividades de categorías distribuibles" : "No hay actividades activas")
                            + (alcance.permiteAlta() ? ": registre una con «Nueva…»" : "")
                    : "Ninguna actividad coincide con la búsqueda");
            btnNueva.setDisable(q.paraAlta().isEmpty());
            if (idSeleccionar != 0 && selector.tabla().seleccionar(x -> x.id() == idSeleccionar)) {
                Platform.runLater(selector.tabla()::requestFocus);
            } else {
                Platform.runLater(selector.campoBuscar()::requestFocus);
            }
        }, error -> {
            selector.tabla().setMensajeVacio("No se pudieron cargar las actividades");
            DialogosFX.fallo(selector, "cargar las actividades", error);
        });
    }

    private void ponerFiltro(ConsultaActividades q) {
        List<String> cats = q.categorias().stream().map(Categoria::nombre).toList();
        if (cats.size() <= 1) {
            return;   // una sola categoría: el combo no aporta
        }
        selector.setFiltro("Todas las categorías", cats, (c, act) -> c.equals(act.categoria()));
        String ultima = RecuerdoCategoriaActividad.ultima(pantalla, idUsuario);
        if (!ultima.isEmpty()) {
            selector.elegirFiltro(o -> o.toString().equals(ultima));
        }
        selector.valorFiltro().addListener((o, x, b) -> RecuerdoCategoriaActividad.guardar(pantalla, idUsuario,
                selector.filtroEnTodos() ? "" : String.valueOf(b)));
    }

    @FXML
    private void nueva() {
        if (consulta == null) {
            return;
        }
        FormularioActividad f = new FormularioActividad();
        f.categorias().setAll(consulta.paraAlta());
        f.existentes().setAll(consulta.actividades());
        FormularioActividadFX vista = new FormularioActividadFX();
        vista.enlazar(f);
        // Propone la categoría del filtro si admite alta; si solo hay una, esa.
        Categoria propuesta = consulta.paraAlta().size() == 1 ? consulta.paraAlta().get(0)
                : selector.filtroEnTodos() ? null : consulta.paraAlta().stream()
                        .filter(c -> c.nombre().equals(String.valueOf(selector.valorFiltro().get()))).findFirst().orElse(null);
        f.cargar(null, propuesta);
        if (!selector.campoBuscar().getText().isBlank()) {
            f.nombreProperty().set(selector.campoBuscar().getText());   // lo buscado se propone como nombre
        }
        DialogosFX.formulario(selector, "Nueva actividad", vista, "Registrar y elegir",
                f.cambiadoProperty().and(f.mensajeProperty().isEmpty()), () -> {
                    var datos = f.datos().orElseThrow();
                    AlcanceActividades a = alcance;
                    TareaFX.ejecutar(() -> servicio.crear(a, datos), this::devolver,
                            error -> DialogosFX.fallo(selector, "registrar la actividad", error));
                });
        Platform.runLater(vista.campoNombre()::requestFocus);
    }

    @FXML
    private void elegir() {
        Actividad a = selector.tabla().seleccionado().get();
        if (a != null) {
            devolver(a);
        }
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(selector);
    }

    private void devolver(Actividad a) {
        VentanaFX.de(selector).ifPresent(w -> w.cerrarCon(a));
    }

}
