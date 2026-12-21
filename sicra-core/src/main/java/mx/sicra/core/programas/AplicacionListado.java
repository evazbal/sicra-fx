package mx.sicra.core.programas;

import java.time.LocalDate;

/** Una aplicación en la lista de su programa. */
public record AplicacionListado(int id, String descripcion, LocalDate fecha, int idZona, int volAgua) {
}
