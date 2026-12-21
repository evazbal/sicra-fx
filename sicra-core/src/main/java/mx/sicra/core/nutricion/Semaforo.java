package mx.sicra.core.nutricion;

/**
 * Semáforo de balance: K (referencia, 1.00 si hay K) y las relaciones N/K, P/K, Ca/K, Mg/K y S/K contra la banda de
 * la zona de producción. Fuente única del color: la pantalla y los reportes solo lo traducen a su color.
 */
public record Semaforo(Celda k, Celda n, Celda p, Celda ca, Celda mg, Celda s) {

    public enum Color {
        VERDE, AMARILLO, ROJO, BLANCO
    }

    /** Color y texto de una relación (cruda con 2 decimales, «0.00» o «>>K»). */
    public record Celda(Color color, String texto) {
    }
}
