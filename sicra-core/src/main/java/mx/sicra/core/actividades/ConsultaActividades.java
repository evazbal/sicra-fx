package mx.sicra.core.actividades;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Lo que muestra el selector de actividades.
 *
 * @param categorias  las del combo: admitidas y con al menos una actividad ofrecida, por nombre
 * @param actividades las ofrecidas, por nombre
 * @param paraAlta    categorías donde «Nueva…» puede crear (vacía si el alcance no permite alta)
 */
public record ConsultaActividades(AlcanceActividades alcance, List<Categoria> categorias, List<Actividad> actividades,
        List<Categoria> paraAlta) {

    public ConsultaActividades {
        categorias = List.copyOf(categorias);
        actividades = List.copyOf(actividades);
        paraAlta = List.copyOf(paraAlta);
    }

    /** Categoría de la actividad (entre las del combo), o {@code null}. */
    public Categoria categoriaDe(Actividad a) {
        return porId().get(a.idCategoria());
    }

    private Map<Integer, Categoria> porId() {
        return categorias.stream().collect(Collectors.toMap(Categoria::id, Function.identity()));
    }
}
