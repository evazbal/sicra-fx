package mx.sicra.fx.componentes;

import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.beans.property.Property;
import javafx.collections.ObservableList;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextFormatter;

/**
 * Columna editable de {@link TablaFX} (PLAN «Diseño de la tabla editable»). La crea la tabla
 * ({@code columnaEditableDecimal(...)}, etc.) y se completa con llamadas encadenadas:
 *
 * <pre>
 * tabla.columnaEditableDecimal("Cantidad", Fila::cantidadProperty, 2)
 *      .validar((f, v) -&gt; v.doubleValue() &gt; f.getExistencia() ? "No hay tanta existencia." : null)
 *      .editableSi(f -&gt; !f.isCerrada())
 *      .alCambiar(f -&gt; recalcularTotal());
 * </pre>
 *
 * Cada celda lee y escribe una propiedad de la fila: lo capturado queda en el modelo (no en la tabla).
 *
 * @param <T> tipo de fila
 * @param <V> valor de la celda
 */
public final class ColumnaEditable<T, V> {

    enum Tipo { TEXTO, DECIMAL, ENTERO, COMBO, FECHA, CASILLA }

    final TablaFX<T> tabla;
    final TableColumn<T, V> columna;
    final Tipo tipo;
    private final Function<T, ? extends Property<V>> propiedad;
    /** Cómo se ve el valor. */
    Function<V, String> mostrar = v -> v == null ? "" : v.toString();
    /** Texto con el que empieza a editarse (editores de texto y fecha). */
    Function<V, String> aTexto = v -> v == null ? "" : v.toString();
    /** De lo capturado al valor; lanza {@link IllegalArgumentException} con el motivo si no se puede. */
    Function<String, V> deTexto;
    /** Filtro de captura de los editores de texto. */
    Supplier<TextFormatter<String>> formato;
    /** Opciones del combo. */
    ObservableList<V> opciones;
    private BiFunction<T, V, String> validar = (f, v) -> null;
    private Predicate<T> editableSi = f -> true;
    private Consumer<T> alCambiar = f -> { };

    ColumnaEditable(TablaFX<T> tabla, String titulo, Tipo tipo, Function<T, ? extends Property<V>> propiedad) {
        this.tabla = tabla;
        this.tipo = tipo;
        this.propiedad = Objects.requireNonNull(propiedad);
        this.columna = new TableColumn<>(titulo);
        columna.setCellValueFactory(c -> propiedad.apply(c.getValue()));
        columna.setCellFactory(c -> new CeldaEditable<>(this));
        columna.setEditable(false);   // solo se abre la edición por las vías de TablaFX (teclear, F2, doble clic)
        columna.setOnEditCommit(e -> escribir(e.getRowValue(), e.getNewValue()));
        columna.getStyleClass().add("columna-editable");
    }

    /**
     * Regla de la celda: devuelve el motivo por el que el valor no se acepta, o {@code null} si es válido. Con un
     * motivo, la celda se marca en rojo y sigue en edición (Esc regresa al valor anterior).
     */
    public ColumnaEditable<T, V> validar(BiFunction<T, V, String> regla) {
        this.validar = Objects.requireNonNull(regla);
        return this;
    }

    /** Qué filas se pueden editar en esta columna (p. ej. no las cerradas). Si cambia, llame a {@code tabla.refresh()}. */
    public ColumnaEditable<T, V> editableSi(Predicate<T> cuales) {
        this.editableSi = Objects.requireNonNull(cuales);
        tabla.refresh();
        return this;
    }

    /** Se avisa cuando una fila cambia de valor en esta columna (p. ej. para recalcular el total). */
    public ColumnaEditable<T, V> alCambiar(Consumer<T> accion) {
        this.alCambiar = Objects.requireNonNull(accion);
        return this;
    }

    /** La columna de JavaFX (ancho, estilo…). */
    public TableColumn<T, V> columna() {
        return columna;
    }

    boolean editable(T fila) {
        return fila != null && editableSi.test(fila);
    }

    /** Motivo por el que {@code valor} no se acepta en {@code fila}; {@code null} = válido. */
    String motivo(T fila, V valor) {
        return validar.apply(fila, valor);
    }

    V valor(T fila) {
        return propiedad.apply(fila).getValue();
    }

    /** Escribe en la propiedad de la fila y avisa si cambió. (Ya validado.) */
    void escribir(T fila, V valor) {
        if (fila == null) {
            return;
        }
        Property<V> p = propiedad.apply(fila);
        V antes = p.getValue();
        p.setValue(valor);
        if (!iguales(antes, valor)) {
            alCambiar.accept(fila);
        }
    }

    /** Valida y escribe; devuelve el motivo si no se aceptó. */
    String aplicar(T fila, V valor) {
        String m = motivo(fila, valor);
        if (m == null) {
            escribir(fila, valor);
        }
        return m;
    }

    private static boolean iguales(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) {
            return Double.compare(x.doubleValue(), y.doubleValue()) == 0;
        }
        return Objects.equals(a, b);
    }
}
