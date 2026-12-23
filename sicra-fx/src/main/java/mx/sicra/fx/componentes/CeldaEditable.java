package mx.sicra.fx.componentes;

import java.time.LocalDate;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TableCell;
import javafx.scene.control.TablePosition;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.util.StringConverter;

/**
 * Celda de una {@link ColumnaEditable}. Corrige lo que JavaFX no trae: guarda lo capturado al hacer clic en otro
 * lado, no acepta un valor inválido (rojo + motivo), Enter/Tab/flechas confirman y avanzan, Esc revierte.
 */
final class CeldaEditable<T, V> extends TableCell<T, V> {

    static final PseudoClass EDITABLE = PseudoClass.getPseudoClass("editable-sicra");

    private final ColumnaEditable<T, V> col;
    private Control editor;
    private TextField campo;
    private ComboBox<V> combo;
    private DatePicker fecha;
    private CheckBox casilla;
    private final Tooltip aviso = new Tooltip();
    /** Esc (o un valor inválido al perder el foco): cancelar sin guardar. */
    private boolean descartar;
    private boolean confirmando;
    /**
     * Celda «fantasma»: JavaFX reutiliza celdas y, tras recargar la tabla, puede quedar una oculta con el mismo renglón
     * que también entra en edición. No debe escribir nada (su editor trae el valor viejo y pisaría lo capturado).
     */
    private boolean fantasma;
    /** Valor de la celda al abrirse: al cancelar solo se guarda si el editor trae algo distinto. */
    private V valorAlAbrir;
    /** Renglón que se abrió: si JavaFX recicla la celda a media edición, lo capturado va a ESTE renglón. */
    private T filaAlAbrir;
    /** Lo tecleado para abrir una celda de fecha (ver startEdit). */
    private String fechaInicial;

