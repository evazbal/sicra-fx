package mx.sicra.fx.salud;

import mx.sicra.core.salud.Hallazgo;

/**
 * Lo que Salud de datos necesita de quien la abre.
 *
 * @param idEmpresa empresa activa (las revisiones son por empresa)
 * @param empresa   razón social, para el título y el texto copiado
 * @param idUsuario quien ignora un hallazgo (queda con su motivo)
 * @param anfitrion lo que vive en Swing («Ir a corregir»); null = sin ir a corregir
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesSalud(int idEmpresa, String empresa, int idUsuario, Anfitrion anfitrion, Runnable alCerrar) {

    /** Lo que sigue en el tablero Swing. Se llama en el hilo de Swing. */
    public interface Anfitrion {

        /** Abre la pantalla donde se corrige el hallazgo, ya posicionada en el registro. */
        void irACorregir(java.awt.Window w, Hallazgo h);
    }
}
