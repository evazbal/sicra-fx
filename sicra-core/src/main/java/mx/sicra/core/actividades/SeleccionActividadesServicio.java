package mx.sicra.core.actividades;

import java.sql.SQLException;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Selector de actividades: qué se ofrece en cada pantalla ({@link AlcanceActividades}) y alta rápida
 * («Nueva…») con las mismas reglas del catálogo.
 */
public class SeleccionActividadesServicio {

    private static final Collator ORDEN = Collator.getInstance(Locale.of("es", "MX"));

    private final CategoriasServicio catalogo;

    public SeleccionActividadesServicio() {
        this(new CategoriasServicio());
    }

    public SeleccionActividadesServicio(CategoriasServicio catalogo) {
        this.catalogo = catalogo;
    }

    public ConsultaActividades consultar(AlcanceActividades alcance) throws SQLException {
        List<Categoria> todas = catalogo.categorias();
        Map<Integer, Categoria> porId = todas.stream().collect(Collectors.toMap(Categoria::id, Function.identity()));
        List<Actividad> ofrecidas = catalogo.actividades().stream()
                .filter(a -> alcance.admite(a, porId.get(a.idCategoria())))
                .sorted(Comparator.comparing(Actividad::nombre, ORDEN).thenComparing(Actividad::categoria, ORDEN))
                .toList();
        Set<Integer> conActividades = ofrecidas.stream().map(Actividad::idCategoria).collect(Collectors.toSet());
        Comparator<Categoria> porNombre = Comparator.comparing(Categoria::nombre, ORDEN);
        List<Categoria> combo = todas.stream().filter(c -> conActividades.contains(c.id())).sorted(porNombre).toList();
        List<Categoria> paraAlta = todas.stream().filter(alcance::admiteAlta).sorted(porNombre).toList();
        return new ConsultaActividades(alcance, combo, ofrecidas, paraAlta);
    }

    /** Alta desde el selector: la categoría debe estar entre las permitidas de la pantalla. */
    public Actividad crear(AlcanceActividades alcance, DatosActividad capturado) throws SQLException {
        DatosActividad d = CategoriasServicio.validar(capturado);
        if (!alcance.permiteAlta()) {
            throw new ErrorNegocio("Aquí no se dan de alta actividades: hágalo en Categorías de inversión.");
        }
        Categoria c = catalogo.categorias().stream().filter(x -> x.id() == d.idCategoria()).findFirst()
                .orElseThrow(() -> new ErrorNegocio("La categoría ya no existe."));
        if (alcance.soloDistribuibles() && !c.distribuible()) {
            throw new ErrorNegocio("Aquí solo se usan actividades de categorías distribuibles; "
                    + c.nombre() + " no lo es.");
        }
        return catalogo.crearActividad(d);
    }
}
