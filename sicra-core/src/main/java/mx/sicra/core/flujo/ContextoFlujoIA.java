package mx.sicra.core.flujo;

import mx.sicra.core.flujo.FlujoEfectivoLogica.FilaFlujo;
import mx.sicra.core.flujo.FlujoEfectivoServicio.Resultado;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Arma el contexto financiero del Flujo de Efectivo (escenario activo) para la interpretación de IA
 * (asesor contable/financiero). Sigue el patrón de los demás {@code ContextoXxxIA}: SiCRA calcula aquí
 * las CIFRAS DURAS (la IA solo las interpreta y recomienda), y produce (1) un objeto {@link Metricas}
 * reutilizable por el PDF/verificación y (2) un texto de contexto para el prompt.
 *
 * <p>Se construye por bloques de análisis: A) liquidez/capital de trabajo, B) rentabilidad/equilibrio,
 * C) sensibilidad, D) financiamiento, E) priorización del gasto. (Se van agregando por fases.)</p>
 */
public final class ContextoFlujoIA {

    private ContextoFlujoIA() {}

    private static final DecimalFormat DF_MONEY = new DecimalFormat("#,##0");
    private static final DateTimeFormatter DF_FECHA = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    /** Cifras duras calculadas por SiCRA (no por la IA). Se amplía por fase (B/C/D/E). */
    public static final class Metricas {
        // Encabezado del escenario
        public String escenario = "";
        public String moneda = "MXN";
        public String periodicidad = "";
        public LocalDate desde, hasta;
        public double saldoInicial;

        // --- A. Liquidez / capital de trabajo ---
        public double totalEntradas, totalSalidas, flujoNetoCiclo, saldoFinal;
        public double valle;                 // mínimo saldo acumulado del ciclo
        public LocalDate valleFecha;         // periodo del valle
        public double capitalTrabajoPico;    // = max(0, -valle): capital que falta en el peor momento
        public int periodosNegativos;
        public LocalDate primerNegativo, ultimoNegativo;
        public int diasDeficit;              // duración del hueco (primer negativo → recuperación/fin)
        public LocalDate recuperacionFecha;  // primer periodo con saldo>=0 tras el déficit
        public LocalDate equilibrioSostenidoFecha; // inicio de la última racha saldo>=0 hasta el fin
        public double gastoPromedioPeriodo;
        public double runwayPeriodos;        // saldo inicial / gasto promedio por periodo

        // --- B. Rentabilidad / punto de equilibrio ---
        public double costoTotal, ingresoTotal, ingresoCosecha, margen, margenPct;
        public boolean hayDatosRentabilidad;
        public double unidadesVendibles;     // netas de merma
        public double precioPromedio;        // $/unidad de venta (ponderado)
        public double breakEvenPrecioUnidad; // costo total / unidades = precio mínimo para no perder
        public double margenPorUnidad;       // precio promedio − break-even
        public double breakEvenUnidades;     // costo total / precio promedio
        public double plantasTotal, costoPorPlanta;
        public double toneladas, costoPorTon; // t físicas y costo por t (= precio t break-even)

        // --- C. Sensibilidad / previsión (estrés sobre el escenario activo) ---
        public boolean haySensibilidad;
        public double vallePrecioBaja, saldoFinalPrecioBaja;   // precio de venta −10%
        public double valleCostoSube, saldoFinalCostoSube;     // costo del cultivo +10%
        public double valleCombinado, saldoFinalCombinado;     // ambos a la vez

        // --- D. Financiamiento (capacidad y timing) ---
        public boolean requiereFinanciamiento;
        public double capitalRequerido;              // = capitalTrabajoPico (déficit máximo)
        public double colchonSugerido;               // ~10% del capital requerido
        public double montoFinanciamientoSugerido;   // capital + colchón
        public LocalDate fechaDesembolsoSugerida;    // inicio del hueco (primer negativo)
        public int plazoSugeridoDias;                // duración del hueco hasta la recuperación
        public double capacidadPagoFinal;            // saldo final proyectado (de ahí se liquida)

        // --- E. Estructura y priorización del gasto ---
        public final LinkedHashMap<String, Double> gastoPorCategoria = new LinkedHashMap<>(); // desc
        public double gastoDirectoTotal;
        public final List<LocalDate> periodosPicoFechas = new ArrayList<>();
        public final List<Double> periodosPicoMontos = new ArrayList<>();
    }

