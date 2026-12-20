package mx.sicra.core.insumos;

import java.sql.SQLException;
import java.util.List;

/** Lectura de insumos para elegirlos. */
public interface InsumosSeleccionRepositorio {

    /** Activos (Status=1) de las categorías pedidas, por nombre, con existencia y último precio. */
    List<InsumoElegible> listar(ConsultaInsumos consulta) throws SQLException;

    /** Almacenes activos de la empresa, por nombre. */
    List<Almacen> almacenes(int idEmpresa) throws SQLException;
}
