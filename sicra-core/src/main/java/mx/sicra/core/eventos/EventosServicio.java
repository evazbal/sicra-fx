package mx.sicra.core.eventos;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import mx.sicra.core.gastos.ConceptoGasto;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Eventos (actividades de campo por melga): FUENTE ÚNICA de las reglas de captura para la pantalla JavaFX y la de
 * Swing. Un solo «Guardar» graba la actividad con su mano de obra, insumos y aplicaciones en una transacción.
 */
public class EventosServicio {

    /** Lo guardado: la actividad como quedó, su captura, si fue alta y, si cambió, la boleta que se usó. */
    public record Guardada(ActividadMelga actividad, CapturaActividad captura, boolean nueva, String aviso) {
    }

    public static final int MAX_OBSERVACIONES = 255;

    private final EventosRepositorio repo;

    public EventosServicio() {
        this(new EventosDAO());
    }

    public EventosServicio(EventosRepositorio repo) {
        this.repo = repo;
    }

    public List<ActividadMelga> actividades(int idMelga) throws SQLException {
        return repo.actividades(idMelga);
    }

    public Optional<ActividadMelga> actividad(int id) throws SQLException {
        return repo.actividad(id);
    }

    public CapturaActividad captura(int id) throws SQLException {
        return repo.captura(id);
    }

    public int siguienteBoleta() throws SQLException {
        return repo.siguienteBoleta();
    }

