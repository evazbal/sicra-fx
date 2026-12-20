package mx.sicra.core.municipios;

/**
 * Un municipio del catálogo, con su estado y quién lo usa.
 *
 * @param idEstado    clave INEGI del estado; {@code null} si aún no se captura (municipios anteriores a V237)
 * @param estado      nombre del estado, o {@code null}
 * @param abreviatura abreviatura del estado ("Ver."), o {@code null}
 */
public record Municipio(int id, String nombre, Integer idEstado, String estado, String abreviatura,
        UsosMunicipio usos) {

    /** "ISLA, Ver."; solo el nombre si no tiene estado. */
    public String nombreCompleto() {
        return abreviatura == null ? nombre : nombre + ", " + abreviatura;
    }

    /** Los datos capturables, para editarlo (estado 0 = sin estado). */
    public DatosMunicipio datos() {
        return new DatosMunicipio(nombre, idEstado == null ? 0 : idEstado);
    }

    @Override
    public String toString() {
        return nombreCompleto();
    }
}
