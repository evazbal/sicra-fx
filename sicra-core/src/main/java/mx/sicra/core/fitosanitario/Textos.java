package mx.sicra.core.fitosanitario;

/** Normaliza los textos del módulo: null y espacios sobrantes → "" (así dos capturas iguales se comparan iguales). */
final class Textos {

    private Textos() {
    }

    static String limpio(String s) {
        return s == null ? "" : s.strip();
    }

    /** Para la BD: vacío → NULL (las columnas enum y la única de nombre científico lo exigen). */
    static String oNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
