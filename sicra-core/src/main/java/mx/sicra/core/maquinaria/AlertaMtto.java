package mx.sicra.core.maquinaria;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Un plan activo de un equipo activo, ya evaluado. Lo consumen el Dashboard, la ficha (RP-127), el reporte de
 * vencimientos (RP-126), MaquinariaUI y la pestaña Alertas.
 *
 * @param equipo «(4) JOHN DEERE 6403»
 */
public record AlertaMtto(int idPlan, int idMaquinaria, String noEconomico, String equipo, String servicio,
        UnidadUso unidad, CriterioMtto criterio, LocalDate fechaReferencia, Double lecturaReferencia,
        boolean referenciaEsMantenimiento, Double lecturaActual, EstadoPlan estado) {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Próximo vencimiento: la fecha (calendario), la lectura meta (uso), o las dos. */
    public String proximo() {
        String f = estado.proximaFecha() == null ? "" : FECHA.format(estado.proximaFecha());
        String l = estado.proximaLectura() == null ? ""
                : SerieLecturas.numero(estado.proximaLectura()) + " " + unidad.abreviatura();
        return f.isEmpty() ? l.trim() : l.isEmpty() ? f : f + " o " + l.trim();
    }

    /** «Último servicio 12/05/2026 a 4,100 h» o «Base del plan 01/12/2026». */
    public String referencia() {
        if (fechaReferencia == null && lecturaReferencia == null) {
            return "";
        }
        String f = fechaReferencia == null ? "" : " " + FECHA.format(fechaReferencia);
        String l = lecturaReferencia == null || !unidad.llevaLecturas() ? ""
                : " a " + SerieLecturas.numero(lecturaReferencia) + " " + unidad.abreviatura();
        return (referenciaEsMantenimiento ? "Último servicio" : "Base del plan") + f + l;
    }
}
