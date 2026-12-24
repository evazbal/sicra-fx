package mx.sicra.core.cosecha;

/** Utilerías internas de texto y números. */
final class Textos {

    private Textos() {
    }

    static String limpio(String s) {
        return s == null ? "" : s.strip();
    }

    /** Iguales a 6 decimales (los valores vienen de columnas double). */
    static boolean igual(double a, double b) {
        return Math.abs(a - b) < 5e-7;
    }
}
