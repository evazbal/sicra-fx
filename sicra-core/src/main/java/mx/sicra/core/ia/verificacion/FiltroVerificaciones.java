package mx.sicra.core.ia.verificacion;

import java.time.LocalDate;

/** Filtros de la bitácora (pantalla y reporte). Todos opcionales: caso en blanco = todos, fechas nulas = sin acotar. */
public final class FiltroVerificaciones {
    /** Clave de {@link CasoVerificacion}; en blanco = todos. */
    public String tipoCaso = "";
    /** Día inicial, inclusive; {@code null} = sin límite inferior. */
    public LocalDate fechaDesde;
    /** Día final, inclusive; {@code null} = sin límite. */
    public LocalDate fechaHasta;
    public boolean soloConObservaciones;
    /** Tope de filas: la pantalla avisa cuando se alcanza, en vez de dar a entender que eso es todo. */
    public int limite = 500;

    /** «Filtros — caso: X · desde … · hasta … · sólo con observaciones» (encabezado del reporte). */
    public String descripcion() {
        java.time.format.DateTimeFormatter d = java.time.format.DateTimeFormatter.ofPattern("dd-MM-yyyy");
        StringBuilder sb = new StringBuilder("Filtros — caso: ")
                .append(tipoCaso == null || tipoCaso.isBlank() ? "todos" : CasoVerificacion.etiquetaDe(tipoCaso));
        if (fechaDesde != null) {
            sb.append("  ·  desde ").append(d.format(fechaDesde));
        }
        if (fechaHasta != null) {
            sb.append("  ·  hasta ").append(d.format(fechaHasta));
        }
        if (soloConObservaciones) {
            sb.append("  ·  sólo con observaciones");
        }
        return sb.toString();
    }
}
