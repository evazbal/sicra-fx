package mx.sicra.fx.maquinaria;

import java.awt.Window;

/**
 * Lo que Pineapple aporta a la pantalla de Maquinaria.
 *
 * @param auditar tras guardar o borrar (tabla, operación INSERT/UPDATE/DELETE, id), en un hilo de trabajo
 * @param ficha   «Ficha del equipo…» (RP-127, PDF de Pineapple); {@code null} = sin botón
 * @param alCerrar al cerrar la ventana (el Dashboard refresca su tarjeta de mantenimiento); puede ser {@code null}
 * @param idUsuario usuario de SiCRA (los selectores recuerdan sus últimas elecciones)
 */
public record OpcionesMaquinaria(int idEmpresa, String razonSocial, Auditoria auditar, FichaEquipo ficha,
        Runnable alCerrar, int idUsuario) {

    /** Registro de auditoría de Pineapple. */
    public interface Auditoria {
        void registrar(String tabla, String operacion, int id);
    }

    /** Ficha de vida del equipo; se llama en el hilo de Swing. */
    public interface FichaEquipo {
        void mostrar(Window duenio, int idMaquinaria);
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesMaquinaria minimas(int idEmpresa) {
        return new OpcionesMaquinaria(idEmpresa, "", null, null, null, 0);
    }
}
