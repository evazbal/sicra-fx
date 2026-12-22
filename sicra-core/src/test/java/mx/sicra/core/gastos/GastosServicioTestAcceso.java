package mx.sicra.core.gastos;

/** Repositorio de gastos en memoria para pruebas de otros paquetes. */
public final class GastosServicioTestAcceso {

    private GastosServicioTestAcceso() {
    }

    public static GastosRepositorio falso() {
        return new GastosServicioTest.Falso();
    }
}