    /** Calcula todas las métricas duras del resultado del flujo (escenario activo). */
    public static Metricas calcular(Resultado r) {
        Metricas m = new Metricas();
        if (r == null) return m;
        FlujoEfectivoDAO.Escenario e = r.escenario;
        if (e != null) {
            m.escenario = e.nombre != null ? e.nombre : "";
            m.moneda = e.moneda != null ? e.moneda : "MXN";
            m.periodicidad = e.periodicidad != null ? e.periodicidad : "";
            m.desde = e.fechaInicio;
            m.hasta = e.fechaFin;
            m.saldoInicial = e.saldoInicial;
        }
        List<FilaFlujo> f = r.flujo;
        if (f == null || f.isEmpty()) return m;

        // --- A. Liquidez / capital de trabajo ---
        double entradas = 0, salidas = 0;
        double valle = Double.POSITIVE_INFINITY;
        LocalDate valleFecha = null, primerNeg = null, ultimoNeg = null, recuperacion = null;
        int neg = 0;
        for (FilaFlujo fila : f) {
            entradas += fila.entradas();
            salidas  += fila.salidas();
            double sa = fila.saldoAcumulado;
            if (sa < valle) { valle = sa; valleFecha = fila.inicio; }
            if (sa < 0) {
                neg++;
                if (primerNeg == null) primerNeg = fila.inicio;
                ultimoNeg = fila.inicio;
            } else if (primerNeg != null && recuperacion == null) {
                recuperacion = fila.inicio; // primer saldo>=0 después de haber caído en déficit
            }
        }
        m.totalEntradas = entradas;
        m.totalSalidas  = salidas;
        m.flujoNetoCiclo = entradas - salidas;
        m.saldoFinal = f.get(f.size() - 1).saldoAcumulado;
        m.valle = (valle == Double.POSITIVE_INFINITY) ? 0 : valle;
        m.valleFecha = valleFecha;
        m.capitalTrabajoPico = Math.max(0.0, -m.valle);
        m.periodosNegativos = neg;
        m.primerNegativo = primerNeg;
        m.ultimoNegativo = ultimoNeg;
        m.recuperacionFecha = recuperacion;

        // Equilibrio sostenido: inicio de la última racha contigua con saldo>=0 que llega hasta el final.
        LocalDate eq = null;
        for (int i = f.size() - 1; i >= 0; i--) {
            if (f.get(i).saldoAcumulado >= 0) eq = f.get(i).inicio; else break;
        }
        m.equilibrioSostenidoFecha = eq;

        // Duración del hueco (gasto antes del cobro): primer negativo → recuperación (o fin si no recupera).
        if (primerNeg != null) {
            LocalDate fin = (recuperacion != null) ? recuperacion : m.hasta;
            if (fin != null) m.diasDeficit = (int) ChronoUnit.DAYS.between(primerNeg, fin);
        }

        m.gastoPromedioPeriodo = salidas / f.size();
        m.runwayPeriodos = (m.gastoPromedioPeriodo > 0) ? (m.saldoInicial / m.gastoPromedioPeriodo) : 0;

        // --- B. Rentabilidad / punto de equilibrio ---
        m.costoTotal = m.totalSalidas;
        m.ingresoTotal = m.totalEntradas;
        double unidades = 0, ingresoCos = 0, plantas = 0, ton = 0;
        if (r.cosechas != null) {
            for (FlujoEfectivoLogica.CosechaEstimada c : r.cosechas) {
                if (!c.incluir) continue;
                double factorMerma = FlujoEfectivoLogica.factorMerma(c.mermaPct);
                if (c.plantas > 0 && c.rendimientoPorPlanta > 0) {
                    unidades += c.plantas * c.rendimientoPorPlanta * factorMerma;
                }
                ingresoCos += c.ingreso();
                if (c.plantas > 0) plantas += c.plantas;
                if (c.pesoPromedioFruta > 0 && c.frutasPorPlanta > 0 && c.plantas > 0) {
                    ton += c.plantas * c.frutasPorPlanta * c.pesoPromedioFruta * factorMerma / 1000.0;
                }
            }
        }
        m.ingresoCosecha = ingresoCos;
        m.unidadesVendibles = unidades;
        m.plantasTotal = plantas;
        m.toneladas = ton;
        m.margen = m.ingresoTotal - m.costoTotal;
        m.margenPct = (m.ingresoTotal > 0) ? (m.margen / m.ingresoTotal * 100.0) : 0;
        if (unidades > 0) {
            m.precioPromedio = ingresoCos / unidades;
            m.breakEvenPrecioUnidad = m.costoTotal / unidades;
            m.margenPorUnidad = m.precioPromedio - m.breakEvenPrecioUnidad;
            m.hayDatosRentabilidad = true;
        }
        if (m.precioPromedio > 0) m.breakEvenUnidades = m.costoTotal / m.precioPromedio;
        if (plantas > 0) m.costoPorPlanta = m.costoTotal / plantas;
        if (ton > 0) m.costoPorTon = m.costoTotal / ton;

        // --- C. Sensibilidad / previsión (re-simula el saldo bajo estrés, por componente) ---
        double[] p  = simular(f, 0.90, 1.00, m.saldoInicial); // precio −10% (solo ingreso de cosecha)
        double[] c  = simular(f, 1.00, 1.10, m.saldoInicial); // costo del cultivo +10%
        double[] pc = simular(f, 0.90, 1.10, m.saldoInicial); // ambos
        m.vallePrecioBaja = p[0]; m.saldoFinalPrecioBaja = p[1];
        m.valleCostoSube  = c[0]; m.saldoFinalCostoSube  = c[1];
        m.valleCombinado  = pc[0]; m.saldoFinalCombinado = pc[1];
        m.haySensibilidad = true;

        // --- D. Financiamiento (capacidad y timing), derivado de A ---
        m.capitalRequerido = m.capitalTrabajoPico;
        m.requiereFinanciamiento = m.capitalRequerido > 0;
        m.colchonSugerido = m.capitalRequerido * 0.10;
        m.montoFinanciamientoSugerido = m.capitalRequerido + m.colchonSugerido;
        m.fechaDesembolsoSugerida = m.primerNegativo;
        m.plazoSugeridoDias = m.diasDeficit;
        m.capacidadPagoFinal = Math.max(0.0, m.saldoFinal);

        // --- E. Estructura y priorización del gasto ---
        Map<String, Double> cat = new HashMap<>();
        double totalDir = 0;
        if (r.gastoDirectoCategoria != null) {
            for (Map<String, Double> porPeriodo : r.gastoDirectoCategoria.values()) {
                for (Map.Entry<String, Double> ce : porPeriodo.entrySet()) {
                    cat.merge(ce.getKey(), ce.getValue(), Double::sum);
                    totalDir += ce.getValue();
                }
            }
        }
        m.gastoDirectoTotal = totalDir;
        cat.entrySet().stream()
           .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
           .forEach(e2 -> m.gastoPorCategoria.put(e2.getKey(), e2.getValue()));
        List<FilaFlujo> orden = new ArrayList<>(f);
        orden.sort((a, b) -> Double.compare(b.salidas(), a.salidas()));
        for (int i = 0; i < Math.min(3, orden.size()); i++) {
            m.periodosPicoFechas.add(orden.get(i).inicio);
            m.periodosPicoMontos.add(orden.get(i).salidas());
        }

        return m;
    }

