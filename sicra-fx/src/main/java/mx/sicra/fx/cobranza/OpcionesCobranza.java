package mx.sicra.fx.cobranza;

import mx.sicra.core.cobranza.SolicitudReporteCobranza;

/**
 * Lo que la pantalla de Cobranza necesita de quien la abre.
 *
 * @param idEmpresa  empresa activa (los embarques son por empresa)
 * @param empresa    razón social, para el título
 * @param idEmbarque embarque a dejar seleccionado al abrir (p. ej. desde Cosecha); 0 = ninguno
 * @param anfitrion  lo que vive en Swing (reportes Jasper); null = sin reportes
 * @param alCerrar   al cerrar la ventana; puede ser null
 */
public record OpcionesCobranza(int idEmpresa, String empresa, int idEmbarque, Anfitrion anfitrion, Runnable alCerrar) {

    /** Lo que sigue en Swing. Se llama en el hilo de Swing. */
    public interface Anfitrion {

        /** Genera y muestra el reporte Jasper pedido. */
        void reporte(java.awt.Window w, SolicitudReporteCobranza solicitud);
    }
}
