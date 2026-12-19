package mx.sicra.fx.componentes;

import java.util.ArrayList;
import java.util.List;
import javafx.scene.control.ComboBox;
import mx.sicra.core.cultivos.Cultivo;

/**
 * Combo de cultivo para los módulos multicultivo (no asume piña). Con {@link #setIncluirTodos(boolean)} agrega
 * al inicio "Todos los cultivos", para filtrar: {@link #idFiltro()} devuelve entonces {@code null}.
 * Los cultivos los carga el controlador (normalmente con {@code CatalogoCultivos.activos()} en una TareaFX).
 * En FXML: {@code <ComboCultivoFX fx:id="cmbCultivo"/>}.
 */
public class ComboCultivoFX extends ComboBox<Cultivo> {

    /** Elemento "Todos los cultivos" (id 0). */
    public static final Cultivo TODOS = new Cultivo(0, "Todos los cultivos", false);

    private boolean incluirTodos;

    public ComboCultivoFX() {
        setPromptText("Elija el cultivo");
        setMaxWidth(Double.MAX_VALUE);
    }

    public void setIncluirTodos(boolean incluir) {
        this.incluirTodos = incluir;
    }

    /** Pone los cultivos conservando la selección si sigue existiendo (o "Todos"). */
    public void setCultivos(List<Cultivo> cultivos) {
        Integer antes = getValue() == null ? null : getValue().id();
        List<Cultivo> items = new ArrayList<>();
        if (incluirTodos) {
            items.add(TODOS);
        }
        items.addAll(cultivos);
        getItems().setAll(items);
        if (antes == null || !seleccionarId(antes)) {
            if (incluirTodos) {
                setValue(TODOS);
            }
        }
    }

    /** Selecciona por id; {@code false} si no está en la lista. */
    public boolean seleccionarId(int idCultivo) {
        for (Cultivo c : getItems()) {
            if (c.id() == idCultivo) {
                setValue(c);
                return true;
            }
        }
        return false;
    }

    /** El cultivo elegido, o {@code null} si es "Todos" o nada. */
    public Cultivo cultivo() {
        Cultivo c = getValue();
        return c == null || c == TODOS ? null : c;
    }

    /** Para filtrar: el id elegido, o {@code null} = todos. */
    public Integer idFiltro() {
        Cultivo c = cultivo();
        return c == null ? null : c.id();
    }
}
