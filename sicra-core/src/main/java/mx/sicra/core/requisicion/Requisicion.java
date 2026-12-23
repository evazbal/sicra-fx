package mx.sicra.core.requisicion;

import java.time.LocalDateTime;

/**
 * Requisición de insumos guardada.
 *
 * @param importe Σ dosis × último precio × unidades de sus aplicaciones (lo requerido, sin descontar inventario)
 */
public record Requisicion(int id, LocalDateTime fecha, String descripcion, int aplicaciones, double importe) {
}
