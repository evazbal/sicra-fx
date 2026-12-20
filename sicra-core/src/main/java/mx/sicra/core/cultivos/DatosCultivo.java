package mx.sicra.core.cultivos;

/**
 * Lo que se captura de un cultivo.
 *
 * @param nombre             nombre común (MAYÚSCULAS, único)
 * @param nombreCientifico   opcional
 * @param idGrupo            grupo de cultivo (fijo después de crear)
 * @param requiereTipoPlanta el material de siembra se clasifica por tipo (hijuelos, retoños…)
 * @param ce                 referencia de CE ({@link ReferenciaCE#VACIA} si no hay)
 */
public record DatosCultivo(String nombre, String nombreCientifico, int idGrupo, boolean requiereTipoPlanta,
        ReferenciaCE ce) {
}
