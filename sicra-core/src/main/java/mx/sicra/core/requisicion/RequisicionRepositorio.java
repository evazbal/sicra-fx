package mx.sicra.core.requisicion;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Requisiciones de insumos (requisicioninsumos + detallerequisicion). */
public interface RequisicionRepositorio {

    /** Las vigentes (Status 1) de la empresa, la más reciente primero. */
    List<Requisicion> requisiciones(int idEmpresa) throws SQLException;

    Optional<Requisicion> requisicion(int id, int idEmpresa) throws SQLException;

    List<PedidoCompra> detalle(int id) throws SQLException;

    /** Aplicaciones de los programas de la empresa, la más reciente primero. */
    List<AplicacionCompra> aplicaciones(int idEmpresa) throws SQLException;

    /** De los ids dados, los que son de programas de la empresa. */
    Set<Integer> aplicacionesDeLaEmpresa(Set<Integer> ids, int idEmpresa) throws SQLException;

    /** Alta con su detalle en una transacción; devuelve el folio. */
    int crear(int idEmpresa, String descripcion, List<PedidoCompra> pedidos) throws SQLException;

    /** Cambia descripción y detalle (se reemplaza) en una transacción. */
    void actualizar(int id, String descripcion, List<PedidoCompra> pedidos) throws SQLException;

    /** Baja lógica: Status 0 (el detalle se conserva). */
    void darDeBaja(int id) throws SQLException;
}
