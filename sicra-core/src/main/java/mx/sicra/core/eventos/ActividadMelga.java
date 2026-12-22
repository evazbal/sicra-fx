package mx.sicra.core.eventos;

import java.time.LocalDate;

/** Una actividad registrada en una melga (renglón de la lista). */
public record ActividadMelga(int id, int idMelga, LocalDate fecha, int idActividad, String concepto, int boleta,
        String observaciones, int status) {

    public ActividadMelga {
        concepto = concepto == null ? "" : concepto;
        observaciones = observaciones == null ? "" : observaciones;
    }

    public EventoEspecial especial() {
        return EventoEspecial.de(status);
    }

    public CabeceraActividad cabecera() {
        return new CabeceraActividad(fecha, idActividad, boleta, observaciones, status);
    }
}