    CeldaEditable(ColumnaEditable<T, V> col) {
        this.col = col;
        aviso.getStyleClass().add("aviso-celda");
        // Si no, el primer Esc solo cerraría el aviso (JavaFX lo consume) y la celda seguiría abierta.
        aviso.setAutoHide(false);
        aviso.setConsumeAutoHidingEvents(false);
        addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && !isEmpty() && !isEditing()
                    && col.tipo != ColumnaEditable.Tipo.CASILLA && col.editable(fila())) {
                e.consume();   // no «activar» la fila
                col.tabla.editar(getIndex(), getTableColumn(), null);
            }
        });
        if (col.tipo == ColumnaEditable.Tipo.CASILLA) {
            casilla = new CheckBox();
            casilla.setFocusTraversable(false);
            casilla.setOnAction(e -> alternarCasilla());
            setAlignment(Pos.CENTER);
        }
    }

    T fila() {
        if (getTableView() == null) {
            return null;
        }
        int i = getIndex();
        var items = getTableView().getItems();
        return i >= 0 && i < items.size() ? items.get(i) : null;
    }

    @Override
    protected void updateItem(V item, boolean vacia) {
        super.updateItem(item, vacia);
        T f = vacia ? null : fila();
        boolean editable = f != null && col.editable(f);
        pseudoClassStateChanged(EDITABLE, editable);
        if (vacia) {
            setText(null);
            setGraphic(null);
            return;
        }
        if (casilla != null) {
            casilla.setSelected(Boolean.TRUE.equals(item));
            casilla.setDisable(!editable);
            setText(null);
            setGraphic(casilla);
            return;
        }
        if (isEditing()) {
            return;   // el editor sigue mostrando lo capturado
        }
        setText(col.mostrar.apply(item));
        setGraphic(null);
    }

    // ------------------------------------------------------------------ inicio y fin

    @Override
    public void startEdit() {
        T f = fila();
        if (casilla != null || f == null || !col.editable(f)) {
            liberarEdicionAtorada();
            return;
        }
        super.startEdit();
        if (!isEditing()) {
            liberarEdicionAtorada();
            return;
        }
        CeldaEditable<T, ?> otra = col.tabla.celdaEnEdicion;
        boolean oculta = !visibleEnPantalla();
        boolean repetida = otra != null && otra != this && otra.isEditing() && otra.getIndex() == getIndex()
                && otra.getTableColumn() == getTableColumn();
        fantasma = oculta || repetida;
        valorAlAbrir = getItem();
        filaAlAbrir = fila();
        String inicial = fantasma ? null : col.tabla.tomarTextoInicial();
        descartar = false;
        editor = crearEditor(inicial);
        editor.getStyleClass().add("editor-celda");
        editor.addEventFilter(KeyEvent.KEY_PRESSED, this::teclaEnEditor);
        editor.focusedProperty().addListener((o, antes, ahora) -> {
            if (!ahora && isEditing() && !confirmando && !fantasma) {
                alPerderFoco();
            }
        });
        setText(null);
        setGraphic(editor);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        if (!fantasma) {
            col.tabla.celdaEnEdicion = this;
        }
        if (fecha != null) {
            // El DatePicker crea su apariencia tarde y al hacerlo vuelve a escribir su texto (el cursor regresa al
            // principio). Se fuerza ahora y después se pone lo tecleado.
            fecha.applyCss();
            if (fecha.getSkin() instanceof javafx.scene.control.skin.DatePickerSkin piel) {
                piel.getDisplayNode();
            }
            if (fechaInicial != null) {
                fecha.getEditor().setText(fechaInicial);
                fechaInicial = null;
            }
        }
        if (fantasma) {
            return;
        }
        editor.requestFocus();
        TextField texto = campo != null ? campo : fecha != null ? fecha.getEditor() : null;
        if (texto != null) {
            texto.end();   // conservar (F2) o seguir tecleando: el cursor va al final
            Platform.runLater(() -> {
                if (isEditing()) {
                    texto.deselect();
                    texto.end();
                }
            });
        }
    }

    /** La celda se ve: está en una escena y ni ella ni sus contenedores están ocultos. */
    private boolean visibleEnPantalla() {
        if (getScene() == null) {
            return false;
        }
        for (javafx.scene.Node n = this; n != null; n = n.getParent()) {
            if (!n.isVisible()) {
                return false;
            }
        }
        return true;
    }

    /** JavaFX pidió editar (p. ej. un clic en la celda ya seleccionada) pero no corresponde: no dejarla «editando». */
    private void liberarEdicionAtorada() {
        var tv = getTableView();
        if (tv == null) {
            return;
        }
        TablePosition<T, ?> e = tv.getEditingCell();
        if (e != null && e.getRow() == getIndex() && e.getTableColumn() == getTableColumn()) {
            Platform.runLater(() -> {
                TablePosition<T, ?> ahora = tv.getEditingCell();
                if (ahora != null && ahora.getRow() == getIndex() && ahora.getTableColumn() == getTableColumn()
                        && !isEditing()) {
                    tv.edit(-1, null);
                }
            });
        }
    }

    @Override
    public void cancelEdit() {
        if (isEditing() && !descartar && !confirmando && !fantasma) {
            // Clic en otra celda: JavaFX cancelaría y se perdería lo capturado. Se guarda si es válido.
            guardarSiValido();
        }
        boolean teniaFoco = editor != null && editor.isFocused() && !fantasma;
        descartar = false;
        terminar();
        super.cancelEdit();
        if (teniaFoco) {
            col.tabla.requestFocus();   // que el foco no salte a otro control (p. ej. el selector de escenario)
        }
        setText(col.mostrar.apply(getItem()));
        setGraphic(null);
    }

    @Override
    public void commitEdit(V valor) {
        confirmando = true;
        try {
            terminar();
            super.commitEdit(valor);
        } finally {
            confirmando = false;
        }
        setText(col.mostrar.apply(getItem()));
        setGraphic(null);
    }

    private void terminar() {
        aviso.hide();
        setContentDisplay(ContentDisplay.LEFT);
        if (col.tabla.celdaEnEdicion == this) {
            col.tabla.celdaEnEdicion = null;
            col.tabla.edicionTerminada();
        }
    }

    // ------------------------------------------------------------------ editores

    private Control crearEditor(String inicial) {
        return switch (col.tipo) {
            case COMBO -> crearCombo(inicial);
            case FECHA -> crearFecha(inicial);
            default -> crearCampo(inicial);
        };
    }

    private Control crearCampo(String inicial) {
        campo = new TextField();
        campo.setTextFormatter(col.formato.get());
        campo.setText(inicial != null ? inicial : col.aTexto.apply(getItem()));
        if (col.tipo == ColumnaEditable.Tipo.DECIMAL || col.tipo == ColumnaEditable.Tipo.ENTERO) {
            campo.setAlignment(Pos.CENTER_RIGHT);
        }
        campo.textProperty().addListener((o, a, b) -> quitarMarca());
        campo.setMaxWidth(Double.MAX_VALUE);
        return campo;
    }

    private Control crearCombo(String inicial) {
        combo = new ComboBox<>(col.opciones);
        combo.setConverter(new StringConverter<>() {
            @Override
            public String toString(V v) {
                return col.mostrar.apply(v);
            }

            @Override
            public V fromString(String s) {
                return null;
            }
        });
        combo.setValue(getItem());
        if (inicial != null && !inicial.isBlank()) {
            String buscado = Textos.normalizar(inicial);
            col.opciones.stream().filter(v -> Textos.normalizar(col.mostrar.apply(v)).startsWith(buscado))
                    .findFirst().ifPresent(combo::setValue);
        }
        combo.setMaxWidth(Double.MAX_VALUE);
        combo.valueProperty().addListener((o, a, b) -> quitarMarca());
        // Elegir con el ratón en la lista: confirma (sin moverse).
        combo.setOnHidden(e -> {
            if (isEditing() && !confirmando && !descartar && confirmar(combo.getValue())) {
                col.tabla.requestFocus();   // el foco regresa a la tabla, no al siguiente botón
            }
        });
        Platform.runLater(() -> {
            if (isEditing() && combo != null) {
                combo.show();
            }
        });
        return combo;
    }

    private Control crearFecha(String inicial) {
        fecha = new DatePicker();
        fecha.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalDate d) {
                return EdicionTabla.textoFecha(d);
            }

            @Override
            public LocalDate fromString(String s) {
                try {
                    return EdicionTabla.leerFecha(s);
                } catch (IllegalArgumentException e) {
                    return fecha.getValue();   // texto inválido: se valida al confirmar
                }
            }
        });
        // Primero el filtro y luego el texto: instalarlo después regresa el cursor al principio.
        fecha.getEditor().setTextFormatter(new javafx.scene.control.TextFormatter<String>(c ->
                c.getControlNewText().matches("[0-9/-]{0,10}") ? c : null));
        fecha.setValue((LocalDate) getItem());
        fechaInicial = inicial;   // se pone en startEdit, ya con la apariencia del DatePicker creada
        fecha.getEditor().textProperty().addListener((o, a, b) -> quitarMarca());
        fecha.setMaxWidth(Double.MAX_VALUE);
        // Elegir un día en el calendario: al cerrarse confirma (sin moverse).
        fecha.setOnHidden(e -> {
            if (isEditing() && !confirmando && !descartar && confirmar(cast(fecha.getValue()))) {
                col.tabla.requestFocus();
            }
        });
        return fecha;
    }

    @SuppressWarnings("unchecked")
    private V cast(Object o) {
        return (V) o;
    }

    /** Lo que hay en el editor convertido al valor; lanza {@link IllegalArgumentException} si no se puede. */
    private V leerEditor() {
        if (combo != null) {
            return combo.getValue();
        }
        if (fecha != null) {
            return cast(EdicionTabla.leerFecha(fecha.getEditor().getText()));
        }
        return col.deTexto.apply(campo.getText());
    }

    // ------------------------------------------------------------------ teclas

    private void teclaEnEditor(KeyEvent e) {
        KeyCode k = e.getCode();
        if (k == KeyCode.ESCAPE) {
            e.consume();
            if (combo != null && combo.isShowing()) {
                descartar = true;
                combo.hide();
            }
            descartar = true;
            cancelEdit();
            col.tabla.requestFocus();
        } else if (k == KeyCode.ENTER) {
            if (combo != null && combo.isShowing()) {
                return;   // el combo elige; al cerrarse confirma
            }
            e.consume();
            confirmarDesdeEditor(e.isShiftDown() ? -1 : 1, false, false);
        } else if (k == KeyCode.TAB) {
            e.consume();
            confirmarDesdeEditor(0, true, e.isShiftDown());
        } else if ((k == KeyCode.UP || k == KeyCode.DOWN) && campo != null) {
            e.consume();
            confirmarDesdeEditor(k == KeyCode.UP ? -1 : 1, false, false);
        }
    }

    private void confirmarDesdeEditor(int filas, boolean tab, boolean atras) {
        int fila = getIndex();
        var columna = getTableColumn();
        V v;
        try {
            v = leerEditor();
        } catch (IllegalArgumentException ex) {
            marcar(ex.getMessage());
            return;
        }
        if (confirmar(v)) {
            col.tabla.requestFocus();
            if (tab) {
                col.tabla.moverTab(fila, columna, atras);
            } else {
                col.tabla.irA(fila + filas, columna);
            }
        }
    }

    /** Valida y, si se acepta, termina la edición guardando. */
    private boolean confirmar(V v) {
        String motivo = col.motivo(fila(), v);
        if (motivo != null) {
            marcar(motivo);
            return false;
        }
        commitEdit(v);
        return true;
    }

    /** {@link TablaFX#confirmarEdicion()}: p. ej. al pulsar Guardar con una celda abierta. */
    boolean confirmarDesdeFuera() {
        if (!isEditing()) {
            return true;
        }
        try {
            return confirmar(leerEditor());
        } catch (IllegalArgumentException ex) {
            marcar(ex.getMessage());
            return false;
        }
    }

    /** El foco se fue a otro control (p. ej. un botón): se guarda si es válido; si no, se revierte y se avisa. */
    private void alPerderFoco() {
        if (combo != null && combo.isShowing() || fecha != null && fecha.isShowing()) {
            return;
        }
        V v;
        String motivo;
        try {
            v = leerEditor();
            motivo = col.motivo(fila(), v);
        } catch (IllegalArgumentException ex) {
            v = null;
            motivo = ex.getMessage();
        }
        if (motivo == null) {
            commitEdit(v);
        } else {
            descartar = true;
            cancelEdit();
            DialogosFX.notificar(col.tabla, "No se aceptó «" + col.columna.getText() + "»: " + motivo);
        }
    }

    private void guardarSiValido() {
        try {
            V v = leerEditor();
            if (java.util.Objects.equals(v, valorAlAbrir) || v instanceof Number x && valorAlAbrir instanceof Number y
                    && Double.compare(x.doubleValue(), y.doubleValue()) == 0) {
                return;   // no se cambió nada en esta celda: no reescribir (podría pisar lo guardado por otra vía)
            }
            T f = filaAlAbrir != null ? filaAlAbrir : fila();
            if (col.motivo(f, v) == null) {
                col.escribir(f, v);
            }
        } catch (IllegalArgumentException ex) {
            // inválido: se descarta
        }
    }

    // ------------------------------------------------------------------ casilla

    private void alternarCasilla() {
        T f = fila();
        if (f == null) {
            return;
        }
        getTableView().getFocusModel().focus(getIndex(), getTableColumn());
        String motivo = col.aplicar(f, cast(casilla.isSelected()));
        if (motivo != null) {
            casilla.setSelected(!casilla.isSelected());
            DialogosFX.notificar(col.tabla, motivo);
        }
    }

    // ------------------------------------------------------------------ aviso de error

    private void marcar(String motivo) {
        if (editor == null) {
            return;
        }
        if (!editor.getStyleClass().contains("campo-error")) {
            editor.getStyleClass().add("campo-error");
        }
        aviso.setText(motivo);
        Bounds b = editor.localToScreen(editor.getBoundsInLocal());
        if (b != null) {
            aviso.show(editor, b.getMinX(), b.getMaxY() + 2);
        }
    }

    private void quitarMarca() {
        if (editor != null) {
            editor.getStyleClass().remove("campo-error");
        }
        aviso.hide();
    }
}
