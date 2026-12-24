package mx.sicra.core.movil;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Un reporte de actividad mandado desde SiCRA Móvil (encabezado de la bandeja).
 *
 * @param idMelga        melga principal (la primera que marcó el encargado)
 * @param idPrograma     programa de nutrición del lote (para sus aplicaciones); 0 = sin programa
 * @param boleta         boleta asignada al validar; 0 = aún no
 * @param statusAplicado Status con que se pasó a producción (evento especial); 0 = no aplicado
 */
public record ReporteCampo(int id, LocalDate fechaActividad, LocalDateTime fechaReporte, String reportante,
        int idMelga, int idLote, int idPrograma, String ubicacion, int idActividad, String actividad, int boleta,
        String observaciones, EstadoReporte estado, String motivoRechazo, int statusAplicado, int insumos) {

    public ReporteCampo {
        reportante = reportante == null ? "" : reportante;
        ubicacion = ubicacion == null ? "" : ubicacion;
        actividad = actividad == null ? "" : actividad;
        observaciones = observaciones == null ? "" : observaciones;
        motivoRechazo = motivoRechazo == null ? "" : motivoRechazo;
    }

    public boolean pendiente() {
        return estado == EstadoReporte.PENDIENTE;
    }
}
