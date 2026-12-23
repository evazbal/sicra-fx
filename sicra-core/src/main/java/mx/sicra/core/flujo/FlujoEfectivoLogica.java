package mx.sicra.core.flujo;

import mx.sicra.core.flujo.FlujoEfectivoDAO.FilaPeriodo;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Periodicidad;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * Lógica de tesorería del FLUJO DE EFECTIVO (F2): combina los movimientos DERIVADOS de la BD
 * (gastos reales + cosecha proyectada, de {@link FlujoEfectivoDAO}) con la cosecha capturada (unidad de
 * venta/rendimiento/precio/merma), los movimientos MANUALES (con recurrencia) y el saldo inicial, y
 * calcula por periodo: entradas, salidas, flujo neto y <b>saldo acumulado</b> (posición de caja).
 *
 * <p>Es lógica PURA (sin SQL ni Swing): recibe los datos ya cargados y devuelve la serie del flujo. Así se
 * puede probar aisladamente.
 */
public final class FlujoEfectivoLogica {

    private FlujoEfectivoLogica() {}

    /** Modo de proyección del gasto del cultivo DESPUÉS del corte real. */
    public enum ModoProyeccion {
        NINGUNO,             // no proyectar
        PROMEDIO_HISTORICO,  // promedio del gasto total de los periodos reales completos
        HIBRIDO;             // directo = plantilla de protocolo; overhead = distribuibles (promedio semanal)

        public static ModoProyeccion parse(String s) {
            if (s == null) return NINGUNO;
            try { return valueOf(s.trim().toUpperCase()); }
            catch (IllegalArgumentException e) { return NINGUNO; }
        }
    }

    /** Periodicidad de PAGO de un movimiento manual recurrente. */
    public enum Recurrencia {
        UNICA, SEMANAL, QUINCENAL, MENSUAL, BIMESTRAL, ANUAL;

        /** Siguiente fecha de ocurrencia a partir de {@code d}; null si no recurre (UNICA). */
        public LocalDate siguiente(LocalDate d) {
            switch (this) {
                case SEMANAL:   return d.plusWeeks(1);
                case QUINCENAL: return d.plusDays(14);   // cada 2 semanas (nómina típica)
                case MENSUAL:   return d.plusMonths(1);
                case BIMESTRAL: return d.plusMonths(2);
                case ANUAL:     return d.plusYears(1);
                case UNICA:
                default:        return null;
            }
        }
    }

    /** Un movimiento manual (otro ingreso/gasto), con su costo y periodicidad de pago. */
    public static final class MovimientoManual {
        public int id, idEscenario, idConcepto, idEmpresa;   // persistencia
        public boolean activo = true;    // switch activo/inactivo (movimientos por empresa)
        public boolean esGasto;          // true=gasto (salida), false=ingreso (entrada)
        public double monto;             // por ocurrencia
        public LocalDate fecha;          // primera ocurrencia
        public Recurrencia recurrencia = Recurrencia.UNICA;
        public LocalDate fechaFinRecurrencia; // null = hasta el fin del flujo
        public String concepto;          // nombre del concepto (desglose/reporte)
        public String descripcion, notas;
        public int status = 1;

        public MovimientoManual() {}
        public MovimientoManual(boolean esGasto, double monto, LocalDate fecha, Recurrencia rec, LocalDate fin, String concepto) {
            this.esGasto = esGasto; this.monto = monto; this.fecha = fecha;
            this.recurrencia = rec != null ? rec : Recurrencia.UNICA; this.fechaFinRecurrencia = fin; this.concepto = concepto;
        }
    }

    /** Cosecha estimada de una melga (ingreso proyectado). */
    public static final class CosechaEstimada {
        public int id, idEscenario;          // persistencia
        public int idMelga, idLote;
        public String nombreLote, nombreMelga; // etiquetas para la UI (no se persisten)
        public double plantas;
        public LocalDate fechaCosecha;
        public int idUnidadCosecha;          // unidad de venta (cat_unidad_cosecha)
        public double rendimientoPorPlanta;  // unidades de venta por planta
        public double precioPorUnidad;       // $/unidad de venta
        public double frutasPorPlanta = 1.0; // ayuda
        public double pesoPromedioFruta;     // ayuda (kg/fruta)
        public double mermaPct;              // % de merma (fruta no vendible)
        public boolean incluir = true;
        public String notas;

        /** Ingreso $ de esta cosecha: {@link FlujoEfectivoLogica#ingreso}. */
        public double ingreso() {
            return FlujoEfectivoLogica.ingreso(incluir, plantas, rendimientoPorPlanta, mermaPct, precioPorUnidad);
        }
    }

    /** Fracción vendible tras la merma: 1 − merma/100, nunca negativa. */
    public static double factorMerma(double mermaPct) {
        return Math.max(0.0, 1.0 - mermaPct / 100.0);
    }

