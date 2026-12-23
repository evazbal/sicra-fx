package mx.sicra.core.ordentecnica;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a las órdenes técnicas (tabla ordentecnica). */
public interface OrdenTecnicaRepositorio {

    /** Las del lote, la más reciente primero. */
    List<OrdenTecnica> ordenes(int idLote) throws SQLException;

    Optional<OrdenTecnica> orden(int folio) throws SQLException;

    /** ¿La aplicación es del programa de nutrición del lote? */
    boolean aplicacionDelLote(int idAplicacion, int idLote) throws SQLException;

    /** Alta; devuelve el folio. */
    int crear(OrdenTecnica o) throws SQLException;

    /** Todas las de la empresa (por la aplicación), la más reciente primero, con el nombre del lote. */
    List<OrdenDeEmpresa> ordenesDeLaEmpresa(int idEmpresa) throws SQLException;

    /** Borra la orden si es de la empresa; {@code false} si no existe o es de otra. */
    boolean eliminar(int folio, int idEmpresa) throws SQLException;
}
