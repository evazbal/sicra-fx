package mx.sicra.core.municipios;

/**
 * Lo que el usuario captura de un municipio (sin id ni resúmenes). El servicio lo valida y normaliza con
 * {@link MunicipioServicio#validar(DatosMunicipio)}.
 *
 * @param idEstado clave INEGI del estado; 0 = sin elegir
 */
public record DatosMunicipio(String nombre, int idEstado) {
}
