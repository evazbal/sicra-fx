package mx.sicra.core.gastos;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * FUENTE ÚNICA del reparto de un gasto distribuible entre los lotes (Gastos Distribuibles y órdenes de Maquinaria).
 * Misma aritmética que el módulo desde su origen:
 * <ul>
 * <li>la proporción de cada lote es su superficie entre la de todos los lotes vigentes ese día;</li>
 * <li>el importe del lote es {@code importe × proporción}, redondeado a 4 decimales;</li>
 * <li>mano de obra e insumos se reparten en la fecha de la actividad (la mano de obra registra la cantidad completa en
 * cada lote; el insumo, la parte del lote);</li>
 * <li>los servicios se reparten día por día de su rango, entre los días con lotes vigentes.</li>
 * </ul>
 * Un gasto que no se puede repartir (ningún lote vigente) se rechaza: no se perdería en el costo de ningún lote.
 */
public final class RepartoGasto {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private RepartoGasto() {
    }

    /** Redondeo a 4 decimales, criterio histórico del reparto. */
    public static double redondear4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    /** Lotes vigentes en la fecha con su proporción de superficie (vacío si no hay superficie). */
    public static Map<Integer, double[]> proporciones(List<LoteVigencia> lotes, LocalDate fecha) {
        Map<Integer, double[]> m = new LinkedHashMap<>();
        double total = 0;
        for (LoteVigencia l : lotes) {
            if (l.superficie() > 0 && l.vigente(fecha)) {
                m.merge(l.idLote(), new double[]{l.superficie(), 0}, (a, b) -> new double[]{a[0] + b[0], 0});
                total += l.superficie();
            }
        }
        if (total <= 0) {
            return Map.of();
        }
        for (double[] v : m.values()) {
            v[1] = v[0] / total;
        }
        return m;
    }

    public static Reparto repartir(LocalDate fechaActividad, GastoActividad g, List<LoteVigencia> lotes) {
        List<FilaReparto> filas = new ArrayList<>();
        List<AvisoReparto> avisos = new ArrayList<>();
        if (!g.manoObra().isEmpty() || !g.insumos().isEmpty()) {
            Map<Integer, double[]> p = proporciones(lotes, fechaActividad);
            if (p.isEmpty()) {
                throw new ErrorNegocio("No hay lotes en producción el " + FECHA.format(fechaActividad)
                        + " para repartir la mano de obra y los insumos. Revise la fecha, o la apertura y el cierre "
                        + "de los lotes.");
            }
            for (RenglonManoObra r : g.manoObra()) {
                for (var e : p.entrySet()) {
                    filas.add(new FilaReparto(fechaActividad, e.getKey(), TipoGasto.MANO_OBRA, r.idEmpleado(),
                            r.unidades(), r.tarifa(), redondear4(r.importe() * e.getValue()[1]), e.getValue()[1]));
                }
            }
            for (RenglonInsumo r : g.insumos()) {
                for (var e : p.entrySet()) {
                    filas.add(new FilaReparto(fechaActividad, e.getKey(), TipoGasto.INSUMO, r.idInsumo(),
                            r.cantidad() * e.getValue()[1], r.precio(), redondear4(r.importe() * e.getValue()[1]),
                            e.getValue()[1]));
                }
            }
        }
        for (RenglonServicio r : g.servicios()) {
            Map<LocalDate, Map<Integer, double[]>> dias = new LinkedHashMap<>();
            List<LocalDate> omitidos = new ArrayList<>();
            for (LocalDate d = r.inicio(); !d.isAfter(r.fin()); d = d.plusDays(1)) {
                Map<Integer, double[]> p = proporciones(lotes, d);
                if (p.isEmpty()) {
                    omitidos.add(d);
                } else {
                    dias.put(d, p);
                }
            }
            if (dias.isEmpty()) {
                throw new ErrorNegocio("El servicio «" + r.nombre() + "» no tiene lotes en producción entre el "
                        + FECHA.format(r.inicio()) + " y el " + FECHA.format(r.fin()) + ": revise sus fechas.");
            }
            double porDia = r.importe() / dias.size();
            for (var d : dias.entrySet()) {
                for (var e : d.getValue().entrySet()) {
                    filas.add(new FilaReparto(d.getKey(), e.getKey(), TipoGasto.SERVICIO, r.idServicio(), r.cantidad(),
                            r.costo(), redondear4(porDia * e.getValue()[1]), e.getValue()[1]));
                }
            }
            if (!omitidos.isEmpty()) {
                avisos.add(new AvisoReparto(r.nombre(), omitidos));
            }
        }
        return new Reparto(filas, avisos);
    }
}
