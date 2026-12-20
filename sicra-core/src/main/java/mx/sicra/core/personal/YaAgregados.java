package mx.sicra.core.personal;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Personas que la pantalla ya tiene, con el (o los) tipo(s) de salario con que ya están.
 *
 * <ul>
 * <li>{@link #sinRepetir}: una persona no puede estar dos veces (aplicación múltiple, actividades reportadas):
 * se ven «ya agregada» y no se pueden marcar.</li>
 * <li>{@link #conSalarios}: puede estar de nuevo con OTRO salario (p. ej. un segundo turno: eventos, gastos
 * distribuibles); con el MISMO salario se descarta al seleccionar.</li>
 * </ul>
 */
public record YaAgregados(Map<Integer, Set<Integer>> salariosPorEmpleado, boolean otroSalarioPermitido) {

    public static final YaAgregados NINGUNO = new YaAgregados(Map.of(), false);

    public YaAgregados {
        Map<Integer, Set<Integer>> copia = new HashMap<>();
        salariosPorEmpleado.forEach((k, v) -> copia.put(k, Set.copyOf(v)));
        salariosPorEmpleado = Map.copyOf(copia);
    }

    /** No se puede repetir a nadie. */
    public static YaAgregados sinRepetir(Collection<Integer> ids) {
        Map<Integer, Set<Integer>> m = new HashMap<>();
        ids.forEach(id -> m.put(id, Set.of()));
        return new YaAgregados(m, false);
    }

    /** Se puede repetir con otro salario. {@code salarios}: idEmpleado → idInsumos de salario que ya tiene. */
    public static YaAgregados conSalarios(Map<Integer, ? extends Collection<Integer>> salarios) {
        Map<Integer, Set<Integer>> m = new HashMap<>();
        salarios.forEach((k, v) -> m.put(k, Set.copyOf(v)));
        return new YaAgregados(m, true);
    }

    /** ¿Ya está en la pantalla? (se muestra «ya agregada»). */
    public boolean esta(int idEmpleado) {
        return salariosPorEmpleado.containsKey(idEmpleado);
    }

    /** ¿No se puede marcar? */
    public boolean bloqueado(int idEmpleado) {
        return !otroSalarioPermitido && esta(idEmpleado);
    }

    /** ¿Ya está con ese mismo salario? */
    public boolean mismoSalario(int idEmpleado, int idInsumo) {
        return salariosPorEmpleado.getOrDefault(idEmpleado, Set.of()).contains(idInsumo);
    }

    /** Ids que no se pueden marcar. */
    public Set<Integer> bloqueados() {
        return otroSalarioPermitido ? Set.of() : salariosPorEmpleado.keySet();
    }
}
