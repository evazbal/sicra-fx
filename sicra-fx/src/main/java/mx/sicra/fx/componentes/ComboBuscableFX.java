package mx.sicra.fx.componentes;

import java.util.List;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.ComboBox;
import javafx.util.StringConverter;

/**
 * Combo con búsqueda: al escribir se filtra la lista (todas las palabras, sin mayúsculas ni acentos) y se despliega.
 * Lo escrito solo elige si coincide exacto o deja UNA opción; si no, se conserva la elección anterior.
 * En FXML: {@code <ComboBuscableFX fx:id="cmb"/>}; el controlador llama {@link #setTexto} y {@link #setOpciones}.
 */
public class ComboBuscableFX<T> extends ComboBox<T> {

    private final ObservableList<T> opciones = FXCollections.observableArrayList();
    private final FilteredList<T> filtradas = new FilteredList<>(opciones);
    private Function<T, String> texto = String::valueOf;
    private Function<T, String> buscarEn;
    private boolean ajustando;

    public ComboBuscableFX() {
        setEditable(true);
        setItems(filtradas);
        setMaxWidth(Double.MAX_VALUE);
        setVisibleRowCount(14);
        setPromptText("Escriba para buscar…");
        setConverter(new StringConverter<>() {
            @Override
            public String toString(T t) {
                return t == null ? "" : texto.apply(t);
            }

            @Override
            public T fromString(String s) {
                if (s == null || s.isBlank()) {
                    return getValue();
                }
                for (T t : opciones) {
                    if (texto.apply(t).equals(s)) {
                        return t;
                    }
                }
                return filtradas.size() == 1 ? filtradas.get(0) : getValue();
            }
        });
        getEditor().textProperty().addListener((o, antes, ahora) -> {
            if (ajustando) {
                return;
            }
            T v = getValue();
            if (v != null && texto.apply(v).equals(ahora)) {
                return;   // es el texto de la elección, no una búsqueda
            }
            Platform.runLater(() -> {
                filtrar(ahora);
                if (getEditor().isFocused() && !filtradas.isEmpty()) {
                    show();
                }
            });
        });
        valueProperty().addListener((o, a, b) -> Platform.runLater(() -> filtrar("")));
        // Al salir, el texto vuelve a ser el de la elección (lo escrito a medias no se queda).
        getEditor().focusedProperty().addListener((o, a, enfocado) -> {
            if (!enfocado) {
                Platform.runLater(() -> {
                    ajustando = true;
                    try {
                        getEditor().setText(getConverter().toString(getValue()));
                    } finally {
                        ajustando = false;
                    }
                    filtrar("");
                });
            }
        });
    }

    /** Dónde se busca, si no es el texto mostrado (p. ej. solo el nombre, sin el precio). */
    public void setBuscarEn(Function<T, String> buscarEn) {
        this.buscarEn = buscarEn;
    }

    /** Texto que se muestra (y en el que se busca, salvo {@link #setBuscarEn}). */
    public void setTexto(Function<T, String> texto) {
        this.texto = texto;
    }

    public void setOpciones(List<T> lista) {
        opciones.setAll(lista);
    }

    public ObservableList<T> getOpciones() {
        return opciones;
    }

    /** Cuántas opciones deja la búsqueda actual. */
    public int visibles() {
        return filtradas.size();
    }

    private void filtrar(String escrito) {
        String txt = getEditor().getText();
        int caret = getEditor().getCaretPosition();
        ajustando = true;
        try {
            filtradas.setPredicate(Textos.normalizar(escrito).isEmpty() ? null : t -> Textos.coincide((buscarEn == null ? texto : buscarEn).apply(t), escrito));
            if (txt != null && !txt.equals(getEditor().getText())) {
                getEditor().setText(txt);   // cambiar la lista no debe borrar lo escrito
                getEditor().positionCaret(Math.min(caret, txt.length()));
            }
        } finally {
            ajustando = false;
        }
    }
}
