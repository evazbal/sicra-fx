package mx.sicra.fx.eventos;

import java.awt.Window;

/**
 * Lo que Pineapple aporta a la pantalla de Eventos y a las que abre (Aplicación Múltiple y Orden técnica, JavaFX):
 * auditoría y los reportes Jasper/gráficas y «Ver aplicación», que siguen en Swing. Los callbacks del {@link Anfitrion}
 * se llaman en el hilo de Swing.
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

        /** Boleta electrónica de la Aplicación Múltiple recién procesada (resumen por melga). */
        void boletaMultiple(Window duenio, int boleta);

        /** Imprime (o reimprime) una orden técnica del lote. */
        void imprimirOrden(Window duenio, mx.sicra.core.ordentecnica.OrdenTecnica orden, String nombreLote);
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesEventos minimas(int idEmpresa) {
        return new OpcionesEventos(idEmpresa, "", 0, null, null, null);
    }
}
