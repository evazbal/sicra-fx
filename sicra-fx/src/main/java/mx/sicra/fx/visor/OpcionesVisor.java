package mx.sicra.fx.visor;

import java.awt.Window;

/**
 * Lo que el visor de PDF necesita del anfitrión (Pineapple).
 *
 * @param titulo              título de la ventana (vacío = «SiCRA - Visor de PDF»)
 * @param anfitrion           correo y Telegram (los implementa Pineapple; en el hilo de Swing); null = sin esos botones
 * @param baseDatos           guardar/eliminar el documento en la BD (p. ej. el croquis del lote); null = sin esos botones
 * @param existeEnBD          si el documento ya está guardado (muestra «Eliminar de la BD»)
 * @param mensajeSinDocumento texto del área vacía (p. ej. tras eliminarlo de la BD: «Lote sin croquis»)
 */
public record OpcionesVisor(String titulo, Anfitrion anfitrion, BaseDatos baseDatos, boolean existeEnBD,
        String mensajeSinDocumento) {

    public OpcionesVisor {
        titulo = titulo == null || titulo.isBlank() ? "SiCRA - Visor de PDF" : titulo;
        mensajeSinDocumento = mensajeSinDocumento == null ? "" : mensajeSinDocumento;
    }

    /** Envíos del documento. Se llaman en el hilo de Swing con la ventana del visor como padre. */
    public interface Anfitrion {

        void correo(Window w, byte[] pdf, String nombre);

        void telegram(Window w, byte[] pdf, String nombre);
    }

    /**
     * Documento guardado en la BD. Se llaman en el hilo de Swing DESPUÉS de que el visor confirmó con el usuario; cada
     * uno informa el resultado y devuelve si se hizo.
     */
    public interface BaseDatos {

        boolean guardar(Window w, byte[] pdf, String nombre);

        boolean eliminar(Window w);
    }

    public static OpcionesVisor de(String titulo, Anfitrion anfitrion) {
        return new OpcionesVisor(titulo, anfitrion, null, false, "");
    }

    public OpcionesVisor conTitulo(String nuevo) {
        return new OpcionesVisor(nuevo, anfitrion, baseDatos, existeEnBD, mensajeSinDocumento);
    }

    public OpcionesVisor conBaseDatos(BaseDatos bd, boolean existe, String mensajeSinDoc) {
        return new OpcionesVisor(titulo, anfitrion, bd, existe, mensajeSinDoc);
    }
}
