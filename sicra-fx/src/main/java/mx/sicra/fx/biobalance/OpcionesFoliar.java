package mx.sicra.fx.biobalance;

import mx.sicra.core.lotes.RegistroCambios;

/**
 * Lo que la ventana «Análisis foliar» necesita de quien la abre.
 *
 * @param idEmpresa empresa activa
 * @param empresa   razón social, para el título
 * @param cambios   bitácora de auditoría
 * @param anfitrion reporte, interpretación de IA y referencias (Swing); puede ser null (sin esos botones)
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesFoliar(int idEmpresa, String empresa, RegistroCambios cambios, Anfitrion anfitrion,
        Runnable alCerrar) {

    public OpcionesFoliar {
        cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    /** Lo que sigue en SiCRA (Swing); se llama en el hilo de Swing con la ventana como dueña. */
    public interface Anfitrion {

        /** Reporte DOP del análisis; con {@code incluirIA}, con la última interpretación de IA guardada. */
        void imprimir(java.awt.Window w, int idAnalisis, boolean incluirIA);

        /** Interpretación de IA del análisis foliar. */
        void interpretar(java.awt.Window w, int idAnalisis);

        /** Fuentes y límites de referencia foliar (modal), con el cultivo preseleccionado (0 = el primero). */
        void referencias(java.awt.Window w, int idCultivo);

        /** Referencia de ECP por etapa (modal). */
        void referenciaEcp(java.awt.Window w);
    }
}
