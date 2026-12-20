package mx.sicra.core.personal;

import java.util.List;

/**
 * Lo que devuelve el selector: las personas a agregar y el salario que se les aplica a todas.
 *
 * @param descartados marcadas que ya estaban con ese MISMO salario (no se agregan; se le avisó al usuario)
 */
public record SeleccionPersonal(List<Empleado> empleados, Salario salario, List<Empleado> descartados) {

    public SeleccionPersonal {
        empleados = List.copyOf(empleados);
        descartados = List.copyOf(descartados);
    }

    public SeleccionPersonal(List<Empleado> empleados, Salario salario) {
        this(empleados, salario, List.of());
    }

    /** Los ids, en el orden en que se muestran. */
    public int[] ids() {
        return empleados.stream().mapToInt(Empleado::id).toArray();
    }
}
