package mx.sicra.fx.componentes;

import java.util.List;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import javafx.beans.binding.Bindings;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Selector genérico de SiCRA (reemplazo de los {@code Sel_*} de Swing): tabla ({@link TablaFX}) con búsqueda
 * (sin acentos), filtro opcional por combo, conteo y, en modo múltiple, casillas con «Marcar todos los
 * visibles» / «Desmarcar» y filas bloqueadas (atenuadas, p. ej. «ya agregada»). Las columnas se agregan con
 * {@link #tabla()}. En FXML: {@code <SelectorFX fx:id="selector"/>} y en el controlador {@link #configurar}.
 *
 * @param <T> lo que se elige; {@code id} lo identifica (las marcas se guardan por id)
 */
public class SelectorFX<T> extends VBox {

    private final ComboBox<Object> cmbFiltro = new ComboBox<>();
    private double anchoFiltro = 220;
    private final TextField txtBuscar = new TextField();
    private final Label lblConteo = new Label();
    private final TablaFX<T> tabla = new TablaFX<>();
    private final Button btnMarcar = new Button("Marcar todos los visibles", new FontIcon("mdi2c-checkbox-multiple-marked-outline"));
    private final Button btnDesmarcar = new Button("Desmarcar", new FontIcon("mdi2c-checkbox-multiple-blank-outline"));
    private final Label lblMarcados = new Label();
    private final HBox barraMarcas = new HBox(8);
    private final ObjectProperty<Predicate<T>> condicionFiltro = new SimpleObjectProperty<>(x -> true);

    private SeleccionMultiple<T> seleccion;
    private String nombreSingular = "registro";
    private String nombrePlural = "registros";
    private boolean femenino;
    private String etiquetaBloqueado = "ya agregado";
    private Predicate<T> conEtiqueta;
    private Function<T, String> etiquetas;

    public SelectorFX() {
        setSpacing(8);
        getStyleClass().add("selector-sicra");
        txtBuscar.setPromptText("Buscar…");
        cmbFiltro.setVisible(false);
        cmbFiltro.setManaged(false);
        lblConteo.getStyleClass().add("text-muted");
        HBox arriba = new HBox(8, cmbFiltro, txtBuscar, lblConteo);
        arriba.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);

        lblMarcados.getStyleClass().add("text-bold");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        barraMarcas.getChildren().addAll(btnMarcar, btnDesmarcar, hueco, lblMarcados);
        barraMarcas.setAlignment(Pos.CENTER_LEFT);
        barraMarcas.setVisible(false);
        barraMarcas.setManaged(false);

        VBox.setVgrow(tabla, Priority.ALWAYS);
        getChildren().addAll(arriba, tabla, barraMarcas);
        tabla.filtrarTambien(condicionFiltro);

        // Flecha abajo desde la búsqueda: a la tabla.
        txtBuscar.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && !tabla.getItems().isEmpty()) {
                tabla.requestFocus();
                if (tabla.getSelectionModel().isEmpty()) {
                    tabla.getSelectionModel().selectFirst();
                }
                e.consume();
            }
        });
    }

    /**
     * Prepara el selector.
     *
     * @param enQueBuscar texto donde busca lo que se escriba
     * @param singular    «persona» (para «1 persona», «12 personas seleccionadas»)
     * @param femenino    concordancia de «seleccionadas» / «ninguna»
     */
    public void configurar(Function<T, String> enQueBuscar, String singular, String plural, boolean femenino) {
        this.nombreSingular = singular;
        this.nombrePlural = plural;
        this.femenino = femenino;
        tabla.filtrarCon(txtBuscar.textProperty(), enQueBuscar);
        lblConteo.textProperty().bind(Bindings.createStringBinding(
                () -> contar(tabla.filasVisibles().get()), tabla.filasVisibles()));
    }

    /**
     * Modo MÚLTIPLE con casillas (primera columna). Doble clic, Enter o Espacio sobre una fila la marca o
     * desmarca. Llamar antes de agregar las columnas.
     *
     * @param etiquetaBloqueado lo que dice una fila bloqueada, p. ej. «ya agregada»
     */
    public SeleccionMultiple<T> multiple(ToIntFunction<T> id, String etiquetaBloqueado) {
        this.seleccion = new SeleccionMultiple<>(id);
        this.etiquetaBloqueado = etiquetaBloqueado;
        TableColumn<T, T> casilla = new TableColumn<>();
        casilla.setGraphic(new FontIcon("mdi2c-check"));
        casilla.setSortable(false);
        casilla.setReorderable(false);
        casilla.setPrefWidth(44);
        casilla.setMaxWidth(44);
        casilla.setMinWidth(44);
        casilla.setCellValueFactory(f -> new javafx.beans.property.ReadOnlyObjectWrapper<>(f.getValue()));
        casilla.setCellFactory(c -> new TableCell<>() {
            private final CheckBox cb = new CheckBox();
            {
                cb.setOnAction(e -> {
                    if (getItem() != null) {
                        seleccion.marcar(getItem(), cb.isSelected());
                    }
                });
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(T t, boolean vacia) {
                super.updateItem(t, vacia);
                if (vacia || t == null) {
                    setGraphic(null);
                } else {
                    cb.setSelected(seleccion.marcado(t));
                    cb.setDisable(seleccion.bloqueado(t));
                    setGraphic(cb);
                }
            }
        });
        tabla.getColumns().add(0, casilla);
        tabla.setFilaAtenuada(seleccion::bloqueado);
        tabla.setAlActivar(t -> {
            seleccion.alternar(t);
            tabla.refresh();
        });
        tabla.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.SPACE && tabla.getSelectionModel().getSelectedItem() != null) {
                seleccion.alternar(tabla.getSelectionModel().getSelectedItem());
                tabla.refresh();
                e.consume();
            }
        });
        seleccion.marcados().addListener((javafx.collections.SetChangeListener<Integer>) c -> tabla.refresh());
        seleccion.bloqueados().addListener((javafx.collections.SetChangeListener<Integer>) c -> tabla.refresh());

        btnMarcar.setOnAction(e -> seleccion.marcarTodos(List.copyOf(tabla.getItems())));
        btnDesmarcar.setOnAction(e -> seleccion.desmarcarTodos(List.copyOf(tabla.getItems())));
        btnDesmarcar.disableProperty().bind(seleccion.cantidadProperty().isEqualTo(0));
        lblMarcados.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = seleccion.cantidadProperty().get();
            String o = femenino ? "a" : "o";
            return n == 0 ? (femenino ? "Ninguna marcada" : "Ninguno marcado")
                    : n + " " + (n == 1 ? nombreSingular + " seleccionad" + o : nombrePlural + " seleccionad" + o + "s");
        }, seleccion.cantidadProperty()));
        barraMarcas.setVisible(true);
        barraMarcas.setManaged(true);
        return seleccion;
    }

    /**
     * Filtro por combo (p. ej. grupo de trabajo): la primera opción es «todos» ({@code null} en la condición).
     *
     * @param todos   texto de la opción que no filtra, p. ej. «Todos los grupos»
     * @param cumple  ¿la fila pertenece a la opción?
     */
    @SuppressWarnings("unchecked")
    public <F> void setFiltro(String todos, List<F> opciones, BiPredicate<F, T> cumple) {
        Object sinFiltro = new Object() {
            @Override
            public String toString() {
                return todos;
            }
        };
        // Se puede volver a llamar (p. ej. al recargar con otras opciones): primero se suelta la condición anterior,
        // que todavía compara contra el «todos» viejo.
        condicionFiltro.unbind();
        condicionFiltro.set(x -> true);
        cmbFiltro.getItems().setAll(sinFiltro);
        cmbFiltro.getItems().addAll(opciones);
        cmbFiltro.setValue(sinFiltro);
        cmbFiltro.setVisibleRowCount(14);
        cmbFiltro.setPrefWidth(anchoFiltro);
        condicionFiltro.bind(Bindings.createObjectBinding(() -> {
            Object o = cmbFiltro.getValue();
            if (o == null || o == sinFiltro || !opciones.contains(o)) {
                return x -> true;
            }
            F f = (F) o;
            return (Predicate<T>) x -> cumple.test(f, x);
        }, cmbFiltro.valueProperty()));
        cmbFiltro.setVisible(true);
        cmbFiltro.setManaged(true);
    }

    /** Elige la opción del filtro que cumpla (p. ej. al reabrir); si ninguna, «todos». */
    public void elegirFiltro(Predicate<Object> cual) {
        cmbFiltro.getItems().stream().skip(1).filter(cual).findFirst()
                .ifPresentOrElse(cmbFiltro::setValue, () -> cmbFiltro.getSelectionModel().selectFirst());
    }

    /** Columna de texto que agrega «(ya agregada)» a las bloqueadas (o a las de {@link #setConEtiqueta}). */
    public TableColumn<T, String> columnaConEstado(String titulo, Function<T, String> valor) {
        return tabla.columnaTexto(titulo, t -> {
            String v = valor.apply(t);
            if (etiquetas != null) {
                String e = etiquetas.apply(t);
                return e == null || e.isEmpty() ? v : v + "  (" + e + ")";
            }
            boolean etiqueta = conEtiqueta != null ? conEtiqueta.test(t) : seleccion != null && seleccion.bloqueado(t);
            return etiqueta ? v + "  (" + etiquetaBloqueado + ")" : v;
        });
    }

    /**
     * Filas que llevan la etiqueta (p. ej. «ya agregada») aunque SÍ se puedan marcar (un segundo turno con
     * otro salario). Sin llamarlo, la llevan solo las bloqueadas.
     */
    public void setConEtiqueta(Predicate<T> cuales) {
        this.conEtiqueta = cuales;
        tabla.refresh();
    }

    /**
     * Etiqueta propia por fila para {@link #columnaConEstado} (p. ej. «ya agregado», «sin precio»); {@code null}
     * o vacía = sin etiqueta. Reemplaza a {@link #setConEtiqueta}.
     */
    public void setEtiquetas(Function<T, String> etiquetas) {
        this.etiquetas = etiquetas;
        tabla.refresh();
    }

    /** La opción elegida en el filtro (la primera, «todos», es un objeto propio del selector). */
    /** Ancho preferido del combo de filtro (para opciones con texto largo). */
    public void setAnchoFiltro(double ancho) {
        anchoFiltro = ancho;
        cmbFiltro.setPrefWidth(ancho);
    }

    public javafx.beans.property.ObjectProperty<Object> valorFiltro() {
        return cmbFiltro.valueProperty();
    }

    /** ¿La opción elegida es «todos»? */
    public boolean filtroEnTodos() {
        return cmbFiltro.getSelectionModel().getSelectedIndex() <= 0;
    }

    public void setDatos(List<T> datos) {
        tabla.setDatos(datos);
    }

    public TablaFX<T> tabla() {
        return tabla;
    }

    public TextField campoBuscar() {
        return txtBuscar;
    }

    public SeleccionMultiple<T> seleccion() {
        return Objects.requireNonNull(seleccion, "SelectorFX: llame a multiple() primero");
    }

    private String contar(int n) {
        return n + " " + (n == 1 ? nombreSingular : nombrePlural);
    }
}
