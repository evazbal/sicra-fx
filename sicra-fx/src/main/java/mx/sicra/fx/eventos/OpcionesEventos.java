package mx.sicra.fx.eventos;

import java.awt.Window;

/**
 * Lo que Pineapple aporta a la pantalla de Eventos: auditoría y lo que sigue en Swing (reportes Jasper/gráficas,
 * Aplicación Múltiple, Orden Técnica y «Ver aplicación»). Los callbacks del {@link Anfitrion} se llaman en el hilo de
 * Swing.
 *
 * @param auditar  tras guardar, mover o borrar (tabla, operación INSERT/UPDATE/DELETE, id), en un hilo de trabajo
 * @param alCerrar al cerrarse la ventana, en el hilo de Swing (p. ej. recargar el Dashboard); puede ser {@code null}
 */
public record OpcionesEventos(int idEmpresa, String razonSocial, int idUsuario, Auditoria auditar,
        Anfitrion anfitrion, Runnable alCerrar) {

    public interface Auditoria {
        void registrar(String tabla, String operacion, Object id);
    }

    /** Dónde está el usuario al pedir un reporte. */
    public record ContextoReporte(int idLote, String nombreLote, int idMelga, int idPrograma, String programa,
            String ciclo, int idActividadMelga, int boleta) {
    }

    public interface Anfitrion {
        /** {@code indice}: 1..21 según {@link EventosControlador#REPORTES}. */
        void reporte(Window duenio, int indice, ContextoReporte contexto);

        void verAplicacion(Window duenio, int idAplicacion, String programa, String ciclo);

        void aplicacionMultiple(Window duenio, int idLote, int idPrograma, String programa, String ciclo,
                Runnable alCerrar);

        void ordenTecnica(Window duenio, int idLote, String nombreLote, int idPrograma, String programa,
                String ciclo);
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesEventos minimas(int idEmpresa) {
        return new OpcionesEventos(idEmpresa, "", 0, null, null, null);
    }
}
