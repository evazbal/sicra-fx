package mx.sicra.core.cobranza;

/**
 * Los 12 reportes de Cobranza (RP-130..141): nombre en el selector, archivo Jasper, título del visor y qué filtros
 * pide. Una sola definición para la pantalla Swing y la JavaFX.
 */
public enum ReporteCobranza {
    GENERAL("General de Embarques (RP-130)", "CobranzaGeneralEmbarques.jasper",
            "Cobranza General de Embarques - RP-130", Filtro.LOTE_ESTADO),
    CARTERA_VENCIDA("Cartera Vencida / Antigüedad de Saldos (RP-131)", "CobranzaCarteraVencida.jasper",
            "Cartera Vencida / Antigüedad de Saldos - RP-131", Filtro.LOTE),
    POR_COMPRADOR("Cobranza por Comprador (RP-132)", "CobranzaPorComprador.jasper",
            "Cobranza por Comprador - RP-132", Filtro.LOTE_ESTADO),
    COMPARATIVO("Comparativo Facturado vs. Cobrado en el Tiempo (RP-133)", "CobranzaComparativoTiempo.jasper",
            "Comparativo Facturado vs. Cobrado en el Tiempo - RP-133", Filtro.LOTE),
    ESTADO_CUENTA("Estado de Cuenta del Embarque Seleccionado (RP-134)", "CobranzaEstadoCuentaEmbarque.jasper",
            "Estado de Cuenta del Embarque - RP-134", Filtro.EMBARQUE),
    POR_MEDIO_PAGO("Cobranza por Medio de Pago (RP-135)", "CobranzaPorMedioPago.jasper",
            "Cobranza por Medio de Pago - RP-135", Filtro.LOTE_PERIODO),
    SIN_COBRO("Embarques sin Ningún Cobro - Alerta (RP-136)", "CobranzaSinCobro.jasper",
            "Alerta: Embarques sin Cobro - RP-136", Filtro.LOTE),
    CONSOLIDADO_LOTE("Consolidado de Cobranza por Predio / Lote / Ciclo (RP-137)", "CobranzaConsolidadoLote.jasper",
            "Consolidado de Cobranza por Lote - RP-137", Filtro.NINGUNO),
    GRAFICO_COBRADO("Gráfico de Cobranza Mensual (RP-138)", "CobranzaGraficoCobradoMes.jasper",
            "Gráfico de Cobranza Mensual - RP-138", Filtro.LOTE_ANIO),
    GRAFICO_FACTURADO("Gráfico de Facturado Mensual y Acumulado (RP-139)", "CobranzaGraficoFacturadoMes.jasper",
            "Gráfico de Facturado Mensual y Acumulado - RP-139", Filtro.LOTE_ANIO),
    GRAFICO_COMBINADO("Gráfico Combinado: Facturado y Cobranza, Mensual y Acumulado (RP-140)",
            "CobranzaGraficoCombinadoMes.jasper", "Gráfico Combinado: Facturado y Cobranza - RP-140",
            Filtro.LOTE_ANIO),
    DETALLADO("Detallado General por Embarque con Desglose de Pagos (RP-141)", "CobranzaDetalladoEmbarques.jasper",
            "Detallado General por Embarque - RP-141", Filtro.LOTE_ANIO);

    /** Qué pide cada reporte además de empresa. */
    public enum Filtro {
        /** Lote + estado (todos / pagados / con saldo). */
        LOTE_ESTADO,
        /** Solo lote. */
        LOTE,
        /** Lote + periodo opcional. */
        LOTE_PERIODO,
        /** Lote + año. */
        LOTE_ANIO,
        /** El embarque seleccionado. */
        EMBARQUE,
        /** Siempre todos los lotes. */
        NINGUNO;

        public boolean pideLote() {
            return this == LOTE_ESTADO || this == LOTE || this == LOTE_PERIODO || this == LOTE_ANIO;
        }
    }

    /** Estados del filtro de los reportes (parámetro {@code filtroEstado}: el índice). */
    public enum EstadoFiltro {
        TODOS("Todos"), PAGADOS("Pagados"), CON_SALDO("Con saldo");

        private final String etiqueta;

        EstadoFiltro(String etiqueta) {
            this.etiqueta = etiqueta;
        }

        public String etiqueta() {
            return etiqueta;
        }

        @Override
        public String toString() {
            return etiqueta;
        }
    }

    private final String nombre;
    private final String jasper;
    private final String titulo;
    private final Filtro filtro;

    ReporteCobranza(String nombre, String jasper, String titulo, Filtro filtro) {
        this.nombre = nombre;
        this.jasper = jasper;
        this.titulo = titulo;
        this.filtro = filtro;
    }

    public String nombre() {
        return nombre;
    }

    public String jasper() {
        return jasper;
    }

    public String titulo() {
        return titulo;
    }

    public Filtro filtro() {
        return filtro;
    }

    @Override
    public String toString() {
        return nombre;
    }
}
