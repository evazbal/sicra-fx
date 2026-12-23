package mx.sicra.core.lotes;

import java.time.LocalDate;

/**
 * Una melga (sitio de producción) de un lote.
 *
 * @param idTipoPlanta  0 = sin tipo de planta (cultivos que no lo exigen)
 * @param origenIdLote  lote de la empresa del que viene el material de siembra; null = no es de un lote
 * @param origenExterno origen fuera de la empresa (texto libre); null = no capturado
 */
public record Melga(int id, String identificacion, int idLote, int idTipoPlanta, String tipoPlanta, int idVariedad,
        String variedad, double superficie, int noPlantas, LocalDate fechaSiembra, boolean cosechada,
        boolean distribuible, LocalDate cosechaObjetivo, LocalDate induccionObjetivo, Integer origenIdLote,
        String origenExterno, String origenNombre) {

    public double densidad() {
        return ReglasLotes.densidad(noPlantas, superficie);
    }

    public Melga conId(int nuevoId) {
        return new Melga(nuevoId, identificacion, idLote, idTipoPlanta, tipoPlanta, idVariedad, variedad, superficie,
                noPlantas, fechaSiembra, cosechada, distribuible, cosechaObjetivo, induccionObjetivo, origenIdLote,
                origenExterno, origenNombre);
    }

    @Override
    public String toString() {
        return identificacion;
    }
}
