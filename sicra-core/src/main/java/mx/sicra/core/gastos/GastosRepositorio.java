package mx.sicra.core.gastos;

import java.sql.SQLException;
import java.util.List;

/** Persistencia del gasto de una actividad distribuible y de su reparto por lote. */
public interface GastosRepositorio {

    GastoActividad gasto(int idActividad) throws SQLException;

    /** Lotes de la empresa que pueden recibir gasto, con su superficie en producción y sus fechas. */
    List<LoteVigencia> lotes(int idEmpresa) throws SQLException;

    /** Deja el gasto tal cual (altas, cambios y bajas de renglones) y REEMPLAZA su reparto, todo o nada. */
    void guardar(int idActividad, GastoActividad gasto, List<FilaReparto> filas) throws SQLException;
}
