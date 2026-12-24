package mx.sicra.fx.movil;

import mx.sicra.core.lotes.RegistroCambios;

/**
 * Lo que la bandeja de reportes del móvil necesita de quien la abre.
 *
 * @param idEmpresa  empresa activa (catálogo de insumos)
 * @param empresa    razón social, para el título
 * @param idUsuario  quien valida o rechaza (queda en el reporte)
 * @param auditar    bitácora de cambios; puede ser null
 * @param anfitrion  lo que vive en Swing (reportes Jasper); null = sin reportes
 * @param alCerrar   al cerrar la ventana; puede ser null
 */
public record OpcionesBandeja(int idEmpresa, String empresa, int idUsuario, RegistroCambios auditar,
        Anfitrion anfitrion, Runnable alCerrar) {

    /** Lo que sigue en Swing. Se llama en el hilo de Swing. */
    public interface Anfitrion {

        /** La boleta electrónica de lo recién validado (informe 70). */
        void boleta(java.awt.Window w, int boleta);

        /** El desglose de una aplicación del programa (como «Ver aplicación» de Eventos). */
        void verAplicacion(java.awt.Window w, int idAplicacion);
    }
}
