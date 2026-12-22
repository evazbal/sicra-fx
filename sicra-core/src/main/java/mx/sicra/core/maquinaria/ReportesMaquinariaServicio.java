package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Datos de los reportes de Maquinaria (RP-123 costo por equipo, RP-124 orden, RP-125 detalle, RP-128 costo por
 * hora/km, RP-129 preventivo vs correctivo). Los importes salen de los renglones del gasto
 * ({@code GastoActividad}, los mismos con que se guarda y reparte la orden) y el uso de la serie de lecturas: los
 * reportes Swing y JavaFX no repiten cálculos.
 */
public class ReportesMaquinariaServicio {

    private final MaquinariaRepositorio equipos;
    private final OrdenesRepositorio ordenes;
    private final LecturasRepositorio lecturas;

    public ReportesMaquinariaServicio() {
        this(new MaquinariaDAO(), new OrdenesDAO(), new LecturasDAO());
    }

    public ReportesMaquinariaServicio(MaquinariaRepositorio equipos, OrdenesRepositorio ordenes,
            LecturasRepositorio lecturas) {
        this.equipos = equipos;
        this.ordenes = ordenes;
        this.lecturas = lecturas;
    }

    /** Periodo obligatorio y en orden. */
    public static void validarPeriodo(LocalDate inicio, LocalDate fin) {
        if (inicio == null || fin == null) {
            throw new ErrorNegocio("Indique la fecha inicial y la final del periodo.");
        }
        if (inicio.isAfter(fin)) {
            throw new ErrorNegocio("La fecha inicial no puede ser posterior a la final.");
        }
    }

    /** Órdenes del periodo con sus servicios y su gasto, por fecha y folio. */
    public List<CostoOrden> ordenes(int idEmpresa, LocalDate inicio, LocalDate fin) throws SQLException {
        validarPeriodo(inicio, fin);
        List<CostoOrden> l = new ArrayList<>();
        for (OrdenServicio o : ordenes.ordenesDeEmpresa(idEmpresa, inicio, fin)) {
            l.add(new CostoOrden(o, ordenes.lineas(o.id()), ordenes.gasto(o.id())));
        }
        return l;
    }

    /** Una orden con sus servicios y su gasto (boleta RP-124). */
    public Optional<CostoOrden> orden(int idOrden) throws SQLException {
        Optional<OrdenServicio> o = ordenes.orden(idOrden);
        if (o.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new CostoOrden(o.get(), ordenes.lineas(idOrden), ordenes.gasto(idOrden)));
    }

    /** Equipos con órdenes en el periodo, por No. económico, con su uso del medidor en ese periodo. */
    public List<CostoEquipo> porEquipo(int idEmpresa, LocalDate inicio, LocalDate fin) throws SQLException {
        Map<Integer, List<CostoOrden>> porId = new LinkedHashMap<>();
        for (CostoOrden c : ordenes(idEmpresa, inicio, fin)) {
            porId.computeIfAbsent(c.orden().idMaquinaria(), k -> new ArrayList<>()).add(c);
        }
        Map<Integer, List<Lectura>> lect = lecturas.lecturasDeEmpresa(idEmpresa);
        List<CostoEquipo> l = new ArrayList<>();
        for (Equipo e : equipos.equipos(idEmpresa)) {
            List<CostoOrden> os = porId.get(e.id());
            if (os == null) {
                continue;
            }
            Double uso = !e.datos().unidad().llevaLecturas() ? null
                    : new SerieLecturas(lect.getOrDefault(e.id(), List.of())).usoEntre(inicio, fin);
            l.add(new CostoEquipo(e, os, uso));
        }
        l.sort(Comparator.comparing(c -> c.equipo().noEconomico(), String.CASE_INSENSITIVE_ORDER));
        return l;
    }
}
