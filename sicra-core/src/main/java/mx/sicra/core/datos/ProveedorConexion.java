package mx.sicra.core.datos;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * De dónde saca un DAO sus conexiones. En la aplicación es el pool ({@link #POOL}); las pruebas pueden
 * dar otra. Quien recibe la conexión la cierra (try-with-resources).
 */
@FunctionalInterface
public interface ProveedorConexion {

    Connection abrir() throws SQLException;

    /** El pool único de SiCRA (el mismo que usan las pantallas Swing). */
    ProveedorConexion POOL = PoolConexiones::obtenerConexion;
}