    /** Re-simula el saldo acumulado del ciclo aplicando factores de estrés al ingreso de cosecha y al
     *  costo del cultivo (los componentes manuales no se tocan). Devuelve {valle, saldoFinal}. */
    private static double[] simular(List<FilaFlujo> f, double facIngCosecha, double facGastoCultivo, double saldoIni) {
        double saldo = saldoIni, valle = Double.POSITIVE_INFINITY, last = saldoIni;
        for (FilaFlujo x : f) {
            double entradas = x.ingresoCosecha * facIngCosecha + x.otrosIngresos;
            double salidas  = x.gastoCultivo * facGastoCultivo + x.otrosGastos;
            saldo += entradas - salidas;
            if (saldo < valle) valle = saldo;
            last = saldo;
        }
        return new double[]{(valle == Double.POSITIVE_INFINITY ? saldoIni : valle), last};
    }

    /** Texto de contexto para el prompt (bloques de análisis). */
    public static String construirContexto(Resultado r, Metricas m) {
        StringBuilder sb = new StringBuilder();
        sb.append("ESCENARIO: ").append(m.escenario)
          .append(" | Periodicidad: ").append(m.periodicidad)
          .append(" | Horizonte: ").append(fFecha(m.desde)).append(" a ").append(fFecha(m.hasta))
          .append(" | Moneda: ").append(m.moneda).append('\n');
        sb.append("Saldo inicial: ").append(money(m.saldoInicial, m)).append("\n\n");

        sb.append("== A. LIQUIDEZ Y CAPITAL DE TRABAJO ==\n");
        sb.append("Entradas totales del ciclo: ").append(money(m.totalEntradas, m)).append('\n');
        sb.append("Salidas totales del ciclo: ").append(money(m.totalSalidas, m)).append('\n');
        sb.append("Flujo neto del ciclo: ").append(money(m.flujoNetoCiclo, m)).append('\n');
        sb.append("Saldo final proyectado: ").append(money(m.saldoFinal, m)).append('\n');
        sb.append("Valle de saldo (momento más crítico): ").append(money(m.valle, m))
          .append(" el ").append(fFecha(m.valleFecha)).append('\n');
        if (m.capitalTrabajoPico > 0) {
            sb.append("Capital de trabajo requerido en el peor momento (déficit máximo): ")
              .append(money(m.capitalTrabajoPico, m)).append('\n');
        } else {
            sb.append("El escenario NO cae en déficit: el saldo acumulado nunca es negativo.\n");
        }
        sb.append("Periodos con saldo negativo: ").append(m.periodosNegativos);
        if (m.primerNegativo != null) {
            sb.append(" (del ").append(fFecha(m.primerNegativo)).append(" al ").append(fFecha(m.ultimoNegativo)).append(')');
        }
        sb.append('\n');
        if (m.primerNegativo != null) {
            sb.append("Duración del hueco gasto→cobro: ~").append(m.diasDeficit).append(" días");
            if (m.recuperacionFecha != null) sb.append(", con recuperación el ").append(fFecha(m.recuperacionFecha));
            else sb.append(" (NO se recupera dentro del horizonte)");
            sb.append('\n');
        }
        if (m.equilibrioSostenidoFecha != null) {
            sb.append("Equilibrio sostenido desde: ").append(fFecha(m.equilibrioSostenidoFecha)).append('\n');
        }
        sb.append("Gasto promedio por periodo: ").append(money(m.gastoPromedioPeriodo, m)).append('\n');
        sb.append(String.format("Runway con el saldo inicial: %.1f periodos de gasto.%n", m.runwayPeriodos));

        sb.append("\n== B. RENTABILIDAD Y PUNTO DE EQUILIBRIO ==\n");
        sb.append("Costo total del ciclo: ").append(money(m.costoTotal, m)).append('\n');
        sb.append("Ingreso total proyectado: ").append(money(m.ingresoTotal, m))
          .append(" (de cosecha: ").append(money(m.ingresoCosecha, m)).append(")\n");
        sb.append("Margen esperado: ").append(money(m.margen, m))
          .append(String.format(" (%.1f%% del ingreso)%n", m.margenPct));
        if (m.hayDatosRentabilidad) {
            sb.append("Unidades vendibles proyectadas (netas de merma): ").append(num(m.unidadesVendibles)).append('\n');
            sb.append("Precio promedio de venta: ").append(money(m.precioPromedio, m)).append(" /unidad\n");
            sb.append("Precio mínimo de venta para NO perder (break-even): ")
              .append(money(m.breakEvenPrecioUnidad, m)).append(" /unidad\n");
            sb.append("Margen por unidad: ").append(money(m.margenPorUnidad, m)).append(" /unidad\n");
            sb.append("Punto de equilibrio: ").append(num(m.breakEvenUnidades))
              .append(" unidades vendidas para cubrir el costo\n");
        } else {
            sb.append("(No hay datos de rendimiento/precio suficientes para el punto de equilibrio.)\n");
        }
        if (m.plantasTotal > 0) sb.append("Costo por planta: ").append(money(m.costoPorPlanta, m)).append('\n');
        if (m.toneladas > 0) {
            sb.append("Producción física estimada: ").append(num(m.toneladas)).append(" t; ")
              .append("costo por tonelada (precio t de equilibrio): ").append(money(m.costoPorTon, m)).append(" /t\n");
        }

        sb.append("\n== C. SENSIBILIDAD / PREVISIÓN (estrés sobre el escenario activo) ==\n");
        sb.append("Base — valle: ").append(money(m.valle, m)).append(", saldo final: ").append(money(m.saldoFinal, m)).append('\n');
        sb.append("Si el PRECIO de venta cae 10% — valle: ").append(money(m.vallePrecioBaja, m))
          .append(", saldo final: ").append(money(m.saldoFinalPrecioBaja, m)).append('\n');
        sb.append("Si el COSTO del cultivo sube 10% — valle: ").append(money(m.valleCostoSube, m))
          .append(", saldo final: ").append(money(m.saldoFinalCostoSube, m)).append('\n');
        sb.append("Combinado (precio −10% y costo +10%) — valle: ").append(money(m.valleCombinado, m))
          .append(", saldo final: ").append(money(m.saldoFinalCombinado, m)).append('\n');
        sb.append("(Considerar además, cualitativamente: un retraso de la cosecha o mora en la cobranza ")
          .append("desplazan el ingreso a periodos posteriores y profundizan el hueco de liquidez.)\n");

        sb.append("\n== D. FINANCIAMIENTO (capacidad y timing) ==\n");
        if (m.requiereFinanciamiento) {
            sb.append("Monto de financiamiento sugerido: ").append(money(m.montoFinanciamientoSugerido, m))
              .append(" (= déficit máximo ").append(money(m.capitalRequerido, m))
              .append(" + ~10% de colchón ").append(money(m.colchonSugerido, m)).append(")\n");
            sb.append("Momento óptimo de desembolso: ").append(fFecha(m.fechaDesembolsoSugerida))
              .append(" (inicio del hueco; ni antes, para no pagar costo financiero ocioso, ni después, ya en crisis)\n");
            sb.append("Plazo mínimo sugerido: ~").append(m.plazoSugeridoDias)
              .append(" días (duración del hueco hasta la recuperación; alinear vencimiento y periodo de gracia a la cosecha)\n");
            sb.append("Capacidad de pago al cierre del ciclo (saldo final proyectado): ")
              .append(money(m.capacidadPagoFinal, m)).append('\n');
        } else {
            sb.append("El escenario NO requiere financiamiento externo (el saldo nunca es negativo). ")
              .append("Aun así, evaluar un colchón de contingencia por los riesgos de la sección C.\n");
        }

        sb.append("\n== E. ESTRUCTURA Y PRIORIZACIÓN DEL GASTO ==\n");
        if (!m.gastoPorCategoria.isEmpty()) {
            sb.append("Gasto directo por categoría (mayor a menor):\n");
            for (Map.Entry<String, Double> e2 : m.gastoPorCategoria.entrySet()) {
                double pct = m.gastoDirectoTotal > 0 ? e2.getValue() / m.gastoDirectoTotal * 100.0 : 0;
                sb.append("  - ").append(e2.getKey()).append(": ").append(money(e2.getValue(), m))
                  .append(String.format(" (%.0f%%)%n", pct));
            }
        }
        if (!m.periodosPicoFechas.isEmpty()) {
            sb.append("Periodos de mayor presión de gasto (picos):\n");
            for (int i = 0; i < m.periodosPicoFechas.size(); i++) {
                sb.append("  - ").append(fFecha(m.periodosPicoFechas.get(i))).append(": ")
                  .append(money(m.periodosPicoMontos.get(i), m)).append('\n');
            }
        }
        sb.append("Nota de priorización: la nutrición en etapas críticas (p. ej. inducción y llenado de fruto) ")
          .append("NO debe recortarse aunque el calendario permita diferir otras compras; recortar ahí ")
          .append("compromete el rendimiento y, por tanto, el ingreso y el margen.\n");

        return sb.toString();
    }

    // ---- Helpers de formato ----
    private static String money(double v, Metricas m) {
        String s = (v < 0 ? "-$" : "$") + DF_MONEY.format(Math.abs(v));
        return s;
    }

    private static final DecimalFormat DF_NUM = new DecimalFormat("#,##0.#");
    private static String num(double v) { return DF_NUM.format(v); }

    private static String fFecha(LocalDate d) {
        return d == null ? "n/d" : d.format(DF_FECHA);
    }
}
