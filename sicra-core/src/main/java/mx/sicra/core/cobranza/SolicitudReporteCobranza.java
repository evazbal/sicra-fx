package mx.sicra.core.cobranza;

import java.sql.Date;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import mx.sicra.core.cobranza.ReporteCobranza.EstadoFiltro;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Lo elegido en el selector de reportes de Cobranza. {@link #parametros} arma los parámetros del Jasper (sin
 * {@code idEmpresa} ni {@code RazonSocial}, que pone quien lo genera), igual para Swing y JavaFX.
 *
 * @param idLote     0 = todos los lotes
 * @param nombreLote texto del lote para el encabezado («Todos los lotes»)
 * @param inicio     periodo opcional (RP-135); null = sin límite
 * @param embarque   el embarque elegido (RP-134); null si el reporte no lo usa
 */
public record SolicitudReporteCobranza(ReporteCobranza reporte, int idLote, String nombreLote, EstadoFiltro estado,
        LocalDate inicio, LocalDate fin, int anio, ResumenCobranza embarque) {

    public static final String TODOS_LOS_LOTES = "Todos los lotes";

    public SolicitudReporteCobranza {
        if (nombreLote == null || nombreLote.isBlank() || idLote <= 0) {
            nombreLote = idLote <= 0 ? TODOS_LOS_LOTES : nombreLote;
        }
        if (estado == null) {
            estado = EstadoFiltro.TODOS;
        }
    }

    /**
     * Parámetros propios del reporte.
     *
     * @throws ErrorNegocio si falta el embarque (RP-134) o el periodo está al revés
     */
    public Map<String, Object> parametros() {
        Map<String, Object> p = new HashMap<>();
        switch (reporte.filtro()) {
            case LOTE_ESTADO -> {
                lote(p);
                p.put("filtroEstado", estado.ordinal());
                p.put("NombreFiltroEstado", estado.etiqueta());
            }
            case LOTE -> lote(p);
            case LOTE_PERIODO -> {
                if (inicio != null && fin != null && fin.isBefore(inicio)) {
                    throw new ErrorNegocio("La fecha final del periodo es anterior a la inicial.");
                }
                lote(p);
                p.put("FechaInicio", inicio == null ? null : Date.valueOf(inicio));
                p.put("FechaFin", fin == null ? null : Date.valueOf(fin));
            }
            case LOTE_ANIO -> {
                lote(p);
                p.put("Anio", anio);
            }
            case EMBARQUE -> {
                if (embarque == null) {
                    throw new ErrorNegocio("Seleccione un embarque de la lista para su estado de cuenta.");
                }
                ResumenCobranza e = embarque;
                p.put("idEmbarque", e.id());
                p.put("Comprador", e.comprador());
                p.put("FechaEmbarque", e.fecha() == null ? null : Date.valueOf(e.fecha()));
                p.put("LoteCiclo", e.loteCiclo());
                p.put("Calibre", e.calibre().isEmpty() ? "—" : e.calibre());
                p.put("Toneladas", e.pesoNeto() / 1000.0);
                p.put("Facturado", e.facturado());
                p.put("Cobrado", e.cobrado());
                p.put("Saldo", e.saldo());
                p.put("Estado", e.estado() == null ? "" : e.estado().name());
            }
            case NINGUNO -> {
            }
        }
        return p;
    }

    /** Título del visor (el estado de cuenta lleva el folio). */
    public String titulo() {
        return reporte.filtro() == ReporteCobranza.Filtro.EMBARQUE && embarque != null
                ? "Estado de Cuenta - Embarque " + embarque.id() + " - RP-134" : reporte.titulo();
    }

    private void lote(Map<String, Object> p) {
        p.put("idLote", idLote);
        p.put("NombreLoteFiltro", nombreLote);
    }
}
