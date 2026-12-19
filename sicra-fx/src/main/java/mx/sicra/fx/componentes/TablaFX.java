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

    public TablaFX() {
        SortedList<T> ordenados = new SortedList<>(filtrados);
        ordenados.comparatorProperty().bind(comparatorProperty());
        setItems(ordenados);
        getStyleClass().addAll("tabla-sicra", "striped");   // striped = fila alterna (zebra)
        setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        setPlaceholder(vacio);
        setRowFactory(t -> {
            TableRow<T> fila = new TableRow<>();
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

    /** Filtra con lo que se escriba en {@code texto} (contiene, sin mayúsculas ni acentos). */
    public void filtrarCon(ObservableValue<String> texto, Function<T, String> enQueBuscar) {
        filtrados.predicateProperty().bind(Bindings.createObjectBinding(() -> {
            String buscado = Textos.normalizar(texto.getValue());
            if (buscado.isEmpty()) {
                return x -> true;
            }
            return (Predicate<T>) x -> Textos.normalizar(enQueBuscar.apply(x)).contains(buscado);
        }, texto));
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
                scrollTo(Math.max(0, i - 2));   // deja un par de filas de contexto arriba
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
