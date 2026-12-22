package mx.sicra.fx.maquinaria;

import java.awt.Window;

/**
 * Lo que Pineapple aporta a la pantalla de Maquinaria.
 *
 * @param auditar tras guardar o borrar (tabla, operación INSERT/UPDATE/DELETE, id), en un hilo de trabajo
 * @param ficha   «Ficha del equipo…» (RP-127, PDF de Pineapple); {@code null} = sin botón
 * @param alCerrar al cerrar la ventana (el Dashboard refresca su tarjeta de mantenimiento); puede ser {@code null}
 * @param idUsuario usuario de SiCRA (los selectores recuerdan sus últimas elecciones)
 * @param reportes  reportes RP-123..126/128/129 y la boleta RP-124 (Pineapple); {@code null} = sin reportes
 */
public record OpcionesMaquinaria(int idEmpresa, String razonSocial, Auditoria auditar, FichaEquipo ficha,
        Runnable alCerrar, int idUsuario, Reportes reportes) {

    /** Registro de auditoría de Pineapple. */
    public interface Auditoria {
        void registrar(String tabla, String operacion, int id);
    }

    /** Ficha de vida del equipo; se llama en el hilo de Swing. */
    public interface FichaEquipo {
        void mostrar(Window duenio, int idMaquinaria);
    }

    /** Reportes de Pineapple; se llaman en el hilo de Swing. */
    public interface Reportes {
        /** Reporte del periodo (VENCIMIENTOS ignora las fechas). */
        void periodo(Window duenio, ReporteMaquinaria reporte, java.time.LocalDate inicio, java.time.LocalDate fin);

        /** Boleta de una orden de servicio (RP-124). */
        void orden(Window duenio, int idOrden);
    }

    /** Sin nada del anfitrión (pruebas). */
    public static OpcionesMaquinaria minimas(int idEmpresa) {
        return new OpcionesMaquinaria(idEmpresa, "", null, null, null, 0, null);
    }
}
