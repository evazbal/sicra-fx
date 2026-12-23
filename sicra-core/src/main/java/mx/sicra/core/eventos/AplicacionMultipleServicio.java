package mx.sicra.core.eventos;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.MelgasSeleccionDAO;
import mx.sicra.core.melgas.MelgasSeleccionRepositorio;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Aplicación Múltiple: la misma actividad (aplicación del programa, mano de obra y/o insumos a mano) hecha en varias
 * melgas del lote con una sola boleta. Las reglas de la captura son las de {@link EventosServicio}; aquí, además, las
 * de las melgas y el reparto ({@link RepartoMultiple}, por plantas).
 */
public class AplicacionMultipleServicio {

    /** Lo dado de alta: una actividad por melga (mismo orden que los destinos), la boleta usada y el aviso. */
    public record Procesada(List<Integer> ids, int boleta, String aviso, List<CapturaActividad> capturas) {
        public Procesada {
            ids = List.copyOf(ids);
            capturas = List.copyOf(capturas);
        }
    }

    private final EventosRepositorio eventos;
    private final MelgasSeleccionRepositorio melgas;

    public AplicacionMultipleServicio() {
        this(new EventosDAO(), new MelgasSeleccionDAO());
    }

    public AplicacionMultipleServicio(EventosRepositorio eventos, MelgasSeleccionRepositorio melgas) {
        this.eventos = eventos;
        this.melgas = melgas;
    }

    /**
     * Melgas del lote que se pueden elegir: las reales y la DISTRIBUIBLE (la implícita solo si el lote no se
     * subdivide).
     */
    public List<MelgaElegible> melgas(int idLote) throws SQLException {
        List<MelgaElegible> todas = melgas.listar(idLote, true);
        boolean hayReales = todas.stream().anyMatch(m -> !m.implicita());
        return todas.stream().filter(m -> !hayReales || !m.implicita()).toList();
    }

    public int siguienteBoleta() throws SQLException {
        return eventos.siguienteBoleta();
    }

    /** La aplicación del programa con sus insumos (último precio), para las unidades TOTALES. */
    public RenglonAplicacion aplicacion(int idAplicacion, String descripcion, double costo, double unidades)
            throws SQLException {
        return new EventosServicio(eventos).aplicacion(idAplicacion, descripcion, costo, unidades);
    }

    /**
     * Revisa las melgas elegidas: al menos una, sin repetir, porcentaje de 1 a 100, con plantas, todas del lote; la
     * DISTRIBUIBLE solo sola (ya representa a todo el lote). Devuelve las melgas en el orden de los destinos.
     */
    public static List<MelgaElegible> validarDestinos(List<DestinoMultiple> destinos, List<MelgaElegible> delLote) {
        if (destinos.isEmpty()) {
            throw new ErrorNegocio("Marque las melgas donde se hizo la actividad.");
        }
        Map<Integer, MelgaElegible> porId = new HashMap<>();
        delLote.forEach(m -> porId.put(m.id(), m));
        Set<Integer> vistas = new HashSet<>();
        List<MelgaElegible> l = new ArrayList<>();
        for (DestinoMultiple d : destinos) {
            MelgaElegible m = porId.get(d.idMelga());
            if (m == null) {
                throw new ErrorNegocio("Una de las melgas ya no está activa en el lote: vuelva a abrir la pantalla.");
            }
            if (!vistas.add(m.id())) {
                throw new ErrorNegocio("La melga «" + m.nombre() + "» está dos veces.");
            }
            if (d.porcentaje() < 1 || d.porcentaje() > 100) {
                throw new ErrorNegocio("El porcentaje trabajado de «" + m.nombre() + "» debe ser de 1 a 100.");
            }
            if (m.plantas() <= 0) {
                throw new ErrorNegocio("La melga «" + m.nombre() + "» no tiene plantas registradas: no se puede "
                        + "repartir. Corrija sus plantas en Lotes.");
            }
            l.add(m);
        }
        if (l.size() > 1 && l.stream().anyMatch(MelgaElegible::distribuible)) {
            throw new ErrorNegocio("La melga DISTRIBUIBLE ya representa a todo el lote: márquela sola, o marque solo "
                    + "melgas reales.");
        }
        return l;
    }

    /**
     * Revisa la captura TOTAL (la de {@link EventosServicio}) y que un insumo a mano no esté dos veces; como mucho
     * una aplicación del programa.
     */
    public static CapturaActividad validarCaptura(CapturaActividad total) {
        EventosServicio.validar(total, null);
        Set<Integer> insumos = new HashSet<>();
        for (RenglonInsumoCampo i : total.insumos()) {
            if (!insumos.add(i.idInsumo())) {
                throw new ErrorNegocio("«" + i.nombre() + "» está dos veces: sume las cantidades en un renglón.");
            }
            if (i.fraccion() != 1.0) {
                throw new IllegalArgumentException("Los insumos a mano llevan su cantidad total (fracción 1)");
            }
        }
        if (total.aplicaciones().size() > 1) {
            throw new ErrorNegocio("Aplicación Múltiple registra una sola aplicación del programa a la vez.");
        }
        return total;
    }

    /**
     * Da de alta la actividad en cada melga con su parte (por plantas), todo en una transacción y con la misma boleta.
     *
     * @param total          personas con sus unidades totales, insumos a mano con su cantidad total, y la aplicación
     *                       con sus unidades totales
     * @param boletaSugerida la boleta es la que propuso la pantalla (si otro la usó mientras tanto, la siguiente)
     */
    public Procesada procesar(int idLote, CabeceraActividad cab, List<DestinoMultiple> destinos,
            CapturaActividad total, LocalDate hoy, boolean boletaSugerida) throws SQLException {
        EventosServicio.validar(cab, eventos.concepto(cab.idActividad()), null, hoy);
        validarCaptura(total);
        List<MelgaElegible> elegidas = validarDestinos(destinos, melgas(idLote));
        List<Double> equivalentes = new ArrayList<>();
        for (int i = 0; i < destinos.size(); i++) {
            equivalentes.add(RepartoMultiple.plantasEquivalentes(elegidas.get(i).plantas(),
                    destinos.get(i).porcentaje()));
        }
        List<CapturaActividad> capturas = RepartoMultiple.repartir(total, RepartoMultiple.fracciones(equivalentes));
        EventosRepositorio.Altas a = eventos.crearVarias(elegidas.stream().map(MelgaElegible::id).toList(), cab,
                capturas, boletaSugerida);
        String aviso = a.boleta() == cab.boleta() ? ""
                : "La boleta " + cab.boleta() + " ya la había usado otro usuario; se usó la " + a.boleta() + ".";
        return new Procesada(a.ids(), a.boleta(), aviso, capturas);
    }
}