    /**
     * La regla ÚNICA del ingreso de una cosecha (melga o siembra planificada): plantas × rendimiento por planta ×
     * (1 − merma/100) × precio por unidad. 0 si no se incluye o falta algún dato.
     */
    public static double ingreso(boolean incluir, double plantas, double rendimientoPorPlanta, double mermaPct,
            double precioPorUnidad) {
        if (!incluir || plantas <= 0 || rendimientoPorPlanta <= 0 || precioPorUnidad <= 0) return 0.0;
        return plantas * rendimientoPorPlanta * factorMerma(mermaPct) * precioPorUnidad;
    }

    /** Una fila del flujo completo (un periodo). */
    public static final class FilaFlujo {
        public LocalDate inicio;
        // Entradas
        public double ingresoCosecha;    // ventas proyectadas de cosecha
        public double otrosIngresos;     // manuales
        // Salidas
        public double gastoCultivo;      // total del cultivo = directo + distribuible
        public double gastoDirecto;      // mano de obra + insumos (real) / protocolo (futuro)
        public double gastoDistribuible; // gastos distribuibles (real) / overhead semanal (futuro)
        /** Parte ESTIMADA (no capturada) de cada salida. Un periodo es puramente real (0), puramente
         *  proyectado (= al total) o MIXTO: el periodo que contiene el corte suma lo real capturado hasta el
         *  corte más la proyección de los días que le faltan, así no deja hueco. */
        public double gastoDirectoProy;
        public double gastoDistribuibleProy;
        public boolean gastoProyectado;  // true = el periodo tiene alguna parte ESTIMADA (lleva asterisco)
        public double otrosGastos;       // manuales
        // Resultados
        public double flujoNeto;
        public double saldoAcumulado;
        // Contexto (no monetario)
        public double supSembrada, plantasCosecha, supCosecha;

        public double entradas() { return ingresoCosecha + otrosIngresos; }
        public double salidas()  { return gastoCultivo + otrosGastos; }
        public double directoReal()       { return gastoDirecto - gastoDirectoProy; }
        public double distribuibleReal()  { return gastoDistribuible - gastoDistribuibleProy; }
        public double gastoCultivoReal()  { return directoReal() + distribuibleReal(); }
        public double gastoCultivoProy()  { return gastoDirectoProy + gastoDistribuibleProy; }
    }

