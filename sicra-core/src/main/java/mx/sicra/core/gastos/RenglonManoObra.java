package mx.sicra.core.gastos;

/**
 * Una persona en la actividad con su salario: {@code tarifa × unidades} (jornales, horas…).
 *
 * @param id       0 = aún no guardado
 * @param idSalario insumo «MANO DE OBRA» (tipo de salario); la misma persona puede ir con otro salario
 * @param idPrecio  precio del salario vigente al agregarla (de ahí sale la tarifa)
 */
public record RenglonManoObra(int id, int idEmpleado, String nombre, int idSalario, String salario, int idPrecio,
        double tarifa, double unidades) {

    public double importe() {
        return tarifa * unidades;
    }

    public RenglonManoObra conUnidades(double u) {
        return new RenglonManoObra(id, idEmpleado, nombre, idSalario, salario, idPrecio, tarifa, u);
    }
}
