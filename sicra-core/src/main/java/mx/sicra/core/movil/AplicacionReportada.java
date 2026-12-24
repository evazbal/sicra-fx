package mx.sicra.core.movil;

import java.time.LocalDate;

/**
 * Una aplicación del programa del lote hecha en la labor, con sus unidades TOTALES (contenedores, tanques…).
 *
 * @param id idReporteAplicacion (0 = nueva)
 */
public record AplicacionReportada(int id, int idAplicacion, String descripcion, LocalDate fecha, double unidades) {

    public AplicacionReportada {
        descripcion = descripcion == null ? "" : descripcion;
    }

    public AplicacionReportada conUnidades(double u) {
        return new AplicacionReportada(id, idAplicacion, descripcion, fecha, u);
    }

    boolean mismoContenido(AplicacionReportada o) {
        return id == o.id && idAplicacion == o.idAplicacion && Math.abs(unidades - o.unidades) < 5e-7;
    }
}
