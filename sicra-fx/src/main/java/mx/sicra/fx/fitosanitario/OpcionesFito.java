package mx.sicra.fx.fitosanitario;

import java.awt.Window;

/**
 * Lo que la pantalla Fitosanitario integral recibe de quien la abre.
 *
 * @param anfitrion lo que sigue viviendo en la aplicación; null = sin esas funciones
 * @param alCerrar  al cerrarse la ventana, en el hilo de Swing; puede ser null
 */
public record OpcionesFito(Anfitrion anfitrion, Runnable alCerrar) {

    /** Lo que da SiCRA (Swing). */
    public interface Anfitrion {

        /** El ID de hardware de este equipo (informativo, para el catálogo). Cualquier hilo. */
        String hardwareId();

        /** Abre el documento de consulta «Nutrición y plagas». En el hilo de Swing. */
        void fundamento(Window w);
    }
}
