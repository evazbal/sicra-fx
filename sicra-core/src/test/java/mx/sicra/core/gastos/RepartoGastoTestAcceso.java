package mx.sicra.core.gastos;

/** Gasto de ejemplo para pruebas de otros paquetes. */
public final class RepartoGastoTestAcceso {

    private RepartoGastoTestAcceso() {
    }

    public static GastoActividad gasto() {
        return RepartoGastoTest.gasto();
    }
}
