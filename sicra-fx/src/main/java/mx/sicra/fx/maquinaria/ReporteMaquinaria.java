package mx.sicra.fx.maquinaria;

/** Reportes del periodo de Maquinaria (los genera Pineapple con los datos del núcleo). */
public enum ReporteMaquinaria {
    COSTO_POR_EQUIPO("Costo de mantenimiento por equipo", "RP-123",
            "Total y desglose (mano de obra, insumos, servicios) por equipo en el periodo.", true),
    DETALLE_GASTOS("Detalle de gastos por equipo", "RP-125",
            "Cada gasto renglón por renglón (folio, fecha, concepto, documento, importe), agrupado por equipo.", true),
    COSTO_HORA_KM("Costo por hora / km", "RP-128",
            "Comparativo de la flota: costo de mantenimiento entre las horas o km recorridos en el periodo.", true),
    PREVENTIVO_CORRECTIVO("Preventivo vs. correctivo", "RP-129",
            "Proporción y costo de cada tipo de mantenimiento por equipo en el periodo.", true),
    VENCIMIENTOS("Vencidos y próximos", "RP-126",
            "Semáforo imprimible de los planes de mantenimiento (estado de hoy; no usa el periodo).", false);

    private final String titulo, clave, descripcion;
    private final boolean conPeriodo;

    ReporteMaquinaria(String titulo, String clave, String descripcion, boolean conPeriodo) {
        this.titulo = titulo;
        this.clave = clave;
        this.descripcion = descripcion;
        this.conPeriodo = conPeriodo;
    }

    public String titulo() {
        return titulo;
    }

    public String clave() {
        return clave;
    }

    public String descripcion() {
        return descripcion;
    }

    public boolean conPeriodo() {
        return conPeriodo;
    }
}
