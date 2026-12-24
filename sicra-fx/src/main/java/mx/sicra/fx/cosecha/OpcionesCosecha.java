package mx.sicra.fx.cosecha;

/**
 * Lo que la pantalla de Cosecha necesita de quien la abre.
 *
 * @param idEmpresa empresa activa (los embarques son por empresa)
 * @param empresa   razón social, para el título
 * @param anfitrion lo que vive en Swing (Cobranza); null = sin esos botones
 * @param alCerrar  al cerrar la ventana; puede ser null
 */
public record OpcionesCosecha(int idEmpresa, String empresa, Anfitrion anfitrion, Runnable alCerrar) {

    /** Pantallas de SiCRA que aún son Swing. Se llaman en el hilo de Swing. */
    public interface Anfitrion {

        /** Cobranza de embarques, con {@code idEmbarque} elegido (0 = ninguno). */
        void cobranza(java.awt.Window w, int idEmbarque);
    }
}
