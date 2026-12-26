package mx.sicra.fx.protocolos;

import mx.sicra.core.lotes.RegistroCambios;

/**
 * Lo que la ventana «Plantillas de protocolo» necesita de quien la abre.
 *
 * @param idEmpresa empresa activa (selector de insumos)
 * @param empresa   razón social, para el título
 * @param idUsuario usuario (el selector recuerda su última categoría)
 * @param cambios   bitácora de auditoría
 * @param anfitrion reporte, exportar/importar y la ventana anterior (Swing); puede ser null
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesProtocolos(int idEmpresa, String empresa, int idUsuario, RegistroCambios cambios,
        Anfitrion anfitrion, Runnable alCerrar) {

    public OpcionesProtocolos {
        cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    /** Lo que sigue en SiCRA (Swing); se llama en el hilo de Swing con la ventana como dueña. */
    public interface Anfitrion {

        /** Reporte del protocolo (eventos, insumos, costos y demanda vs aporte por etapa). */
        void reporte(java.awt.Window w, int idProtocolo);

        /** Exporta la plantilla a un archivo .sicraprot cifrado. */
        void exportar(java.awt.Window w, int idProtocolo, String nombre);

        /** Importa una plantilla .sicraprot (modal); true si se importó. */
        boolean importar(java.awt.Window w);

        /**
         * Demanda vs aporte por etapa del protocolo, con el cálculo de SiCRA (el del reporte). Se llama FUERA del hilo
         * de la pantalla y fuera del de Swing: solo calcula, no muestra nada.
         */
        mx.sicra.core.protocolos.DemandaAporteEtapas demandaAporte(int idProtocolo) throws Exception;

        /**
         * Balance nutrimental (relación nutriente/K vs zona) del evento y del protocolo completo con la zona
         * {@code idZona} (la elegida en la ficha, aunque no esté guardada; 0 = sin zona). {@code idEvento} 0 = solo
         * el protocolo. Se llama fuera de los hilos de pantalla.
         */
        mx.sicra.core.protocolos.BalanceNutrimental balance(int idProtocolo, int idEvento, int ddsEvento, int idZona)
                throws Exception;

        /** Abre la ventana anterior (semáforo, demanda vs aporte, zona, suelo, etapas, crear desde programa). */
        void ventanaAnterior(java.awt.Window w);
    }
}
