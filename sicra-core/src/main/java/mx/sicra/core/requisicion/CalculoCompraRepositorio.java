package mx.sicra.core.requisicion;

import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Datos para el cálculo de compra. */
public interface CalculoCompraRepositorio {

    /** Requerido directo por insumo = Σ dosis × unidades de cada aplicación, en orden de aparición. */
    Map<Integer, Double> requerido(Map<Integer, Double> unidadesPorAplicacion) throws SQLException;

    Map<Integer, InsumoCompra> insumos(Collection<Integer> ids, int idAlmacen) throws SQLException;

    List<ComponenteReceta> receta(int idMezcla) throws SQLException;
}
