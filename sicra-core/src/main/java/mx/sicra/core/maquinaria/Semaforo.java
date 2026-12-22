package mx.sicra.core.maquinaria;

/** Estado de un plan de mantenimiento. {@code SIN_DATOS}: falta la referencia para evaluarlo. */
public enum Semaforo {
    SIN_DATOS("SIN DATOS", 3), VERDE("OK", 2), AMARILLO("PRÓXIMO", 1), ROJO("VENCIDO", 0);

    private final String etiqueta;
    private final int orden;

    Semaforo(String etiqueta, int orden) {
        this.etiqueta = etiqueta;
        this.orden = orden;
    }

    /** VENCIDO / PRÓXIMO / OK / SIN DATOS (Dashboard, ficha, reportes y pantallas usan este texto). */
    public String etiqueta() {
        return etiqueta;
    }

    /** Para ordenar: vencidos primero, luego próximos, al día y sin datos. */
    public int orden() {
        return orden;
    }

    /** Requiere atención (Dashboard, reporte de vencimientos). */
    public boolean requiereAtencion() {
        return this == ROJO || this == AMARILLO;
    }

    /** El más crítico de los dos (vencido &gt; próximo &gt; al día &gt; sin datos). */
    static Semaforo peor(Semaforo a, Semaforo b) {
        return gravedad(b) > gravedad(a) ? b : a;
    }

    private static int gravedad(Semaforo s) {
        return switch (s) {
            case ROJO -> 3;
            case AMARILLO -> 2;
            case VERDE -> 1;
            case SIN_DATOS -> 0;
        };
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
