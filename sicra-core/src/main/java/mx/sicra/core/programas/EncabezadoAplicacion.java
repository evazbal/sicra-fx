package mx.sicra.core.programas;

import java.time.LocalDate;

/** Datos generales de una aplicación (tabla {@code aplicaciones}). */
public record EncabezadoAplicacion(int id, int idPrograma, int idZona, String descripcion, LocalDate fecha,
        int volAgua, int densidad, boolean objetivoNutrimental, String etapaObjetivo, String observaciones) {
}
