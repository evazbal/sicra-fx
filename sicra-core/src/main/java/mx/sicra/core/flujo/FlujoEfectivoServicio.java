package mx.sicra.core.flujo;

import mx.sicra.core.flujo.FlujoEfectivoDAO.Escenario;
import mx.sicra.core.flujo.FlujoEfectivoDAO.FilaPeriodo;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Periodicidad;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.FilaFlujo;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/**
 * Orquestador del FLUJO DE EFECTIVO: a partir de un {@link Escenario} carga todo (serie derivada de la
 * BD, cosechas estimadas capturadas y movimientos manuales) y arma el flujo completo con
 * {@link FlujoEfectivoLogica#armar}. Punto único que usan el reporte PDF y la UI.
 */
public final class FlujoEfectivoServicio {

    private FlujoEfectivoServicio() {}

    /** Resultado: el escenario (config) y la serie del flujo ya calculada, más datos para las cédulas. */
    public static final class Resultado {
        public Escenario escenario;
        public List<FilaFlujo> flujo;
        /** Inicio del primer periodo de la serie: la fecha "Desde" del escenario (la rejilla arranca ahí). */
        public LocalDate primerPeriodo;
        // Datos de respaldo para las cédulas auxiliares del reporte:
        public List<CosechaEstimada> cosechas = java.util.Collections.emptyList();
        /** Cosechas estimadas cuyo periodo queda FUERA de la serie (antes del inicio o después del fin):
         *  no suman al renglón "Ing. cosecha" y el reporte las explica en lugar de callarlas. */
        public List<CosechaEstimada> cosechasFuera = java.util.Collections.emptyList();
        public List<MovimientoManual> movimientos = java.util.Collections.emptyList();
        public List<FilaPeriodo> derivado = java.util.Collections.emptyList();
        public double tasaSemanalDistribuibles;
        public int overheadMeses;           // ventana histórica usada para la tasa (meses antes del corte)
        public LocalDate overheadDesde;     // inicio de esa ventana
        public double overheadSuma;         // Σ distribuibles en la ventana
        public LocalDate futuroDesde;
        /** Corte con el que se parte gasto real de proyectado: el configurado, o HOY si el corte es futuro. */
        public LocalDate corteGastoReal;
        /** Fecha del reporte, para explicar tramos que aún no transcurren. */
        public LocalDate hoy;
        public List<FlujoEfectivoDAO.DirectoArea> directoAreas = java.util.Collections.emptyList();
        public List<FlujoEfectivoDAO.InsumoResumen> insumosPeriodo = java.util.Collections.emptyList();
        /** Insumos a comprar por periodo del flujo ({@code periodo → lista de insumos con cantidad}), para la cédula 9. */
        public java.util.Map<LocalDate, List<FlujoEfectivoDAO.InsumoResumen>> insumosComprasPorPeriodo = java.util.Collections.emptyMap();
        /** Gasto DIRECTO (real + proyectado) desglosado por {@code periodo → categoría → monto}, para la cédula 8. */
        public java.util.Map<LocalDate, java.util.Map<String, Double>> gastoDirectoCategoria = java.util.Collections.emptyMap();