    /**
     * Revisa la cabecera: fecha capturada y no futura; concepto del catálogo y activo (uno dado de baja solo si ya era
     * el de esta actividad); boleta de campo mayor a cero; observaciones de hasta 255 caracteres.
     */
    public static CabeceraActividad validar(CabeceraActividad c, Optional<ConceptoGasto> concepto,
            ActividadMelga anterior, LocalDate hoy) {
        if (c.fecha() == null) {
            throw new ErrorNegocio("Capture la fecha de la actividad.");
        }
        if (c.fecha().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha de la actividad no puede ser posterior a hoy: registre lo que ya se hizo "
                    + "en campo.");
        }
        if (c.idActividad() <= 0) {
            throw new ErrorNegocio("Elija la actividad.");
        }
        ConceptoGasto k = concepto.orElseThrow(() -> new ErrorNegocio("La actividad ya no existe en el catálogo."));
        boolean yaEra = anterior != null && anterior.idActividad() == k.id();
        if (!k.activo() && !yaEra) {
            throw new ErrorNegocio("«" + k.nombre() + "» está dada de baja en el catálogo.");
        }
        if (c.boleta() <= 0) {
            throw new ErrorNegocio("Capture el número de boleta de campo.");
        }
        if (c.observaciones().length() > MAX_OBSERVACIONES) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBSERVACIONES + " caracteres.");
        }
        return c;
    }

    /**
     * Revisa los renglones: no vacía; mano de obra con unidades &gt; 0 y sin repetir persona con el mismo salario;
     * insumos con cantidad &gt; 0 y con precio; los repartidos por Aplicación Múltiple no cambian de cantidad;
     * aplicaciones con unidades &gt; 0, sin repetir y con insumos.
     */
    public static CapturaActividad validar(CapturaActividad c, CapturaActividad anterior) {
        if (c.vacia()) {
            throw new ErrorNegocio("Capture al menos la mano de obra, un insumo o una aplicación.");
        }
        Set<String> personas = new HashSet<>();
        for (RenglonPersona p : c.personas()) {
            if (p.idPrecio() <= 0) {
                throw new ErrorNegocio("«" + p.nombre() + "» no tiene tarifa de salario: use «Cambiar salario».");
            }
            if (!(p.unidades() > 0)) {
                throw new ErrorNegocio("Las unidades de «" + p.nombre() + "» deben ser mayores a cero.");
            }
            if (!personas.add(p.idEmpleado() + "|" + p.idSalario())) {
                throw new ErrorNegocio("«" + p.nombre() + "» está dos veces con el salario «" + p.salario()
                        + "». Para un segundo turno use otro salario; si no, quite uno.");
            }
        }
        Map<Integer, Double> cantidadAntes = new HashMap<>();
        if (anterior != null) {
            for (RenglonInsumoCampo i : anterior.insumos()) {
                cantidadAntes.put(i.id(), i.cantidad());
            }
        }
        for (RenglonInsumoCampo i : c.insumos()) {
            if (i.idPrecio() <= 0) {
                throw new ErrorNegocio("«" + i.nombre() + "» no tiene precio: captúrelo en Precios de insumos.");
            }
            if (i.deAplicacionMultiple()) {
                Double antes = cantidadAntes.get(i.id());
                if (i.id() <= 0 || antes == null || antes != i.cantidad()) {
                    throw new ErrorNegocio("«" + i.nombre() + "» se repartió desde Aplicación Múltiple entre varias melgas: "
                            + "su cantidad se cambia ahí.");
                }
            } else if (!(i.cantidad() > 0)) {
                throw new ErrorNegocio("La cantidad de «" + i.nombre() + "» debe ser mayor a cero.");
            }
        }
        Set<Integer> apl = new HashSet<>();
        for (RenglonAplicacion a : c.aplicaciones()) {
            if (!(a.unidades() > 0)) {
                throw new ErrorNegocio("Las unidades de la aplicación «" + a.descripcion()
                        + "» deben ser mayores a cero.");
            }
            if (!apl.add(a.idAplicacion())) {
                throw new ErrorNegocio("La aplicación «" + a.descripcion() + "» ya está en la actividad.");
            }
            if (a.id() <= 0) {
                validarInsumos(a);
            }
        }
        return c;
    }

    private static void validarInsumos(RenglonAplicacion a) {
        if (a.insumos().isEmpty()) {
            throw new ErrorNegocio("La aplicación «" + a.descripcion() + "» no tiene insumos en el programa.");
        }
        for (RenglonInsumoCampo i : a.insumos()) {
            if (i.idPrecio() <= 0) {
                throw new ErrorNegocio("«" + i.nombre() + "» de la aplicación «" + a.descripcion()
                        + "» no tiene precio: captúrelo en Precios de insumos.");
            }
        }
    }

    /**
     * La aplicación lista para agregarse a la captura, con sus insumos (dosis × unidades, último precio).
     *
     * @param costo costo de una unidad, como lo da el selector de aplicaciones
     */
    public RenglonAplicacion aplicacion(int idAplicacion, String descripcion, double costo, double unidades)
            throws SQLException {
        if (!(unidades > 0)) {
            throw new ErrorNegocio("Capture las unidades aplicadas (mayores a cero).");
        }
        RenglonAplicacion a = new RenglonAplicacion(0, idAplicacion, descripcion, unidades, costo,
                repo.insumosDeAplicacion(idAplicacion, unidades));
        validarInsumos(a);
        return a;
    }

    /**
     * Guarda la actividad y sus renglones. {@code boletaSugerida}: la boleta es la que propuso la pantalla (si otro
     * usuario o el móvil la usó mientras tanto, se toma la siguiente y se avisa).
     */
    public Guardada guardar(int idMelga, int id, CabeceraActividad cab, CapturaActividad captura, LocalDate hoy,
            boolean boletaSugerida) throws SQLException {
        ActividadMelga anterior = null;
        CapturaActividad capturaAntes = null;
        if (id > 0) {
            anterior = repo.actividad(id).orElseThrow(() -> new ErrorNegocio("La actividad ya no existe."));
            capturaAntes = repo.captura(id);
        } else if (idMelga <= 0) {
            throw new ErrorNegocio("Elija la melga.");
        }
        validar(cab, repo.concepto(cab.idActividad()), anterior, hoy);
        validar(captura, capturaAntes);
        String aviso = "";
        int idGuardada = id;
        if (id > 0) {
            repo.actualizar(id, cab, captura);
        } else {
            int[] r = repo.crear(idMelga, cab, captura, boletaSugerida);
            idGuardada = r[0];
            if (r[1] != cab.boleta()) {
                aviso = "La boleta " + cab.boleta() + " ya la había usado otro usuario; se usó la " + r[1] + ".";
            }
        }
        int idFinal = idGuardada;
        ActividadMelga a = repo.actividad(idFinal)
                .orElseThrow(() -> new ErrorNegocio("No se encontró la actividad guardada."));
        return new Guardada(a, repo.captura(idFinal), id <= 0, aviso);
    }

    public ActividadMelga eliminar(int id) throws SQLException {
        ActividadMelga a = repo.actividad(id).orElseThrow(() -> new ErrorNegocio("La actividad ya no existe."));
        repo.eliminar(id);
        return a;
    }

    public int eliminarPorBoleta(int boleta) throws SQLException {
        if (boleta <= 0) {
            throw new ErrorNegocio("Capture el número de boleta de las actividades a eliminar.");
        }
        return repo.eliminarPorBoleta(boleta);
    }

    public int mover(List<Integer> ids, int idMelga) throws SQLException {
        if (ids.isEmpty()) {
            throw new ErrorNegocio("Elija las actividades a mover.");
        }
        if (idMelga <= 0) {
            throw new ErrorNegocio("Elija la melga destino.");
        }
        return repo.mover(ids, idMelga);
    }
}
