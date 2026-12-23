package mx.sicra.core.lotes;

import java.time.LocalDate;

/**
 * Un lote de un predio en un ciclo. Los objetivos se guardan como inducción y cosecha (cosecha = inducción + DDTIF en
 * los cultivos con inducción; ver {@link ReglasLotes#objetivoLote}).
 *
 * @param idEstacion   estación climática; null = sin estación (histórico)
 * @param idProtocolo  plantilla de protocolo; null = ninguna
 * @param latitud      grados decimales con signo (S negativo); null = sin georreferencia
 */
public record Lote(int id, int idPredio, int idProgNut, String programa, String cicloPrograma, int idCiclo,
        String ciclo, String nombre, double superficie, boolean activo, Integer idEstacion,
        LocalDate cosechaObjetivo, Integer cicloObjetivoDias, LocalDate induccionObjetivo, Integer cicloInduccionDias,
        String fertilidadSuelo, int idCultivo, Double rendimientoObjetivo, Double latitud, Double longitud,
        Integer idProtocolo) {

    public String estado() {
        return activo ? "ACTIVO" : "CERRADO";
    }

    public Lote conId(int nuevoId) {
        return new Lote(nuevoId, idPredio, idProgNut, programa, cicloPrograma, idCiclo, ciclo, nombre, superficie,
                activo, idEstacion, cosechaObjetivo, cicloObjetivoDias, induccionObjetivo, cicloInduccionDias,
                fertilidadSuelo, idCultivo, rendimientoObjetivo, latitud, longitud, idProtocolo);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
