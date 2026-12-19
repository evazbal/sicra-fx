package mx.sicra.core.variedades;

/**
 * Lo que el usuario captura de una variedad (sin id ni resúmenes). El servicio lo valida y normaliza con
 * {@link VariedadServicio#validar(DatosVariedad)}.
 */
public record DatosVariedad(String nombre, int idCultivo, TipoVariedad tipo, String obtentor, Integer diasAMadurez) {
}
