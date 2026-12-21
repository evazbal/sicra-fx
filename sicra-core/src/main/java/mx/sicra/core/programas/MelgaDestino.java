package mx.sicra.core.programas;

/** Melga real (no distribuible, activa) del lote, y si ya es destino de la aplicación. */
public record MelgaDestino(int id, String identificacion, double superficie, int plantas, boolean seleccionada) {
}
