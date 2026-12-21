package mx.sicra.core.programas;

import java.time.LocalDate;

/**
 * El encabezado capturado de una aplicación del programa (tabla {@code aplicaciones}). Los insumos van aparte (sus
 * {@link RenglonDiseno}). {@link ProgramasServicio#validarAplicacion} lo normaliza y verifica.
 *
 * @param idZona        zona de producción (la del programa): la banda del semáforo
 * @param densidad      plantas/ha (la del programa)
 * @param etapaObjetivo clave de {@code cat_etapa_cultivo} o {@code null} (sin especificar)
 */
public record DatosAplicacion(int idPrograma, int idZona, String descripcion, LocalDate fecha, int volAgua,
        int densidad, boolean objetivoNutrimental, String etapaObjetivo, String observaciones) {
}
