package mx.sicra.core.programas;

/**
 * Lo que se captura de un programa de nutrición (tabla {@code prognut}). {@link ProgramasServicio#validar} lo
 * normaliza (mayúsculas, espacios) y verifica.
 *
 * @param idZona zona de producción ({@code idBalanceNutrientes}): la banda del semáforo
 * @param ciclo  «AAAA-AAAA», p. ej. 2025-2027
 */
public record DatosPrograma(String nombre, int idCultivo, int idZona, String variedad, String ciclo, String destino,
        int densidad) {
}
