package mx.sicra.core.personal;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Lectura y escritura del catálogo de personal y de los grupos de trabajo. */
public interface CatalogoPersonalRepositorio {

    /** Todos (activos y de baja), por nombre e id. */
    List<FichaEmpleado> listar() throws SQLException;

    Optional<FichaEmpleado> buscar(int id) throws SQLException;

    /** Empleados (activos o de baja) con ese nombre exacto (sin distinguir mayúsculas). */
    List<FichaEmpleado> buscarPorNombre(String nombre) throws SQLException;

    int insertar(DatosEmpleado d) throws SQLException;

    void actualizar(int id, DatosEmpleado d) throws SQLException;

    void cambiarActivo(int id, boolean activo) throws SQLException;

    void borrar(int id) throws SQLException;

    boolean existeMunicipio(int idMunicipio) throws SQLException;

    // ------------------------------------------------------------------ grupos

    List<ResumenGrupo> grupos() throws SQLException;

    Optional<ResumenGrupo> buscarGrupo(int id) throws SQLException;

    Optional<ResumenGrupo> buscarGrupoPorNombre(String nombre) throws SQLException;

    int insertarGrupo(String nombre) throws SQLException;

    void renombrarGrupo(int id, String nombre) throws SQLException;

    void borrarGrupo(int id) throws SQLException;
}
