package mx.sicra.fx.auditoria;

import java.util.List;
import mx.sicra.core.auditoria.AuditoriaServicio.Movimiento;

/**
 * Lo que la Auditoría de operaciones necesita de quien la abre. La bitácora es de toda la instalación (no por empresa).
 *
 * @param empresa   razón social, para el título y el PDF
 * @param anfitrion lo que vive en Swing (el PDF); null = sin exportar
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesAuditoria(String empresa, Anfitrion anfitrion, Runnable alCerrar) {

    /** Lo que sigue en Swing. Se llama en el hilo de Swing. */
    public interface Anfitrion {

        /** El PDF de los renglones a la vista, con la descripción de los filtros. */
        void exportarPdf(java.awt.Window w, List<Movimiento> movimientos, String filtros);
    }
}