        /** Σ del ingreso de las cosechas que NO entran al flujo (para la explicación del reporte). */
        public double ingresoCosechaFuera() {
            double s = 0;
            for (CosechaEstimada c : cosechasFuera) s += c.ingreso();
            return s;
        }
        /** Σ del gasto directo que el protocolo costaría en periodos fuera de la serie (antes + después). */
        public double directoFuera() {
            double s = 0;
            for (FlujoEfectivoDAO.DirectoArea a : directoAreas) s += a.costoFuera();
            return s;
        }
        /** Σ del directo que cae en periodos ANTERIORES al corte real (ya transcurrido; su gasto real está en la cédula 3). */
        public double directoAntesCorte() {
            double s = 0;
            for (FlujoEfectivoDAO.DirectoArea a : directoAreas) s += a.costoAntesCorte;
            return s;
        }
        /** Σ del directo del tramo entre el corte real y el primer periodo del flujo (el descuadre original). */
        public double directoEntreCorteEInicio() {
            double s = 0;
            for (FlujoEfectivoDAO.DirectoArea a : directoAreas) s += a.costoEntreCorteEInicio;
            return s;
        }
        /** Σ del directo que cae en periodos POSTERIORES al fin del escenario. */
        public double directoFueraDespues() {
            double s = 0;
            for (FlujoEfectivoDAO.DirectoArea a : directoAreas) s += a.costoFueraDespues;
            return s;
        }
        /** Nº de áreas (melgas/siembras) con costo en el tramo corte→inicio del flujo. */
        public int areasEntreCorteEInicio() {
            int n = 0;
            for (FlujoEfectivoDAO.DirectoArea a : directoAreas) if (a.costoEntreCorteEInicio > 0) n++;
            return n;
        }
        /** Nº de áreas (melgas/siembras) con costo POSTERIOR al fin del escenario. */
        public int areasFueraDespues() {
            int n = 0;
            for (FlujoEfectivoDAO.DirectoArea a : directoAreas) if (a.costoFueraDespues > 0) n++;
            return n;
        }
    }

    public static Resultado generar(int idEscenario, Connection conn) throws SQLException {
        Escenario e = FlujoEfectivoDAO.getEscenario(idEscenario, conn);
        return e == null ? null : generar(e, conn);
    }

