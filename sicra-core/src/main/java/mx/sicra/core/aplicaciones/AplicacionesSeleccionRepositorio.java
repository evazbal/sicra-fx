package mx.sicra.core.aplicaciones;

import java.sql.SQLException;
import java.util.List;

/** Acceso a datos del selector de aplicación. */
public interface AplicacionesSeleccionRepositorio {

    /** Aplicaciones del programa (también las que no tienen insumos), con su costo, por fecha. */
    List<AplicacionElegible> listar(int idPrograma) throws SQLException;

    /** Insumos de una aplicación con su dosis y último precio. */
    List<InsumoDeAplicacion> insumos(int idAplicacion) throws SQLException;
}
