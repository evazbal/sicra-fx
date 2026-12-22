package mx.sicra.core.gastos;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Gastos Distribuibles: lista, alta, cambio y baja de los gastos con su reparto a lotes (FUENTE ÚNICA de las reglas
 * para la pantalla JavaFX y la de Swing). Las órdenes de servicio de Maquinaria (folio M-) se ven aquí pero solo se
 * cambian en Maquinaria, con sus propias reglas.
 */
public class ActividadesServicio {

    /** Lo guardado: la actividad como quedó, si fue alta y los días que el reparto tuvo que omitir. */
    public record Guardada(ActividadDistribuible actividad, boolean nueva, List<AvisoReparto> avisos) {
    }

    private final ActividadesRepositorio repo;
    private final GastosServicio gastos;

    public ActividadesServicio() {
        this(new ActividadesDAO(), new GastosServicio());
    }

    public ActividadesServicio(ActividadesRepositorio repo, GastosServicio gastos) {
        this.repo = repo;
        this.gastos = gastos;
    }

    public List<ActividadDistribuible> actividades(int idEmpresa, LocalDate desde, LocalDate hasta)
            throws SQLException {
        if (desde != null && hasta != null && hasta.isBefore(desde)) {
            throw new ErrorNegocio("El final del periodo es anterior al inicio.");
        }
        return repo.actividades(idEmpresa, desde, hasta);
    }

    public Optional<ActividadDistribuible> actividad(int id) throws SQLException {
        return repo.actividad(id);
    }

    public List<LoteConGasto> lotesConGastos(int idEmpresa) throws SQLException {
        return repo.lotesConGastos(idEmpresa);
    }

    /** Aviso para una orden de Maquinaria: dónde se cambia. */
    public static String avisoOrden(ActividadDistribuible a) {
        return "Este gasto es el costo de la orden de servicio " + a.folio()
                + (a.equipo().isEmpty() ? "" : " (" + a.equipo() + ")")
                + "; se cambia en Maquinaria → Órdenes de servicio.";
    }

    /**
     * Revisa la cabecera: fecha capturada y no futura; concepto del catálogo con categoría distribuible y activo (uno
     * dado de baja solo si ya era el de esta actividad).
     */
    public static CabeceraGasto validar(CabeceraGasto c, Optional<ConceptoGasto> concepto,
            ActividadDistribuible anterior, LocalDate hoy) {
        if (c.fecha() == null) {
            throw new ErrorNegocio("Capture la fecha del gasto.");
        }
        if (c.fecha().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha del gasto no puede ser posterior a hoy: registre el gasto cuando ocurra.");
        }
        if (c.idActividad() <= 0) {
            throw new ErrorNegocio("Elija el concepto del gasto.");
        }
        ConceptoGasto k = concepto.orElseThrow(() -> new ErrorNegocio("El concepto ya no existe en el catálogo."));
        if (!k.distribuible()) {
            throw new ErrorNegocio("«" + k.nombre() + "» no es de una categoría distribuible.");
        }
        boolean yaEra = anterior != null && anterior.idActividad() == k.id();
        if (!k.activo() && !yaEra) {
            throw new ErrorNegocio("«" + k.nombre() + "» está dado de baja en el catálogo.");
        }
        return c;
    }

    /**
     * Guarda cabecera, renglones y reparto juntos (todo o nada). Sin renglones no se guarda; sin lotes en producción en
     * la fecha tampoco (lo dice el reparto).
     *
     * @param id 0 = alta (el folio D- lo asigna el sistema)
     */
    public Guardada guardar(int idEmpresa, int id, CabeceraGasto cabecera, GastoActividad gasto, LocalDate hoy)
            throws SQLException {
        ActividadDistribuible anterior = null;
        if (id != 0) {
            anterior = repo.actividad(id).orElseThrow(() -> new ErrorNegocio("El gasto ya no existe."));
            if (anterior.deMaquinaria()) {
                throw new ErrorNegocio(avisoOrden(anterior));
            }
        }
        CabeceraGasto c = validar(cabecera, repo.concepto(cabecera.idActividad()), anterior, hoy);
        if (gasto == null || gasto.vacio()) {
            throw new ErrorNegocio("Capture al menos un gasto: mano de obra, insumo o servicio.");
        }
        var p = gastos.preparar(idEmpresa, c.fecha(), gasto);
        int guardado = id;
        if (id == 0) {
            guardado = repo.crear(idEmpresa, c, p.gasto(), p.reparto().filas());
        } else {
            repo.actualizar(id, c, p.gasto(), p.reparto().filas());
        }
        ActividadDistribuible a = repo.actividad(guardado)
                .orElseThrow(() -> new SQLException("No se encontró el gasto guardado."));
        return new Guardada(a, id == 0, p.reparto().avisos());
    }

    /**
     * Vuelve a repartir lo ya guardado con la fecha que tiene (p. ej. un gasto «sin repartir»). Si sus renglones no
     * pasan las reglas (un importe en cero), lo dice: hay que corregir la captura.
     */
    public Guardada repartirDeNuevo(int idEmpresa, int id) throws SQLException {
        ActividadDistribuible a = repo.actividad(id).orElseThrow(() -> new ErrorNegocio("El gasto ya no existe."));
        if (a.deMaquinaria()) {
            throw new ErrorNegocio(avisoOrden(a));
        }
        if (a.gasto().vacio()) {
            throw new ErrorNegocio("El gasto " + a.folio() + " no tiene renglones que repartir.");
        }
        Reparto r = gastos.guardar(idEmpresa, id, a.fecha(), a.gasto());
        return new Guardada(repo.actividad(id).orElse(a), false, r.avisos());
    }

    /** Borra el gasto con sus renglones y su reparto. Devuelve lo borrado (para la auditoría). */
    public ActividadDistribuible eliminar(int id) throws SQLException {
        ActividadDistribuible a = repo.actividad(id).orElseThrow(() -> new ErrorNegocio("El gasto ya no existe."));
        if (a.deMaquinaria()) {
            throw new ErrorNegocio(avisoOrden(a));
        }
        repo.eliminar(id);
        return a;
    }
}
