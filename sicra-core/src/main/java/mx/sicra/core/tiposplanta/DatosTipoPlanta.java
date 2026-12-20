package mx.sicra.core.tiposplanta;

/**
 * Lo que el usuario captura de un tipo de planta (material de siembra), sin id ni resúmenes. El servicio lo
 * valida y normaliza con {@link TipoPlantaServicio#validar(DatosTipoPlanta)}.
 *
 * @param pesoMedio peso medio del material en gramos; {@code null} si no se conoce
 */
public record DatosTipoPlanta(String nombre, int idCultivo, Double pesoMedio) {
}
