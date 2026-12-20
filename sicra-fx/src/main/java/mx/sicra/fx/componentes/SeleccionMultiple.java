package mx.sicra.fx.componentes;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.ToIntFunction;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.IntegerBinding;
import javafx.collections.FXCollections;
import javafx.collections.ObservableSet;

/**
 * Casillas de un selector: qué filas están marcadas (por id, así sobreviven a filtros y recargas) y cuáles
 * están bloqueadas (no se pueden marcar, p. ej. «ya agregada»). Sin vista: se prueba con JUnit.
 */
public class SeleccionMultiple<T> {

    private final ToIntFunction<T> id;
    private final ObservableSet<Integer> marcados = FXCollections.observableSet();
    private final ObservableSet<Integer> bloqueados = FXCollections.observableSet();
    private final IntegerBinding cantidad = Bindings.size(marcados);

    public SeleccionMultiple(ToIntFunction<T> id) {
        this.id = id;
    }

    public boolean marcado(T t) {
        return marcados.contains(id.applyAsInt(t));
    }

    public boolean bloqueado(T t) {
        return bloqueados.contains(id.applyAsInt(t));
    }

    /** Marca o desmarca; las bloqueadas nunca se marcan. */
    public void marcar(T t, boolean si) {
        int k = id.applyAsInt(t);
        if (si && !bloqueados.contains(k)) {
            marcados.add(k);
        } else {
            marcados.remove(k);
        }
    }

    public void alternar(T t) {
        marcar(t, !marcado(t));
    }

    /** Marca todas las que se ven (p. ej. tras filtrar un grupo), menos las bloqueadas. */
    public void marcarTodos(Collection<? extends T> visibles) {
        for (T t : visibles) {
            marcar(t, true);
        }
    }

    /** Desmarca las que se ven (las ocultas por el filtro siguen marcadas). */
    public void desmarcarTodos(Collection<? extends T> visibles) {
        for (T t : visibles) {
            marcar(t, false);
        }
    }

    public void limpiar() {
        marcados.clear();
    }

    /** Ids bloqueados; desmarca los que estuvieran marcados. */
    public void setBloqueados(Set<Integer> ids) {
        bloqueados.clear();
        bloqueados.addAll(ids);
        marcados.removeAll(ids);
    }

    /** Las marcadas, en el orden de {@code todos} (las que ya no existan se ignoran). */
    public List<T> marcadas(Collection<? extends T> todos) {
        List<T> l = new ArrayList<>();
        for (T t : todos) {
            if (marcado(t)) {
                l.add(t);
            }
        }
        return l;
    }

    public ObservableSet<Integer> marcados() { return marcados; }
    public ObservableSet<Integer> bloqueados() { return bloqueados; }
    /** Cuántas hay marcadas. */
    public IntegerBinding cantidadProperty() { return cantidad; }
}
