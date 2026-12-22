package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import mx.sicra.core.gastos.AvisoReparto;
import mx.sicra.core.gastos.GastoActividad;
import mx.sicra.core.gastos.GastosServicio;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Órdenes de servicio de Maquinaria (FUENTE ÚNICA para MaquinariaUI y la pantalla JavaFX): la orden, sus servicios y
 * su costo se guardan juntos y el costo se reparte a los lotes con {@link GastosServicio}.
 */
public class OrdenesServicio {

    /** Resultado de guardar: la orden como quedó y los días omitidos del reparto de servicios. */
    public record Guardada(OrdenServicio orden, boolean nueva, List<AvisoReparto> avisos) {
    }

    private final MaquinariaRepositorio equipos;
    private final OrdenesRepositorio repo;
    private final GastosServicio gastos;
    private final LecturasServicio lecturas;

    public OrdenesServicio() {
        this(new MaquinariaDAO(), new OrdenesDAO(), new GastosServicio(), new LecturasServicio());
    }

    public OrdenesServicio(MaquinariaRepositorio equipos, OrdenesRepositorio repo, GastosServicio gastos,
            LecturasServicio lecturas) {
        this.equipos = equipos;
        this.repo = repo;
        this.gastos = gastos;
        this.lecturas = lecturas;
    }

    public List<OrdenServicio> ordenes(int idMaquinaria) throws SQLException {
        return repo.ordenes(idMaquinaria);
    }

    public List<LineaOrden> lineas(int idOrden) throws SQLException {
        return repo.lineas(idOrden);
    }

    public GastoActividad gasto(int idOrden) throws SQLException {
        return repo.gasto(idOrden);
    }

    public java.util.Optional<ActividadCosto> actividadCosto(int idEmpresa) throws SQLException {
        return repo.actividadCosto(idEmpresa);
    }

    public void configurarActividadCosto(int idEmpresa, int idActividades) throws SQLException {
        repo.guardarActividadCosto(idEmpresa, idActividades);
    }

    /**
     * Revisa la cabecera y los servicios. {@code lineasActuales}: los servicios que la orden ya tenía (pueden seguir
     * aunque hoy estén inactivos en el catálogo).
     */
    DatosOrden validar(Equipo e, DatosOrden d, List<LineaOrden> lineasActuales, LocalDate hoy) throws SQLException {
        if (d.fecha() == null) {
            throw new ErrorNegocio("Capture la fecha de la orden.");
        }
        if (d.fecha().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha de la orden no puede ser futura.");
        }
        if (d.tipo() == null) {
            throw new ErrorNegocio("Elija si la orden es preventiva o correctiva.");
        }
        String obs = d.observaciones() == null ? "" : d.observaciones().trim().replaceAll("\\s+", " ");
        if (obs.length() > 255) {
            throw new ErrorNegocio("Las observaciones pasan de 255 caracteres.");
        }
        if (d.servicios().isEmpty()) {
            throw new ErrorNegocio("Agregue al menos un servicio a la orden.");
        }
        Set<Integer> vistos = new HashSet<>();
        Set<Integer> previos = new HashSet<>();
        lineasActuales.forEach(l -> previos.add(l.idServicio()));
        for (int id : d.servicios()) {
            ServicioMtto s = equipos.servicio(id).orElseThrow(() -> new ErrorNegocio("Un servicio de la orden ya no "
                    + "existe en el catálogo."));
            if (!vistos.add(id)) {
                throw new ErrorNegocio("«" + s.nombre() + "» está dos veces en la orden.");
            }
            if (!s.activo() && !previos.contains(id)) {
                throw new ErrorNegocio("«" + s.nombre() + "» está inactivo en el catálogo.");
            }
        }
        Double lectura = null;
        if (e.datos().unidad().llevaLecturas()) {
            if (d.lectura() == null) {
                throw new ErrorNegocio("Capture la lectura del " + e.datos().unidad().etiqueta().toLowerCase()
                        + " al hacer el servicio: con ella se cuenta el siguiente.");
            }
            RevisionLectura r = lecturas.serie(e.id()).revisar(d.fecha(), d.lectura(), e.datos().unidad(), hoy);
            if (!r.valida()) {
                throw new ErrorNegocio("Lectura: " + r.error());
            }
            lectura = SerieLecturas.redondear(d.lectura());
        }
        return new DatosOrden(d.fecha(), lectura, d.tipo(), obs, d.servicios());
    }

    /**
     * Guarda la orden con su costo (nueva si {@code idOrden} es 0). La lectura se registra también en Lecturas.
     */
    public Guardada guardar(int idEmpresa, int idOrden, int idMaquinaria, DatosOrden datos, GastoActividad gasto,
            LocalDate hoy) throws SQLException {
        Equipo e = equipos.equipo(idMaquinaria).orElseThrow(() -> new ErrorNegocio("El equipo ya no existe."));
        OrdenServicio actual = null;
        List<LineaOrden> lineas = List.of();
        if (idOrden != 0) {
            actual = repo.orden(idOrden).orElseThrow(() -> new ErrorNegocio("La orden ya no existe."));
            if (actual.idMaquinaria() != idMaquinaria) {
                throw new ErrorNegocio("La orden es de otro equipo.");
            }
            lineas = repo.lineas(idOrden);
        } else if (e.deBaja()) {
            throw new ErrorNegocio(e.etiqueta() + " está dado de baja: no se le abren órdenes.");
        }
        DatosOrden d = validar(e, datos, lineas, hoy);
        var p = gastos.preparar(idEmpresa, d.fecha(), gasto);
        int id = idOrden;
        if (idOrden == 0) {
            ActividadCosto act = repo.actividadCosto(idEmpresa).filter(ActividadCosto::activa).orElseThrow(
                    () -> new ErrorNegocio("Configure primero la actividad de costo de Maquinaria (la actividad "
                            + "distribuible con la que se registra el costo de las órdenes)."));
            id = repo.crear(idEmpresa, act.id(), idMaquinaria, d, p.gasto(), p.reparto().filas());
        } else {
            repo.actualizar(idOrden, idMaquinaria, d, p.gasto(), p.reparto().filas());
        }
        if (d.lectura() != null && !e.deBaja()) {
            var serie = lecturas.serie(idMaquinaria);
            boolean igual = serie.del(d.fecha()).map(l -> l.valor() == d.lectura()).orElse(false);
            if (!igual) {
                lecturas.registrar(idMaquinaria, d.fecha(), d.lectura(), hoy);
            }
        }
        OrdenServicio o = repo.orden(id).orElseThrow(() -> new SQLException("No se encontró la orden guardada"));
        return new Guardada(o, idOrden == 0, p.reparto().avisos());
    }

    /** Borra la orden con sus servicios y su costo. Las lecturas registradas se conservan (son del equipo). */
    public OrdenServicio eliminar(int idOrden) throws SQLException {
        OrdenServicio o = repo.orden(idOrden).orElseThrow(() -> new ErrorNegocio("La orden ya no existe."));
        repo.eliminar(idOrden);
        return o;
    }
}
