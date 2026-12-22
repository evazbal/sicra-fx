package mx.sicra.fx.gastos;

import java.awt.Window;

/**
 * Lo que Pineapple aporta a la pantalla de Gastos Distribuibles.
 *
 * @param auditar     tras guardar, repartir o borrar (tabla, operación INSERT/UPDATE/DELETE, id), en un hilo de trabajo
 * @param idUsuario   usuario de SiCRA (los selectores recuerdan sus últimas elecciones)
 * @param reporteLote «Reporte por lote…» (Jasper de Pineapple); {@code null} = sin botón
 * @param abrirOrden  «Abrir en Maquinaria» para el costo de una orden de servicio; {@code null} = sin botón
 */
public record OpcionesGastos(int idEmpresa, String razonSocial, Auditoria auditar, int idUsuario,
        ReporteLote reporteLote, AbrirOrden abrirOrden) {

    /** Registro de auditoría de Pineapple. */
    public interface Auditoria {
        void registrar(String tabla, String operacion, int id);
    }

    /** Detalle de gastos distribuidos de un lote; se llama en el hilo de Swing. */
    public interface ReporteLote {
        void mostrar(Window duenio, int idLote, String nombreLote);
    }

    /** Abre Maquinaria en la orden de servicio; se llama en el hilo de Swing. */
    public interface AbrirOrden {
        void abrir(Window duenio, int idMaquinaria, int idOrden);
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesGastos minimas(int idEmpresa) {
        return new OpcionesGastos(idEmpresa, "", null, 0, null, null);
    }
}
