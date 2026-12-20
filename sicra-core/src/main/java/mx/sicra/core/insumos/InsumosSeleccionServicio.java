package mx.sicra.core.insumos;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del selector de insumos (PLAN_MIGRACION_JAVAFX «Diseño del Selector de insumos», 21-dic-2026):
 * solo activos; solo las categorías que admite la pantalla; sin precio = visible pero no elegible donde se
 * guarda costo ({@code requierePrecio}).
 */
public class InsumosSeleccionServicio {

    private final InsumosSeleccionRepositorio repo;

    public InsumosSeleccionServicio() {
        this(new InsumosSeleccionDAO());
    }

    public InsumosSeleccionServicio(InsumosSeleccionRepositorio repo) {
        this.repo = repo;
    }

    public List<InsumoElegible> listar(ConsultaInsumos consulta) throws SQLException {
        return repo.listar(consulta);
    }

    public List<Almacen> almacenes(int idEmpresa) throws SQLException {
        return idEmpresa > 0 ? repo.almacenes(idEmpresa) : List.of();
    }

    /**
     * Categorías desde el filtro de las pantallas Swing («'COMBUSTIBLES','SERVICIOS'»); vacío o {@code null} =
     * todas (lista vacía).
     */
    public static List<String> categorias(String filtroSwing) {
        if (filtroSwing == null || filtroSwing.isBlank()) {
            return List.of();
        }
        List<String> l = new ArrayList<>();
        for (String parte : filtroSwing.split(",")) {
            String c = parte.trim().replace("'", "").trim().toUpperCase(Locale.ROOT);
            if (!c.isEmpty() && !l.contains(c)) {
                l.add(c);
            }
        }
        return l;
    }

    /** Las categorías que de verdad tienen insumos en la lista, en orden alfabético (para el combo). */
    public static List<String> categoriasPresentes(Collection<InsumoElegible> insumos) {
        TreeSet<String> s = new TreeSet<>();
        insumos.forEach(i -> {
            if (!i.categoria().isBlank()) {
                s.add(i.categoria());
            }
        });
        return List.copyOf(s);
    }

    /** Categorías que no llevan inventario (su existencia no significa nada). */
    static final java.util.Set<String> SIN_INVENTARIO = java.util.Set.of("MANO DE OBRA", "SERVICIOS", "MAQUILAS");

    /** ¿La categoría lleva inventario? (mano de obra, servicios y maquilas no). */
    public static boolean inventariable(String categoria) {
        return categoria == null || !SIN_INVENTARIO.contains(categoria.trim().toUpperCase(Locale.ROOT));
    }

    /** ¿Se puede marcar? Sin precio solo donde no se guarda costo. */
    public static boolean elegible(InsumoElegible i, boolean requierePrecio) {
        return !requierePrecio || i.tienePrecio();
    }

    /** Valida lo marcado: al menos uno y todos elegibles. */
    public static List<InsumoElegible> seleccion(Collection<InsumoElegible> marcados, boolean requierePrecio) {
        List<InsumoElegible> l = marcados.stream().distinct().filter(i -> elegible(i, requierePrecio)).toList();
        if (l.isEmpty()) {
            throw new ErrorNegocio("Marque al menos un insumo.");
        }
        return l;
    }
}
