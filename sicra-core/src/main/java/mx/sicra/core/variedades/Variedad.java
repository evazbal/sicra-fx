package mx.sicra.core.variedades;

/**
 * Una variedad (o híbrido o clon) del catálogo, con el número de melgas que la usan.
 *
 * @param diasAMadurez ciclo del material en días; {@code null} si no aplica o no se conoce
 */
public record Variedad(int id, String nombre, int idCultivo, String cultivo, TipoVariedad tipo, String obtentor,
        Integer diasAMadurez, int melgas) {

    /** Los datos capturables, para editarla. */
    public DatosVariedad datos() {
        return new DatosVariedad(nombre, idCultivo, tipo, obtentor, diasAMadurez);
    }

    @Override
    public String toString() {
        return nombre;
    }
}
