package mx.sicra.core.eventos;

/**
 * Una persona en la mano de obra de la actividad.
 *
 * @param id       idManoObraActividad (0 = nuevo)
 * @param idSalario tipo de salario (insumo de MANO DE OBRA)
 * @param idPrecio  tarifa del salario (precioinsumos)
 * @param unidades  jornales o tareas realizadas
 * @param porTarea  salario por tarea
 */
public record RenglonPersona(int id, int idEmpleado, String nombre, int idSalario, String salario, int idPrecio,
        double tarifa, double unidades, boolean porTarea) {

    public RenglonPersona {
        nombre = nombre == null ? "" : nombre;
        salario = salario == null ? "" : salario;
    }

    /** tarifa × unidades (igual que v_mano_obra_actividad). */
    public double importe() {
        return tarifa * unidades;
    }

    public RenglonPersona conUnidades(double u, boolean tarea) {
        return new RenglonPersona(id, idEmpleado, nombre, idSalario, salario, idPrecio, tarifa, u, tarea);
    }

    public RenglonPersona conSalario(int idSal, String nombreSalario, int idPre, double nuevaTarifa) {
        return new RenglonPersona(id, idEmpleado, nombre, idSal, nombreSalario, idPre, nuevaTarifa, unidades, porTarea);
    }
}
