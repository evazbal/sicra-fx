package mx.sicra.core.gastos;

import java.time.LocalDate;

/** Lo que se captura arriba del gasto distribuible: la fecha (guía el reparto a lotes) y el concepto del catálogo. */
public record CabeceraGasto(LocalDate fecha, int idActividad) {
}
