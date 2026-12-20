package mx.sicra.core.proveedores;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a {@code proveedor}. */
public interface ProveedoresRepositorio {

    /** Todos (activos y de baja), por razón social. */
    List<FichaProveedor> listar() throws SQLException;

    Optional<FichaProveedor> buscar(int id) throws SQLException;

    /** Otro proveedor con la misma razón social (sin distinguir mayúsculas). */
    Optional<FichaProveedor> buscarPorRazonSocial(String razonSocial) throws SQLException;

    /** Otro proveedor con el mismo RFC. */
    Optional<FichaProveedor> buscarPorRfc(String rfc) throws SQLException;

    int insertar(DatosProveedor d) throws SQLException;

    void actualizar(int id, DatosProveedor d) throws SQLException;

    void cambiarActivo(int id, boolean activo) throws SQLException;

    void borrar(int id) throws SQLException;
}
