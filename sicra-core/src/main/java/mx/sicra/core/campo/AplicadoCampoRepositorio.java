package mx.sicra.core.campo;

import java.sql.SQLException;
import java.util.List;
import mx.sicra.core.nutricion.CalculadoraAplicacion;

/** Lectura de lo REALMENTE APLICADO en campo (insumos de las actividades de melga). */
public interface AplicadoCampoRepositorio {

    /** Aporte de cada insumo aplicado en el lote, con su fecha (incluye la melga «a distribuir»). */
    List<CalculadoraAplicacion.AporteFechado> aportesFechadosLote(int idLote) throws SQLException;

    /** Aporte de cada insumo aplicado en la melga, con su fecha: lo propio + lo repartido de la melga a distribuir. */
    List<CalculadoraAplicacion.AporteFechado> aportesFechadosMelga(int idMelga) throws SQLException;

    /** Cantidad de producto por fecha (solo insumos que aportan nutrientes), sin acumular, del lote. */
    List<DosisFechada> dosisPorFechaLote(int idLote) throws SQLException;

    BaseCampo baseLote(int idLote) throws SQLException;

    BaseCampo baseMelga(int idMelga) throws SQLException;
}