    /** Arma el flujo de un escenario (ya cargado). Si el escenario no está persistido (id=0), usa listas vacías. */
    public static Resultado generar(Escenario e, Connection conn) throws SQLException {
        Periodicidad per = parsePeriodicidad(e.periodicidad);
        LocalDate hoy = LocalDate.now();
        LocalDate corte = e.fechaCorteReal != null ? e.fechaCorteReal : hoy;
        // Clampa el corte al rango del flujo (no más allá del fin).
        if (corte.isAfter(e.fechaFin)) corte = e.fechaFin;
        // No puede haber gasto capturado EN EL FUTURO: si el corte configurado es posterior a hoy, el gasto
        // real sólo llega hasta hoy. Se usa este corte para partir real de proyectado (y para las cédulas).
        LocalDate corteGasto = corte.isAfter(hoy) ? hoy : corte;

        // Serie derivada: gastos reales hasta el corte; la cosecha proyectada va de fecha_inicio en adelante.
        LocalDate primerPeriodo = e.fechaInicio;
        List<FilaPeriodo> derivado = FlujoEfectivoDAO.construirSerie(per, e.fechaInicio, corte, e.idCultivo, conn);
        List<CosechaEstimada> cosechas;
        List<CosechaEstimada> cosechasFuera = new java.util.ArrayList<>();
        if (e.id > 0) {
            List<CosechaEstimada> todas = new java.util.ArrayList<>(FlujoEfectivoDAO.listarCosechas(e.id, conn));
            todas.addAll(FlujoEfectivoDAO.siembrasComoCosecha(e.id, conn)); // ingreso de siembras planificadas
            cosechas = new java.util.ArrayList<>();
            // Reparto por el MISMO criterio con que la serie ubica cada cosecha en su periodo: si el periodo
            // no existe en la serie, el ingreso no suma y se reporta aparte en lugar de perderse sin aviso.
            for (CosechaEstimada c : todas) {
                if (FlujoEfectivoDAO.periodoEnFlujo(per, c.fechaCosecha, primerPeriodo, e.fechaFin)) cosechas.add(c);
                else cosechasFuera.add(c);
            }
        } else {
            cosechas = Collections.emptyList();
        }
        // Otros movimientos: GLOBALES por empresa (activos), reutilizables en todos los escenarios.
        List<MovimientoManual> movimientos = e.idEmpresa > 0
                ? FlujoEfectivoDAO.listarMovimientosEmpresa(e.idEmpresa, true, conn) : Collections.emptyList();

        FlujoEfectivoLogica.ModoProyeccion modo = FlujoEfectivoLogica.ModoProyeccion.parse(e.proyeccionGastoModo);
        // En modo híbrido, el gasto DIRECTO futuro se estima aplicando la plantilla de protocolo a cada melga.
        java.util.Map<LocalDate, Double> directoFuturo = Collections.emptyMap();
        if (modo == FlujoEfectivoLogica.ModoProyeccion.HIBRIDO && e.id > 0) {
            directoFuturo = FlujoEfectivoDAO.proyectarDesdeProtocolo(per, primerPeriodo, corteGasto, e.fechaFin, e.id, conn);
        }

        // Overhead: tasa SEMANAL de distribuibles de los últimos N meses ANTES del corte efectivo (el corte
        // configurado, o hoy si es futuro: una ventana que llegara al futuro incluiría meses vacíos y diluiría
        // la tasa). Es independiente del inicio del flujo, para que un flujo totalmente a futuro también estime.
        // N se captura por escenario (meses_promedio_distribuible): las actividades son estacionales, así que
        // una ventana corta y una larga dan tasas muy distintas. 0 = no estimar overhead.
        int overheadMeses = ReglasFlujo.mesesPromedio(e.mesesPromedioDistribuible);
        LocalDate overheadDesde = corteGasto.minusMonths(overheadMeses);
        double overheadSuma = FlujoEfectivoDAO.sumaDistribuibles(overheadDesde, corteGasto, e.idCultivo, conn);
        double tasaOverhead = ReglasFlujo.tasaSemanalOverhead(overheadSuma, overheadDesde, corteGasto);

        // Se pasa el corte EFECTIVO del gasto real (nunca una fecha futura): si se pasara el configurado y
        // fuera posterior a hoy, la proyección arrancaría después y dejaría periodos sin gasto.
        List<FilaFlujo> flujo = FlujoEfectivoLogica.armar(derivado, cosechas, movimientos, e.saldoInicial,
                per, e.fechaInicio, e.fechaFin, corteGasto, modo, directoFuturo, tasaOverhead);

        Resultado r = new Resultado();
        r.escenario = e;
        r.flujo = flujo;
        r.primerPeriodo = primerPeriodo;
        // Respaldo para cédulas auxiliares:
        LocalDate futuroDesde = per.inicio(corteGasto, e.fechaInicio);
        if (futuroDesde == null || futuroDesde.isBefore(e.fechaInicio)) futuroDesde = e.fechaInicio;
        r.futuroDesde = futuroDesde;
        r.corteGastoReal = corteGasto;
        r.hoy = hoy;
        r.cosechas = cosechas;
        r.cosechasFuera = cosechasFuera;
        r.movimientos = movimientos;
        r.derivado = derivado;
        r.futuroDesde = futuroDesde;
        r.tasaSemanalDistribuibles = tasaOverhead;
        r.overheadMeses = overheadMeses;
        r.overheadDesde = overheadDesde;
        r.overheadSuma = overheadSuma;
        if (modo == FlujoEfectivoLogica.ModoProyeccion.HIBRIDO && e.id > 0) {
            r.directoAreas = FlujoEfectivoDAO.detalleDirectoPorArea(per, primerPeriodo, corteGasto, e.fechaFin, e.id, conn);
            r.insumosPeriodo = FlujoEfectivoDAO.insumosDelPeriodo(per, primerPeriodo, corteGasto, e.fechaFin, e.id, conn);
            r.insumosComprasPorPeriodo = FlujoEfectivoDAO.insumosPorPeriodo(per, primerPeriodo, corteGasto, e.fechaFin, e.id, conn);
            r.gastoDirectoCategoria = FlujoEfectivoDAO.gastoDirectoPorCategoriaYPeriodo(
                    per, primerPeriodo, corteGasto, e.fechaFin, e.idCultivo, e.id, true, conn);
        }
        return r;
    }

    public static Periodicidad parsePeriodicidad(String s) {
        try { return Periodicidad.valueOf(s == null ? "MENSUAL" : s.trim().toUpperCase()); }
        catch (IllegalArgumentException ex) { return Periodicidad.MENSUAL; }
    }
}
