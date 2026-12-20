package mx.sicra.fx.insumos;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.HBox;
import mx.sicra.core.insumos.Almacen;
import mx.sicra.core.insumos.ConsultaInsumos;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.insumos.InsumosSeleccionServicio;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.SeleccionMultiple;
import mx.sicra.fx.componentes.SelectorFX;

/**
 * Selector de insumos (eventos, gastos, aplicaciones, almacén, protocolos, informes): categoría (solo las que
 * admite la pantalla), almacén, búsqueda; casillas o uno solo; «ya agregado» y «sin precio» etiquetados.
 * Devuelve la lista elegida con {@link VentanaFX#cerrarCon(Object)}; lo abre {@link SelectorInsumosFX}.
 */
public class SelectorInsumosControlador {

    @FXML private HBox barraAlmacen;
    @FXML private ComboBox<Almacen> cmbAlmacen;
    @FXML private SelectorFX<InsumoElegible> selector;
    @FXML private Label lblAviso;
    @FXML private Label lblResumen;
    @FXML private Button btnElegir;

    static final Almacen GLOBAL = new Almacen(0, "Global (todos los almacenes)");

    private final InsumosSeleccionServicio servicio = new InsumosSeleccionServicio();
    private OpcionesSelectorInsumos op;
    private ConsultaInsumos consulta;
    private SeleccionMultiple<InsumoElegible> seleccion;
    private List<InsumoElegible> todos = List.of();
    private boolean filtroPuesto;

    /** Llamar justo después de cargar el FXML. */
    void configurar(OpcionesSelectorInsumos opciones) {
        this.op = opciones;
        consulta = new ConsultaInsumos(op.categorias(), op.conAlmacenes() ? op.idEmpresa() : 0,
                op.conAlmacenes() ? op.idAlmacen() : 0, op.soloConExistencia());
        selector.configurar(i -> i.id() + " " + i.nombre() + " " + i.marca() + " " + i.categoria(), "insumo", "insumos", false);
        if (op.varios()) {
            seleccion = selector.multiple(InsumoElegible::id, "ya agregado");
            btnElegir.disableProperty().bind(seleccion.cantidadProperty().isEqualTo(0));
            selector.campoBuscar().setPromptText("Buscar insumo, marca o ID…  (Espacio o doble clic marca)");
        } else {
            selector.tabla().setAlActivar(this::elegirUno);
            selector.tabla().setFilaAtenuada(i -> !InsumosSeleccionServicio.elegible(i, op.requierePrecio()));
            btnElegir.disableProperty().bind(Bindings.createBooleanBinding(() -> {
                InsumoElegible i = selector.tabla().seleccionado().get();
                return i == null || !InsumosSeleccionServicio.elegible(i, op.requierePrecio());
            }, selector.tabla().seleccionado()));
            selector.campoBuscar().setPromptText("Buscar insumo, marca o ID…  (doble clic o Enter elige)");
        }
        selector.setEtiquetas(i -> !InsumosSeleccionServicio.elegible(i, op.requierePrecio()) ? "sin precio"
                : op.yaAgregados().contains(i.id()) ? "ya agregado" : null);
        columnas();
        lblAviso.managedProperty().bind(lblAviso.textProperty().isNotEmpty());
        lblAviso.visibleProperty().bind(lblAviso.managedProperty());
        selector.tabla().setMensajeVacio("Cargando insumos…");

        barraAlmacen.setVisible(op.conAlmacenes());
        barraAlmacen.setManaged(op.conAlmacenes());
        if (op.conAlmacenes()) {
            TareaFX.ejecutar(() -> servicio.almacenes(op.idEmpresa()), lista -> {
                List<Almacen> items = new ArrayList<>();
                if (!op.almacenBloqueado()) {
                    items.add(GLOBAL);
                }
                lista.stream().filter(a -> !op.almacenBloqueado() || a.id() == op.idAlmacen()).forEach(items::add);
                cmbAlmacen.getItems().setAll(items);
                cmbAlmacen.setValue(items.stream().filter(a -> a.id() == op.idAlmacen()).findFirst()
                        .orElse(items.isEmpty() ? null : items.get(0)));
                cmbAlmacen.setDisable(op.almacenBloqueado());
                cmbAlmacen.valueProperty().addListener((o, a, b) -> {
                    if (b != null && b.id() != consulta.idAlmacen()) {
                        consulta = consulta.conAlmacen(b.id());
                        cargar();
                    }
                });
            }, error -> DialogosFX.fallo(selector, "cargar los almacenes", error));
        }
        cargar();
    }

