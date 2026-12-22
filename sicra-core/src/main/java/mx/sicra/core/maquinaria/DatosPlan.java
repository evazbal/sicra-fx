package mx.sicra.core.maquinaria;

import java.time.LocalDate;

/**
 * Lo capturable de un plan.
 *
 * @param fechaBase   desde cuándo se cuenta mientras no haya un mantenimiento de ese servicio
 * @param lecturaBase lectura del medidor en {@code fechaBase} (se registra también en Lecturas)
 */
public record DatosPlan(int idServicio, CriterioMtto criterio, LocalDate fechaBase, Double lecturaBase,
        boolean activo) {
}
