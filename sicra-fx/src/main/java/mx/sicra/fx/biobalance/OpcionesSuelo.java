package mx.sicra.fx.biobalance;

import mx.sicra.core.lotes.RegistroCambios;

/**
 * Lo que la ventana «Análisis de suelo» necesita de quien la abre.
 *
 * @param idEmpresa empresa activa
 * @param empresa   razón social, para el título
 * @param cambios   bitácora de auditoría
 * @param anfitrion reporte, interpretación de IA y referencias (Swing); puede ser null (sin esos botones)
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesSuelo(int idEmpresa, String empresa, RegistroCambios cambios, Anfitrion anfitrion,
        Runnable alCerrar) {

    public OpcionesSuelo {
        cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    /** Lo que sigue en SiCRA (Swing); se llama en el hilo de Swing con la ventana como dueña. */
    public interface Anfitrion {

        /** Reporte PDF del análisis (datos + diagnóstico) en el visor. */
        void imprimir(java.awt.Window w, int idAnalisis);

        /** Interpretación de IA pre-siembra del análisis. */
        void interpretar(java.awt.Window w, int idAnalisis);

        /** Niveles de referencia de macros de suelo por cultivo. */
        void referenciaMacros(java.awt.Window w);

        /** Niveles de referencia de micros de suelo. */
        void referenciaMicros(java.awt.Window w);
    }
}
