package mx.sicra.core.lotes;

import java.time.LocalDate;

/**
 * Lo capturado en la ficha de una melga.
 *
 * @param id            0 = melga nueva
 * @param objetivoFecha inducción objetivo si el cultivo se induce; si no, cosecha objetivo
 * @param origenIdLote  lote de la empresa de donde viene el material; null = ninguno
 * @param origenOtro    se eligió «Otro origen…» (entonces {@code origenExterno} es obligatorio)
 */
public record CapturaMelga(int id, int idLote, String identificacion, int idTipoPlanta, String tipoPlanta,
        int idVariedad, String variedad, double superficie, int noPlantas, LocalDate siembra, boolean cosechada,
        boolean distribuible, LocalDate objetivoFecha, Integer origenIdLote, boolean origenOtro,
        String origenExterno, boolean requiereTipoPlanta, boolean usaInduccion) {
}
