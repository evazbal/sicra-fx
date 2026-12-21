package mx.sicra.core.campo;

import java.time.LocalDate;

/** Cantidad de producto (kg o L) de los insumos que aportan nutrientes, acumulada hasta una fecha. */
public record DosisFechada(LocalDate fecha, double cantidad) {
}