    /**
     * Arma el flujo completo por periodo, con todos los periodos de [{@code desde}, {@code hasta}] (sin
     * huecos) y el saldo acumulado arrancando en {@code saldoInicial}.
     *
     * @param derivado  serie de gastos reales + superficie + cosecha (contexto) de {@link FlujoEfectivoDAO}.
     * @param cosechas  cosecha estimada por melga (para el ingreso $); se ubica por su fecha de cosecha.
     * @param manuales  otros ingresos/gastos (se expanden según su recurrencia dentro del rango).
     */
    public static List<FilaFlujo> armar(List<FilaPeriodo> derivado, List<CosechaEstimada> cosechas,
            List<MovimientoManual> manuales, double saldoInicial, Periodicidad per,
            LocalDate desde, LocalDate hasta, LocalDate corteGastoReal,
            ModoProyeccion modo, java.util.Map<LocalDate, Double> directoFuturo, double tasaOverheadSemanal) {

        TreeMap<LocalDate, FilaFlujo> mapa = new TreeMap<>();
        // 1. Semilla: todos los periodos del rango, para que el flujo no tenga huecos. El PRIMER periodo
        //    empieza exactamente en "desde": la rejilla se genera con per.siguienteInicio a partir de ahí.
        for (LocalDate ini = desde; !ini.isAfter(hasta); ini = per.siguienteInicio(ini)) {
            FilaFlujo f = new FilaFlujo(); f.inicio = ini; mapa.put(ini, f);
        }

        // 2. Gastos reales + contexto (superficie/cosecha) desde la serie derivada (ya viene por periodo).
        if (derivado != null) {
            for (FilaPeriodo d : derivado) {
                if (d.inicio == null) continue;
                FilaFlujo f = mapa.get(d.inicio);
                if (f == null) continue;
                f.gastoDirecto      += d.manoObra + d.insumos;
                f.gastoDistribuible += d.distribuibles;
                f.gastoCultivo      += d.totalGastos();
                f.supSembrada    += d.supSembrada;
                f.plantasCosecha += d.plantasCosecha;
                f.supCosecha     += d.supCosecha;
            }
        }

        // 3. Ingreso $ por cosecha (ubicado en su periodo de cosecha).
        if (cosechas != null) {
            for (CosechaEstimada c : cosechas) {
                if (c.fechaCosecha == null) continue;
                double ing = c.ingreso();
                if (ing == 0) continue;
                FilaFlujo f = enRango(mapa, per.inicio(c.fechaCosecha, desde));
                if (f != null) f.ingresoCosecha += ing;
            }
        }

        // 4. Movimientos manuales: expandir recurrencia dentro del rango y acumular por periodo.
        if (manuales != null) {
            for (MovimientoManual m : manuales) {
                for (LocalDate ocurrencia : expandir(m, desde, hasta)) {
                    FilaFlujo f = enRango(mapa, per.inicio(ocurrencia, desde));
                    if (f == null) continue;
                    if (m.esGasto) f.otrosGastos += m.monto; else f.otrosIngresos += m.monto;
                }
            }
        }

        // 4.5 Gastos FUTUROS del cultivo (posteriores al corte: aún no capturados). Se proyecta solo en los
        // periodos COMPLETAMENTE futuros (a partir del periodo siguiente al que contiene el corte); el
        // periodo en curso conserva su parcial real. Dos modos:
        //   PROMEDIO_HISTORICO: mismo promedio del gasto total real en cada periodo futuro vacío.
        //   HIBRIDO: directo = plantilla (directoFuturo, por melga) + overhead = distribuibles (promedio semanal).
        if (modo != null && modo != ModoProyeccion.NINGUNO && corteGastoReal != null) {
            // El periodo que CONTIENE el corte es MIXTO: conserva su parte real y se completa con la
            // proyección de los días que le faltan (si no, en un flujo mensual se perderían hasta 30 días).
            LocalDate periodoCorte = per.inicio(corteGastoReal, desde);
            if (periodoCorte == null || periodoCorte.isBefore(desde)) periodoCorte = desde;
            if (modo == ModoProyeccion.PROMEDIO_HISTORICO) {
                double suma = 0; int n = 0;
                for (FilaFlujo f : mapa.values()) {
                    if (!f.inicio.isBefore(periodoCorte)) continue;   // solo periodos reales completos
                    if (f.gastoCultivo > 0) { suma += f.gastoCultivo; n++; }
                }
                double promedio = n > 0 ? suma / n : 0;
                if (promedio > 0) {
                    for (FilaFlujo f : mapa.values()) {
                        if (!f.inicio.isBefore(periodoCorte) && f.gastoCultivo == 0) {
                            f.gastoCultivo = promedio;
                            f.gastoDirecto = promedio; // sin desglose en este modo
                            f.gastoDirectoProy = promedio;
                            f.gastoProyectado = true;
                        }
                    }
                }
            } else if (modo == ModoProyeccion.HIBRIDO) {
                double tasaSem = tasaOverheadSemanal; // tasa histórica (últimos N meses antes del corte)
                for (FilaFlujo f : mapa.values()) {
                    if (f.inicio.isBefore(periodoCorte)) continue;   // periodos puramente reales
                    boolean mixto = f.inicio.equals(periodoCorte);
                    // Fuera del periodo del corte, si ya hay gasto real capturado no se proyecta encima:
                    // el real manda y sumar la plantilla lo contaría dos veces.
                    if (!mixto && (f.gastoDirecto > 0 || f.gastoDistribuible > 0)) continue;
                    double directo = directoFuturo != null ? directoFuturo.getOrDefault(f.inicio, 0.0) : 0.0;
                    // En el periodo mixto el overhead corre sólo por los días posteriores al corte; si el
                    // corte quedó ANTES del periodo (flujo futuro), corre por el periodo completo.
                    LocalDate desdeDias = mixto ? corteGastoReal.plusDays(1) : f.inicio;
                    if (desdeDias.isBefore(f.inicio)) desdeDias = f.inicio;
                    long dias = java.time.temporal.ChronoUnit.DAYS.between(desdeDias, per.siguienteInicio(f.inicio));
                    if (dias <= 0) continue;
                    double overhead = tasaSem * (dias / 7.0);
                    if (directo + overhead > 0) {
                        f.gastoDirecto          += directo;
                        f.gastoDistribuible     += overhead;
                        f.gastoCultivo          += directo + overhead;
                        f.gastoDirectoProy      += directo;
                        f.gastoDistribuibleProy += overhead;
                        f.gastoProyectado = true;
                    }
                }
            }
        }

        // 5. Flujo neto y saldo acumulado.
        double saldo = saldoInicial;
        List<FilaFlujo> salida = new ArrayList<>(mapa.values());
        for (FilaFlujo f : salida) {
            f.flujoNeto = f.entradas() - f.salidas();
            saldo += f.flujoNeto;
            f.saldoAcumulado = saldo;
        }
        return salida;
    }

    /** Fechas de ocurrencia de un movimiento manual dentro de [desde, hasta] (según su recurrencia). */
    public static List<LocalDate> expandir(MovimientoManual m, LocalDate desde, LocalDate hasta) {
        List<LocalDate> fechas = new ArrayList<>();
        if (m == null || m.fecha == null) return fechas;
        LocalDate finRec = (m.fechaFinRecurrencia != null && m.fechaFinRecurrencia.isBefore(hasta))
                ? m.fechaFinRecurrencia : hasta;
        LocalDate d = m.fecha;
        int guard = 0;
        while (d != null && !d.isAfter(finRec) && guard++ < 10000) {
            if (!d.isBefore(desde)) fechas.add(d);
            d = m.recurrencia.siguiente(d);   // null si UNICA -> termina
        }
        return fechas;
    }

    private static FilaFlujo enRango(TreeMap<LocalDate, FilaFlujo> mapa, LocalDate ini) {
        // Solo dentro del rango sembrado (ignora movimientos fuera de [desde, hasta]).
        return mapa.get(ini);
    }
}
