package mx.sicra.core.programas;

import java.time.LocalDate;

/**
 * Una aplicación de la empresa en el selector global de reportes («Aplicaciones…»), de cualquier programa o lote.
 *
 * @param costo costo aplicado en campo: suma de {@code aplicacionesactividades.Costo} (como ProgNutUI)
 * @param lote  lote ligado al programa (el activo, si hay varios), o vacío
 */
public record AplicacionParaReporte(int id, String titulo, LocalDate fecha, int idPrograma, String programa,
        String ciclo, String lote, double costo) {

    /** «Programa · Ciclo», como en el selector de ProgNutUI. */
    public String programaYCiclo() {
        return (programa == null ? "" : programa) + (ciclo == null || ciclo.isBlank() ? "" : "  ·  " + ciclo);
    }
}
