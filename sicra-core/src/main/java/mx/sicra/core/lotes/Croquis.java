package mx.sicra.core.lotes;

/** El croquis (PDF) guardado de un lote. */
public record Croquis(String nombreArchivo, byte[] pdf) {
}
