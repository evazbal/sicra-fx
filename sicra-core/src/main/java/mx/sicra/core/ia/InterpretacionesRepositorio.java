package mx.sicra.core.ia;

import java.sql.SQLException;
import java.util.List;

public interface InterpretacionesRepositorio {

    /** Historial de lo interpretado, la más reciente primero. */
    List<InterpretacionGuardada> historial(TipoInterpretacion tipo, int idAnalisis) throws SQLException;

    /** Guarda y devuelve el id nuevo. */
    int guardar(TipoInterpretacion tipo, int idAnalisis, InterpretacionGuardada nueva) throws SQLException;
}
