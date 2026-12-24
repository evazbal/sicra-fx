package mx.sicra.core.cobranza;

import java.time.LocalDate;
import mx.sicra.core.servicio.ErrorNegocio;

/** Reglas de captura de un abono (las mismas para la pantalla Swing y la JavaFX). */
public final class ReglasCobranza {

    /** Largos máximos (columnas de {@code cobranza_embarques}). */
    public static final int MAX_REFERENCIA = 100;
    public static final int MAX_COMENTARIOS = 255;
    /** Mayor importe que cabe en {@code DECIMAL(12,2)}. */
    public static final double MAX_IMPORTE = 9_999_999_999.99;

    private ReglasCobranza() {
    }

    /** Lanza {@link ErrorNegocio} con el primer dato que falta o no es válido. */
    public static void validar(Pago p, LocalDate hoy) {
        if (p.idEmbarque() <= 0) {
            throw new ErrorNegocio("Seleccione un embarque de la lista.");
        }
        if (p.fecha() == null) {
            throw new ErrorNegocio("Indique la fecha del pago.");
        }
        if (hoy != null && p.fecha().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha del pago no puede ser posterior a hoy.");
        }
        if (p.medio() == null) {
            throw new ErrorNegocio("Seleccione el medio de pago.");
        }
        if (!(CalculoCobranza.centavos(p.importe()) > 0)) {
            throw new ErrorNegocio("Indique el importe del pago (mayor a cero).");
        }
        if (p.importe() > MAX_IMPORTE) {
            throw new ErrorNegocio("El importe es demasiado grande; revíselo.");
        }
        if (p.referencia().length() > MAX_REFERENCIA) {
            throw new ErrorNegocio("La referencia admite hasta " + MAX_REFERENCIA + " caracteres.");
        }
        if (p.comentarios().length() > MAX_COMENTARIOS) {
            throw new ErrorNegocio("Los comentarios admiten hasta " + MAX_COMENTARIOS + " caracteres.");
        }
    }

    /**
     * Pago con fecha anterior al embarque (un anticipo). Se permite, pero la pantalla avisa antes de guardar por si es
     * un error de captura de la fecha.
     */
    public static boolean esAnticipo(Pago p, LocalDate fechaEmbarque) {
        return p.fecha() != null && fechaEmbarque != null && p.fecha().isBefore(fechaEmbarque);
    }
}
