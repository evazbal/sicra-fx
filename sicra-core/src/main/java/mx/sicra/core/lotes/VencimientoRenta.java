package mx.sicra.core.lotes;

import java.time.LocalDate;

/** Fecha de vencimiento de la renta de un predio (tabla rentapredios); un predio puede tener varias (renovaciones). */
public record VencimientoRenta(int id, int idPredio, LocalDate fecha) {
}
