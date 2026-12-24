package mx.sicra.core.movil;

/**
 * Una persona que participó (el móvil solo marca presencia; salario y jornales los pone la oficina).
 *
 * @param id        idReportePersonal (0 = nueva)
 * @param idSalario insumo de MANO DE OBRA; 0 = sin salario
 * @param idPrecio  tarifa (precioinsumos); 0 = sin salario
 */
public record PersonaReportada(int id, int idEmpleado, String nombre, int idSalario, String salario, int idPrecio,
        double tarifa, double jornales) {

    public PersonaReportada {
        nombre = nombre == null ? "" : nombre;
        salario = salario == null ? "" : salario;
    }

    public boolean conSalario() {
        return idSalario > 0 && idPrecio > 0;
    }

    public PersonaReportada conSalario(int idSal, String nombreSalario, int idPre, double nuevaTarifa) {
        return new PersonaReportada(id, idEmpleado, nombre, idSal, nombreSalario, idPre, nuevaTarifa, jornales);
    }

    public PersonaReportada conJornales(double j) {
        return new PersonaReportada(id, idEmpleado, nombre, idSalario, salario, idPrecio, tarifa, j);
    }

    boolean mismoContenido(PersonaReportada o) {
        return id == o.id && idEmpleado == o.idEmpleado && idSalario == o.idSalario && idPrecio == o.idPrecio
                && Math.abs(jornales - o.jornales) < 5e-7;
    }
}
