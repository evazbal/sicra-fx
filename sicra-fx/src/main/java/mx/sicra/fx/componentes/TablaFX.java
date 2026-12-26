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
import javafx.scene.control.TablePosition;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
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
    /** Fila con alguna celda seleccionada (tablas editables: la selección es por celda; se marca la fila entera). */
    private static final javafx.css.PseudoClass MARCADA = javafx.css.PseudoClass.getPseudoClass("marcada");

    public TablaFX() {
        SortedList<T> ordenados = new SortedList<>(filtrados);
        ordenados.comparatorProperty().bind(comparatorProperty());
        setItems(ordenados);
        filtrados.predicateProperty().bind(Bindings.createObjectBinding(
                () -> porTexto.get().and(porCondicion.get()), porTexto, porCondicion));
        // striped = fila alterna (zebra); dense = filas compactas, estándar de SiCRA (26-dic): más renglones a la vista
        getStyleClass().addAll("tabla-sicra", "striped", "dense");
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
            Runnable marcar = () -> fila.pseudoClassStateChanged(MARCADA, !fila.isEmpty()
                    && getSelectionModel().isCellSelectionEnabled()
                    && getSelectionModel().getSelectedIndices().contains(fila.getIndex()));
            fila.indexProperty().addListener((o, a, b) -> marcar.run());
            fila.emptyProperty().addListener((o, a, b) -> marcar.run());
            getSelectionModel().getSelectedIndices().addListener(
                    (javafx.collections.ListChangeListener<Integer>) c -> marcar.run());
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

    /**
     * Decimal calculado que se actualiza solo: {@code valor} da una propiedad o enlace de la fila (p. ej. un ingreso
     * que depende de lo capturado). Evita llamar a {@code refresh()} en cada cambio, que reconstruye todas las celdas.
     */
    public TableColumn<T, Number> columnaCalculada(String titulo,
            Function<T, javafx.beans.value.ObservableValue<? extends Number>> valor, int decimales) {
        TableColumn<T, Number> c = columnaNumero(titulo, x -> 0, decimales);
        c.setCellValueFactory(f -> {
            javafx.beans.value.ObservableValue<? extends Number> v = valor.apply(f.getValue());
            return javafx.beans.binding.Bindings.createObjectBinding(v::getValue, v);
        });
        return c;
    }

    /**
     * Id / folio del registro: entero sin separador de miles (se lee y se dicta tal cual), angosto, centrado y en
     * la primera posición. Sirve de guía para ligar el registro con otros módulos y reportes. Un id 0 o negativo (aún
     * sin guardar) se muestra vacío.
     */
    public TableColumn<T, Number> columnaId(String titulo, Function<T, ? extends Number> valor) {
        TableColumn<T, Number> c = new TableColumn<>(titulo);
        c.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(valor.apply(f.getValue())));
        c.setComparator((a, b) -> Long.compare(a == null ? 0 : a.longValue(), b == null ? 0 : b.longValue()));
        c.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(Number n, boolean vacia) {
                super.updateItem(n, vacia);
                setText(vacia || n == null || n.longValue() <= 0 ? null : String.valueOf(n.longValue()));
            }
        });
        c.getStyleClass().add("alinear-centro");
        c.setPrefWidth(70);
        c.setMaxWidth(90);
        getColumns().add(0, c);
        return c;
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

    /**
     * Filas compactas (estilo {@code dense} del tema): menos relleno por celda, más renglones a la vista. Es lo
     * predeterminado; {@code false} vuelve a las filas holgadas.
     */
    public void setCompacta(boolean compacta) {
        getStyleClass().remove("dense");
        if (compacta) {
            getStyleClass().add("dense");
        }
    }

    public void setMensajeVacio(String mensaje) {
        vacio.setText(mensaje);
    }

    public String getMensajeVacio() {
        return vacio.getText();
    }

    // ------------------------------------------------------------------ columnas editables
    // PLAN «Diseño de la tabla editable»: teclear reemplaza, F2 o doble clic conserva; Enter confirma y baja;
    // Tab / Mayús+Tab y las flechas ←/→ solo pasan por celdas editables; un valor inválido no se acepta.

    private final java.util.Map<TableColumn<T, ?>, ColumnaEditable<T, ?>> editables = new java.util.HashMap<>();
    private String textoInicial;
    /** Celda abierta en este momento (la pone y quita la propia celda). */
    CeldaEditable<T, ?> celdaEnEdicion;
    /** Se pidió {@code refresh()} con una celda en edición: se hace al terminarla. */
    private boolean refrescarAlTerminar;

    /**
     * {@code refresh()} reconstruye todas las celdas en el siguiente pulso; con una celda en edición la descartaría a
     * media captura (se perdía lo tecleado y el foco saltaba a otro control). Mientras se edita, se pospone.
     */
    @Override
    public void refresh() {
        if (celdaEnEdicion != null || getEditingCell() != null) {
            refrescarAlTerminar = true;
            return;
        }
        refrescarAlTerminar = false;
        super.refresh();
    }

    /** La celda terminó su edición: si quedó un {@code refresh()} pendiente, se hace ahora. */
    void edicionTerminada() {
        if (refrescarAlTerminar) {
            javafx.application.Platform.runLater(this::refresh);
        }
    }

    /** Texto libre (hasta {@code maximo} caracteres; con {@code mayusculas} se convierte al teclear). */
    public ColumnaEditable<T, String> columnaEditableTexto(String titulo,
            Function<T, ? extends javafx.beans.property.Property<String>> propiedad, int maximo, boolean mayusculas) {
        ColumnaEditable<T, String> c = new ColumnaEditable<>(this, titulo, ColumnaEditable.Tipo.TEXTO, propiedad);
        c.deTexto = s -> s == null ? "" : s.trim();
        c.formato = () -> FormatosFX.texto(maximo, mayusculas);
        return registrar(c);
    }

    /** Decimal no negativo con {@code decimales} decimales (SiCRA: 2); vacío = 0. */
    public ColumnaEditable<T, Number> columnaEditableDecimal(String titulo,
            Function<T, ? extends javafx.beans.property.Property<Number>> propiedad, int decimales) {
        return columnaEditableDecimal(titulo, propiedad, decimales, false);
    }

    /** Decimal con {@code decimales} decimales; con {@code negativos} acepta el signo menos. */
    public ColumnaEditable<T, Number> columnaEditableDecimal(String titulo,
            Function<T, ? extends javafx.beans.property.Property<Number>> propiedad, int decimales, boolean negativos) {
        ColumnaEditable<T, Number> c = new ColumnaEditable<>(this, titulo, ColumnaEditable.Tipo.DECIMAL, propiedad);
        DecimalFormat formato = Textos.formatoNumero(decimales);
        c.mostrar = n -> n == null ? "" : formato.format(n);
        c.aTexto = n -> EdicionTabla.textoDecimal(n, decimales);
        c.deTexto = EdicionTabla::leerDecimal;
        c.formato = () -> FormatosFX.decimal(decimales, negativos);
        numerica(c.columna());
        return registrar(c);
    }

    /**
     * Decimal no negativo donde la celda VACÍA es «sin captura» ({@code null}), no 0 (p. ej. la lectura nueva de un
     * horómetro: el equipo que no se leyó no lleva lectura).
     */
    public ColumnaEditable<T, Number> columnaEditableDecimalOpcional(String titulo,
            Function<T, ? extends javafx.beans.property.Property<Number>> propiedad, int decimales) {
        ColumnaEditable<T, Number> c = columnaEditableDecimal(titulo, propiedad, decimales, false);
        c.deTexto = EdicionTabla::leerDecimalOpcional;
        return c;
    }

    /** Entero no negativo con separador de miles; vacío = 0. */
    public ColumnaEditable<T, Number> columnaEditableEntero(String titulo,
            Function<T, ? extends javafx.beans.property.Property<Number>> propiedad) {
        ColumnaEditable<T, Number> c = new ColumnaEditable<>(this, titulo, ColumnaEditable.Tipo.ENTERO, propiedad);
        DecimalFormat formato = Textos.formatoNumero(0);
        c.mostrar = n -> n == null ? "" : formato.format(n);
        c.aTexto = n -> n == null ? "" : String.valueOf(n.longValue());
        c.deTexto = EdicionTabla::leerEntero;
        c.formato = () -> FormatosFX.entero(9);
        numerica(c.columna());
        return registrar(c);
    }

    /** Lista de opciones (catálogos en la celda); al teclear una letra se elige la primera que empieza así. */
    public <V> ColumnaEditable<T, V> columnaEditableCombo(String titulo,
            Function<T, ? extends javafx.beans.property.Property<V>> propiedad, ObservableList<V> opciones,
            Function<V, String> texto) {
        ColumnaEditable<T, V> c = new ColumnaEditable<>(this, titulo, ColumnaEditable.Tipo.COMBO, propiedad);
        c.opciones = opciones;
        c.mostrar = v -> v == null ? "" : texto.apply(v);
        return registrar(c);
    }

    /** Fecha dd/mm/aaaa con calendario; vacía = sin fecha. */
    public ColumnaEditable<T, java.time.LocalDate> columnaEditableFecha(String titulo,
            Function<T, ? extends javafx.beans.property.Property<java.time.LocalDate>> propiedad) {
        ColumnaEditable<T, java.time.LocalDate> c =
                new ColumnaEditable<>(this, titulo, ColumnaEditable.Tipo.FECHA, propiedad);
        c.mostrar = EdicionTabla::textoFecha;
        c.aTexto = EdicionTabla::textoFecha;
        c.columna().getStyleClass().add("alinear-centro");
        return registrar(c);
    }

    /** Casilla (sí/no): se marca con clic o con la barra espaciadora. */
    public ColumnaEditable<T, Boolean> columnaCasilla(String titulo,
            Function<T, ? extends javafx.beans.property.Property<Boolean>> propiedad) {
        ColumnaEditable<T, Boolean> c = new ColumnaEditable<>(this, titulo, ColumnaEditable.Tipo.CASILLA, propiedad);
        c.columna().getStyleClass().add("alinear-centro");
        return registrar(c);
    }

    /**
     * Si hay una celda abierta, la confirma (llamar antes de guardar si se guarda con un atajo de teclado; con un
     * botón no hace falta: al perder el foco la celda se confirma sola). {@code false} si su valor no es válido.
     */
    public boolean confirmarEdicion() {
        return celdaEnEdicion == null || celdaEnEdicion.confirmarDesdeFuera();
    }

    /** {@code true} mientras una celda está abierta. */
    public boolean enEdicion() {
        return celdaEnEdicion != null;
    }

    private void numerica(TableColumn<T, Number> c) {
        c.setComparator((a, b) -> Double.compare(a == null ? 0 : a.doubleValue(), b == null ? 0 : b.doubleValue()));
        c.getStyleClass().add("alinear-derecha");
    }

    private <V> ColumnaEditable<T, V> registrar(ColumnaEditable<T, V> c) {
        if (editables.isEmpty()) {
            activarEdicion();
        }
        editables.put(c.columna(), c);
        getColumns().add(c.columna());
        return c;
    }

    private void activarEdicion() {
        setEditable(true);
        getSelectionModel().setCellSelectionEnabled(true);
        getStyleClass().add("tabla-editable");
        addEventFilter(KeyEvent.KEY_PRESSED, this::teclaNavegacion);
        addEventFilter(KeyEvent.KEY_TYPED, this::teclaEscritura);
        // Selector solo sobre celdas editables: un clic en una no editable se pasa a la editable más cercana.
        getFocusModel().focusedCellProperty().addListener((o, antes, p) -> {
            if (p == null || p.getRow() < 0 || p.getTableColumn() == null || esEditable(p.getRow(), p.getTableColumn())) {
                return;
            }
            int fila = p.getRow();
            int c = EdicionTabla.cercana(getVisibleLeafIndex(p.getTableColumn()), getVisibleLeafColumns().size(),
                    j -> esEditable(fila, getVisibleLeafColumn(j)));
            if (c >= 0) {
                TableColumn<T, ?> origen = p.getTableColumn();
                boolean varias = getSelectionModel().getSelectedCells().size() > 1;
                javafx.application.Platform.runLater(() -> {
                    if (varias) {   // Ctrl/Mayús+clic: conservar las filas ya marcadas
                        getSelectionModel().clearSelection(fila, origen);
                        getSelectionModel().select(fila, getVisibleLeafColumn(c));
                        getFocusModel().focus(fila, getVisibleLeafColumn(c));
                    } else {
                        irA(fila, getVisibleLeafColumn(c));
                    }
                });
            }
        });
    }

    boolean esEditable(int fila, TableColumn<T, ?> columna) {
        ColumnaEditable<T, ?> c = editables.get(columna);
        return c != null && fila >= 0 && fila < getItems().size() && c.editable(getItems().get(fila));
    }

    /** Abre la celda; {@code inicial} = lo tecleado (reemplaza) o {@code null} (conserva, con el cursor al final). */
    void editar(int fila, TableColumn<T, ?> columna, String inicial) {
        if (!esEditable(fila, columna)) {
            return;
        }
        irA(fila, columna);
        textoInicial = inicial;
        columna.setEditable(true);
        try {
            edit(fila, columna);
        } finally {
            columna.setEditable(false);
            textoInicial = null;
        }
    }

    String tomarTextoInicial() {
        String t = textoInicial;
        textoInicial = null;
        return t;
    }

    /** Selecciona y enfoca la celda, desplazando lo mínimo para que se vea. */
    void irA(int fila, TableColumn<T, ?> columna) {
        if (fila < 0 || fila >= getItems().size() || columna == null) {
            return;
        }
        getSelectionModel().clearAndSelect(fila, columna);
        getFocusModel().focus(fila, columna);
        if (lookup(".virtual-flow") instanceof javafx.scene.control.skin.VirtualFlow<?> flujo) {
            flujo.scrollTo(fila);
        } else {
            scrollTo(fila);
        }
    }

    /** Tab / Mayús+Tab: siguiente / anterior celda editable (pasa de fila al terminar). */
    void moverTab(int fila, TableColumn<T, ?> columna, boolean atras) {
        int columnas = getVisibleLeafColumns().size();
        int desde = columna == null ? (atras ? columnas : -1) : getVisibleLeafIndex(columna);
        int[] p = EdicionTabla.siguiente(Math.max(fila, 0), desde, getItems().size(), columnas,
                (r, c) -> esEditable(r, getVisibleLeafColumn(c)), atras);
        if (p != null) {
            irA(p[0], getVisibleLeafColumn(p[1]));
        }
    }

    private void teclaNavegacion(KeyEvent e) {
        if (getEditingCell() != null || celdaEnEdicion != null) {
            return;   // la celda abierta maneja sus teclas
        }
        TablePosition<T, ?> p = getFocusModel().getFocusedCell();
        boolean hayPosicion = p != null && p.getRow() >= 0 && p.getTableColumn() != null;
        int fila = hayPosicion ? p.getRow() : 0;
        TableColumn<T, ?> col = hayPosicion ? p.getTableColumn() : null;
        switch (e.getCode()) {
            case TAB -> {
                e.consume();
                moverTab(fila, col, e.isShiftDown());
            }
            case LEFT, RIGHT -> {
                if (!hayPosicion || e.isShortcutDown() || e.isAltDown()) {
                    return;
                }
                e.consume();
                int c = EdicionTabla.enFila(getVisibleLeafIndex(col), getVisibleLeafColumns().size(),
                        j -> esEditable(fila, getVisibleLeafColumn(j)), e.getCode() == KeyCode.LEFT);
                if (c >= 0) {
                    irA(fila, getVisibleLeafColumn(c));
                }
            }
            case ENTER -> {
                if (!hayPosicion) {
                    return;
                }
                e.consume();
                irA(fila + (e.isShiftDown() ? -1 : 1), col);
            }
            case F2 -> {
                if (hayPosicion) {
                    e.consume();
                    editar(fila, col, null);
                }
            }
            case BACK_SPACE, DELETE -> {
                if (hayPosicion && esEditable(fila, col) && editables.get(col).tipo != ColumnaEditable.Tipo.CASILLA) {
                    e.consume();
                    editar(fila, col, "");
                }
            }
            case SPACE -> {
                if (hayPosicion && esEditable(fila, col) && editables.get(col).tipo == ColumnaEditable.Tipo.CASILLA) {
                    e.consume();
                    alternar(fila, editables.get(col));
                }
            }
            default -> {
                // las demás teclas siguen su curso (↑/↓, Inicio, Re Pág…)
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void alternar(int fila, ColumnaEditable<T, ?> c) {
        ColumnaEditable<T, Boolean> casilla = (ColumnaEditable<T, Boolean>) c;
        T f = getItems().get(fila);
        String motivo = casilla.aplicar(f, !Boolean.TRUE.equals(casilla.valor(f)));
        if (motivo != null) {
            DialogosFX.notificar(this, motivo);
        }
    }

    /** Teclear sobre una celda editable la abre reemplazando su valor con lo tecleado. */
    private void teclaEscritura(KeyEvent e) {
        if (getEditingCell() != null || celdaEnEdicion != null || e.isControlDown() || e.isAltDown() || e.isMetaDown()) {
            return;
        }
        String ch = e.getCharacter();
        if (ch == null || ch.isEmpty() || ch.charAt(0) <= ' ' || ch.charAt(0) == 127) {
            return;
        }
        TablePosition<T, ?> p = getFocusModel().getFocusedCell();
        if (p == null || p.getRow() < 0 || p.getTableColumn() == null || !esEditable(p.getRow(), p.getTableColumn())
                || editables.get(p.getTableColumn()).tipo == ColumnaEditable.Tipo.CASILLA) {
            return;
        }
        e.consume();
        editar(p.getRow(), p.getTableColumn(), ch);
    }
}
