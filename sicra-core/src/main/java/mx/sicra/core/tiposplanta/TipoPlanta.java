package mx.sicra.core.tiposplanta;

/**
 * Un tipo de planta del catálogo (material de siembra: hijuelo, corona, vitroplanta…), con el número de
 * melgas que lo usan.
 *
 * @param pesoMedio peso medio en gramos; {@code null} si no se conoce
 */
public record TipoPlanta(int id, String nombre, int idCultivo, String cultivo, Double pesoMedio, int melgas) {

    /** Los datos capturables, para editarlo. */
    public DatosTipoPlanta datos() {
        return new DatosTipoPlanta(nombre, idCultivo, pesoMedio);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