    private void columnas() {
        var t = selector.tabla();
        var id = t.columnaTexto("ID", i -> String.valueOf(i.id()));
        id.setComparator(Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(60);
        id.setMaxWidth(80);
        selector.columnaConEstado("Insumo", InsumoElegible::nombre).setPrefWidth(320);
        t.columnaTexto("Categoría", InsumoElegible::categoria).setPrefWidth(160);
        t.columnaTexto("Marca", InsumoElegible::marca).setPrefWidth(130);
        NumberFormat num = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
        num.setMinimumFractionDigits(2);
        num.setMaximumFractionDigits(2);
        TableColumn<InsumoElegible, InsumoElegible> ex = new TableColumn<>("Existencia");
        ex.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(f.getValue()));
        ex.setComparator(Comparator.comparingDouble(InsumoElegible::existencia));
        ex.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(InsumoElegible i, boolean vacia) {
                super.updateItem(i, vacia);
                getStyleClass().remove("mensaje-error");
                if (vacia || i == null) {
                    setText(null);
                    return;
                }
                if (!InsumosSeleccionServicio.inventariable(i.categoria())) {
                    setText("—");
                    return;
                }
                setText(num.format(i.existencia()) + (i.unidad().isEmpty() ? "" : " " + i.unidad()));
                if (i.existencia() <= 0) {
                    getStyleClass().add("mensaje-error");
                }
            }
        });
        ex.getStyleClass().add("alinear-derecha");
        ex.setPrefWidth(135);
        ex.setMinWidth(110);
        t.getColumns().add(ex);
        NumberFormat dinero = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"));
        dinero.setMinimumFractionDigits(2);
        dinero.setMaximumFractionDigits(2);
        var precio = t.columnaTexto("Último precio", i -> i.precio() == null ? "—" : dinero.format(i.precio()));
        precio.setComparator(Comparator.comparingDouble(s -> {
            try {
                return dinero.parse(s).doubleValue();
            } catch (Exception e) {
                return -1;
            }
        }));
        precio.getStyleClass().add("alinear-derecha");
        precio.setPrefWidth(115);
    }

    private void cargar() {
        ConsultaInsumos q = consulta;
        TareaFX.ejecutar(() -> servicio.listar(q), lista -> {
            todos = lista;
            if (seleccion != null && op.requierePrecio()) {
                seleccion.setBloqueados(lista.stream().filter(i -> !i.tienePrecio()).map(InsumoElegible::id)
                        .collect(Collectors.toSet()));
            } else if (seleccion != null) {
                seleccion.setBloqueados(Set.of());
            }
            if (!filtroPuesto) {
                ponerFiltro(lista);
            }
            selector.setDatos(lista);
            selector.tabla().setMensajeVacio(lista.isEmpty() ? (op.soloConExistencia()
                    ? "No hay insumos con existencia en este almacén" : "No hay insumos activos de estas categorías")
                    : "Ningún insumo coincide con la búsqueda");
            long sinPrecio = lista.stream().filter(i -> !i.tienePrecio()).count();
            lblAviso.setText(op.requierePrecio() && sinPrecio > 0 ? sinPrecio + (sinPrecio == 1
                    ? " insumo no tiene precio y no se puede elegir" : " insumos no tienen precio y no se pueden elegir")
                    + ": regístrelo en Precios de insumos." : "");
            Platform.runLater(selector.campoBuscar()::requestFocus);
        }, error -> {
            selector.tabla().setMensajeVacio("No se pudieron cargar los insumos");
            DialogosFX.fallo(selector, "cargar los insumos", error);
        });
    }

    private void ponerFiltro(List<InsumoElegible> lista) {
        filtroPuesto = true;
        List<String> cats = InsumosSeleccionServicio.categoriasPresentes(lista);
        if (cats.size() <= 1) {
            return;   // una sola categoría (p. ej. SERVICIOS): el combo no aporta
        }
        selector.setFiltro("Todas las categorías", cats, (c, i) -> c.equals(i.categoria()));
        String ultima = RecuerdoCategoria.ultima(op.pantalla(), op.idUsuario());
        if (!ultima.isEmpty()) {
            selector.elegirFiltro(o -> o.toString().equals(ultima));
        }
        selector.valorFiltro().addListener((o, a, b) -> RecuerdoCategoria.guardar(op.pantalla(), op.idUsuario(),
                selector.filtroEnTodos() ? "" : String.valueOf(b)));
    }

    private void elegirUno(InsumoElegible i) {
        if (i == null || !InsumosSeleccionServicio.elegible(i, op.requierePrecio())) {
            return;
        }
        devolver(List.of(i));
    }

    @FXML
    private void elegir() {
        if (seleccion == null) {
            elegirUno(selector.tabla().seleccionado().get());
            return;
        }
        try {
            devolver(InsumosSeleccionServicio.seleccion(seleccion.marcadas(todos), op.requierePrecio()));
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(selector, "Seleccionar insumos", e.getMessage());
        }
    }

    private void devolver(List<InsumoElegible> l) {
        VentanaFX.de(selector).ifPresent(w -> w.cerrarCon(List.copyOf(l)));
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(selector);
    }
}
