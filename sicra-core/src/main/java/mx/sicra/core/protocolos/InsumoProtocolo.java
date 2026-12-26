package mx.sicra.core.protocolos;

/**
 * Un insumo de un evento de la plantilla ({@code det_protocolo_insumos}), con su dosis sugerida por hectárea.
 * {@code repetido}: el mismo insumo aparece más de una vez en el evento (error de captura a corregir).
 */
public record InsumoProtocolo(int id, int idEvento, int idInsumo, String insumo, String fabricante, String unidad,
        double dosis, boolean repetido) {
}
