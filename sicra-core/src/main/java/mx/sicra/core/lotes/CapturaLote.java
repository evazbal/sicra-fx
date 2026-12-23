package mx.sicra.core.lotes;

import java.time.LocalDate;

/**
 * Lo capturado en la ficha de un lote, antes de aplicar las reglas.
 *
 * @param id               0 = lote nuevo
 * @param objetivoFecha    inducción objetivo si el cultivo se induce; si no, cosecha objetivo
 * @param objetivoCiclo    días de siembra a ese objetivo (null = vacío)
 * @param siembra          solo cultivos que no se subdividen: fecha de siembra de la melga implícita
 * @param densidad         solo cultivos que no se subdividen: plantas/ha
 * @param idVariedad       solo cultivos que no se subdividen: variedad sembrada
 */
public record CapturaLote(int id, int idPredio, int idProgNut, String programa, int idCiclo, String ciclo,
        String nombre, double superficie, CultivoLote cultivo, Integer idEstacion, LocalDate objetivoFecha,
        Integer objetivoCiclo, String fertilidadSuelo, Double rendimientoObjetivo, Double latitud, Double longitud,
        Integer idProtocolo, SistemaCultivo sistema, LocalDate siembra, int densidad, int idVariedad) {
}
