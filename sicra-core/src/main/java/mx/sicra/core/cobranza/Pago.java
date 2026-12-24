package mx.sicra.core.cobranza;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Un abono de cobranza a un embarque. {@code id} 0 = aún no guardado. El importe se guarda en centavos
 * ({@code DECIMAL(12,2)}).
 */
public record Pago(int id, int idEmbarque, LocalDate fecha, MedioPago medio, String referencia, double importe,
        String comentarios) {

    public Pago {
        referencia = referencia == null ? "" : referencia.strip();
        comentarios = comentarios == null ? "" : comentarios.strip();
    }

    /** Pago nuevo del embarque, con la fecha dada, en efectivo y sin importe. */
    public static Pago nuevo(int idEmbarque, LocalDate fecha) {
        return new Pago(0, idEmbarque, fecha, MedioPago.EFECTIVO, "", 0, "");
    }

    public boolean esNuevo() {
        return id <= 0;
    }

    public Pago conId(int nuevoId) {
        return new Pago(nuevoId, idEmbarque, fecha, medio, referencia, importe, comentarios);
    }

    public Pago conImporte(double nuevoImporte) {
        return new Pago(id, idEmbarque, fecha, medio, referencia, nuevoImporte, comentarios);
    }

    /** Mismos datos capturados (sin comparar el id; importe al centavo). */
    public boolean mismoContenido(Pago o) {
        return o != null && idEmbarque == o.idEmbarque && Objects.equals(fecha, o.fecha) && medio == o.medio
                && referencia.equals(o.referencia) && comentarios.equals(o.comentarios)
                && CalculoCobranza.centavos(importe) == CalculoCobranza.centavos(o.importe);
    }
}
