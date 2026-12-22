package mx.sicra.core.eventos;

import java.time.LocalDate;

/**
 * Lo capturado arriba: fecha, concepto (actividad del catálogo), boleta de campo, observaciones y evento especial.
 *
 * @param status Status tal como se guarda (ver {@link EventoEspecial}); conserva los heredados
 */
public record CabeceraActividad(LocalDate fecha, int idActividad, int boleta, String observaciones, int status) {

    public CabeceraActividad {
        observaciones = observaciones == null ? "" : observaciones.strip();
    }

    public EventoEspecial especial() {
        return EventoEspecial.de(status);
    }

    /** El Status a guardar con la marca elegida: si no cambió, se conserva el guardado (heredados incluidos). */
    public static int status(EventoEspecial elegido, int guardado) {
        return EventoEspecial.de(guardado) == elegido ? guardado : elegido.status();
    }
}
