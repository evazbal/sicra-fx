package mx.sicra.core.gastos;

/**
 * Combustible, refacción o material de la actividad: {@code cantidad × precio}.
 *
 * @param id        0 = aún no guardado
 * @param documento factura o vale (MAYÚSCULAS, hasta 50)
 */
public record RenglonInsumo(int id, int idInsumo, String nombre, String documento, double cantidad, double precio) {

    public double importe() {
        return cantidad * precio;
    }
}
