package mx.sicra.core.personal;

import java.sql.SQLException;
import java.util.List;

/** Lectura del personal para elegirlo. */
public interface PersonalRepositorio {

    /** Empleados ACTIVOS, por nombre (e id, para homónimos). */
    List<Empleado> activos() throws SQLException;

    /** Grupos de trabajo que tienen al menos un empleado activo, por nombre. */
    List<GrupoTrabajo> gruposConPersonal() throws SQLException;

    /** Salarios: insumos MANO DE OBRA no dados de baja, con su último precio, por nombre. */
    List<Salario> salarios() throws SQLException;
}
