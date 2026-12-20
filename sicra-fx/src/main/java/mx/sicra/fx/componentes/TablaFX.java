package mx.sicra.fx.componentes;

import java.text.DecimalFormat;
import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.IntegerBinding;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.value.ObservableValue;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;

/**
 * Tabla de SiCRA-FX (base del equivalente a GestorTablaAvanzado): columnas declarativas, búsqueda sin
 * distinguir mayúsculas ni acentos, orden por columna sobre los datos filtrados, mensaje cuando no hay
 * datos y "activar" con doble clic o Enter. Se declara en FXML como {@code <TablaFX fx:id="tabla"/>}.
 *
 * <pre>
 * tabla.columnaTexto("Ciclo", Ciclo::nombre);
 * tabla.columnaEntero("Lotes", Ciclo::lotes);
 * tabla.columnaDecimal("Superficie (ha)", Ciclo::superficie, 2);
 * tabla.filtrarCon(txtBuscar.textProperty(), Ciclo::nombre);
 * tabla.setDatos(ciclos);
 * </pre>
 */
public class TablaFX<T> extends TableView<T> {

    private final ObservableList<T> datos = FXCollections.observableArrayList();
    private final FilteredList<T> filtrados = new FilteredList<>(datos);
    private final Label vacio = new Label("Sin datos");
    private Consumer<T> alActivar;
    /** Búsqueda por texto y condición extra (p. ej. un filtro por grupo): se combinan. */
    private final javafx.beans.property.ObjectProperty<Predicate<T>> porTexto =
            new javafx.beans.property.SimpleObjectProperty<>(x -> true);
    private final javafx.beans.property.ObjectProperty<Predicate<T>> porCondicion =
            new javafx.beans.property.SimpleObjectProperty<>(x -> true);
    /** Filas que se muestran atenuadas (p. ej. «ya agregada»); {@code null} = ninguna. */
    private Predicate<T> atenuada;
    private static final javafx.css.PseudoClass ATENUADA = javafx.css.PseudoClass.getPseudoClass("atenuada");

    public TablaFX() {
        SortedList<T> ordenados = new SortedList<>(filtrados);
        ordenados.comparatorProperty().bind(comparatorProperty());
        setItems(ordenados);
        filtrados.predicateProperty().bind(Bindings.createObjectBinding(
                () -> porTexto.get().and(porCondicion.get()), porTexto, porCondicion));
        getStyleClass().addAll("tabla-sicra", "striped");   // striped = fila alterna (zebra)
        setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        setPlaceholder(vacio);
        setRowFactory(t -> {
            TableRow<T> fila = new TableRow<>() {
                @Override
                protected void updateItem(T item, boolean vacia) {
                    super.updateItem(item, vacia);
                    pseudoClassStateChanged(ATENUADA, !vacia && item != null && atenuada != null && atenuada.test(item));
                }
            };
            fila.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !fila.isEmpty()
                        && alActivar != null) {
                    alActivar.accept(fila.getItem());
                }
            });
            return fila;
        });
        setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && alActivar != null && getSelectionModel().getSelectedItem() != null) {
                alActivar.accept(getSelectionModel().getSelectedItem());
                e.consume();
            }
        });
    }

    // ------------------------------------------------------------------ columnas

    public TableColumn<T, String> columnaTexto(String titulo, Function<T, String> valor) {
        TableColumn<T, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(valor.apply(f.getValue())));
        getColumns().add(c);
        return c;
    }

    /** Entero alineado a la derecha, con separador de miles. */
    public TableColumn<T, Number> columnaEntero(String titulo, Function<T, ? extends Number> valor) {
        return columnaNumero(titulo, valor, 0);
    }

    /** Decimal alineado a la derecha con {@code decimales} decimales fijos (SiCRA: 2). Ordena por el valor. */
    public TableColumn<T, Number> columnaDecimal(String titulo, Function<T, ? extends Number> valor, int decimales) {
        return columnaNumero(titulo, valor, decimales);
    }

    private TableColumn<T, Number> columnaNumero(String titulo, Function<T, ? extends Number> valor, int decimales) {
        TableColumn<T, Number> c = new TableColumn<>(titulo);
        c.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(valor.apply(f.getValue())));
        c.setComparator((a, b) -> Double.compare(a == null ? 0 : a.doubleValue(), b == null ? 0 : b.doubleValue()));
        DecimalFormat formato = Textos.formatoNumero(decimales);
        c.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Number n, boolean vacia) {
                super.updateItem(n, vacia);
                setText(vacia || n == null ? null : formato.format(n));
            }
        });
        c.getStyleClass().add("alinear-derecha");
        getColumns().add(c);
        return c;
    }

    // ------------------------------------------------------------------ datos y búsqueda

    /** Reemplaza los datos (conserva el filtro y el orden elegidos). */
    public void setDatos(Collection<? extends T> nuevos) {
        datos.setAll(nuevos);
    }

    public ObservableList<T> getDatos() {
        return datos;
    }

    /** Filtra con lo que se escriba en {@code texto}: todas sus palabras, en cualquier orden, sin mayúsculas ni acentos. */
    public void filtrarCon(ObservableValue<String> texto, Function<T, String> enQueBuscar) {
        porTexto.bind(Bindings.createObjectBinding(() -> {
            String buscado = texto.getValue();
            if (Textos.normalizar(buscado).isEmpty()) {
                return x -> true;
            }
            return (Predicate<T>) x -> Textos.coincide(enQueBuscar.apply(x), buscado);
        }, texto));
    }

    /** Condición extra que se combina con la búsqueda (p. ej. el grupo elegido en un combo). */
    public void filtrarTambien(javafx.beans.value.ObservableValue<Predicate<T>> condicion) {
        porCondicion.bind(Bindings.createObjectBinding(
                () -> condicion.getValue() == null ? x -> true : condicion.getValue(), condicion));
    }

    /** Filas atenuadas (pseudoclase {@code :atenuada}), p. ej. las que ya no se pueden elegir. */
    public void setFilaAtenuada(Predicate<T> cuales) {
        this.atenuada = cuales;
        refresh();
    }

    /** Cuántas filas se ven (tras el filtro), para un rótulo "11 ciclos". */
    public IntegerBinding filasVisibles() {
        return filasVisibles;   // UNA sola instancia: un binding nuevo por llamada dejaría de avisar cambios
    }

    private final IntegerBinding filasVisibles = Bindings.size(filtrados);

    // ------------------------------------------------------------------ selección

    public ReadOnlyObjectProperty<T> seleccionado() {
        return getSelectionModel().selectedItemProperty();
    }

    /** Selecciona (y hace visible) la primera fila que cumpla; {@code false} si no hay ninguna. */
    public boolean seleccionar(Predicate<T> cual) {
        for (int i = 0; i < getItems().size(); i++) {
            if (cual.test(getItems().get(i))) {
                getSelectionModel().clearAndSelect(i);
                int arriba = Math.max(0, i - 2);   // deja un par de filas de contexto arriba
                scrollTo(arriba);
                // Recién cargada, la tabla aún no tiene tamaño y el desplazamiento se pierde: se repite tras el
                // primer acomodo.
                javafx.application.Platform.runLater(() -> scrollTo(arriba));
                getFocusModel().focus(i);
                return true;
            }
        }
        return false;
    }

    /** Doble clic o Enter sobre una fila. */
    public void setAlActivar(Consumer<T> accion) {
        this.alActivar = accion;
    }

    public void setMensajeVacio(String mensaje) {
        vacio.setText(mensaje);
    }

    public String getMensajeVacio() {
        return vacio.getText();
    }
}
