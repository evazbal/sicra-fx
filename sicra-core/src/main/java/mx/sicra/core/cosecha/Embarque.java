package mx.sicra.core.cosecha;

import java.time.LocalDate;
import java.util.Objects;

/** Cabecera del embarque (tabla {@code embarques}); id 0 = nuevo. Textos nunca null. */
public record Embarque(int id, LocalDate fecha, double pesoNeto, double precio, Destino destino, Transporte transporte,
        String comprador, String chofer, String placas, String observacion) {

    public Embarque {
        comprador = Textos.limpio(comprador);
        chofer = Textos.limpio(chofer);
        placas = Textos.limpio(placas);
        observacion = Textos.limpio(observacion);
    }

    public static Embarque nuevo(LocalDate fecha) {
        return new Embarque(0, fecha, 0, 0, null, null, "", "", "", "");
    }

    public boolean esNuevo() {
        return id <= 0;
    }

    public double importe() {
        return CalculoCosecha.importe(pesoNeto, precio);
    }

    /** Mismos datos capturados (sin comparar el id). */
    public boolean mismoContenido(Embarque o) {
        return o != null && Objects.equals(fecha, o.fecha) && Textos.igual(pesoNeto, o.pesoNeto)
                && Textos.igual(precio, o.precio) && destino == o.destino && transporte == o.transporte
                && comprador.equals(o.comprador) && chofer.equals(o.chofer) && placas.equals(o.placas)
                && observacion.equals(o.observacion);
    }

    public Embarque conId(int nuevoId) {
        return new Embarque(nuevoId, fecha, pesoNeto, precio, destino, transporte, comprador, chofer, placas,
                observacion);
    }
}
