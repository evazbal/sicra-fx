package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a planes ({@code maquinaria_plan_mtto}), perfiles ({@code maquinaria_perfil_*}) y el insumo de alertas. */
public interface PlanesRepositorio {

    List<PlanMtto> planes(int idMaquinaria) throws SQLException;

    Optional<PlanMtto> plan(int id) throws SQLException;

    /** Inserta los planes de un equipo, TODOS o ninguno; devuelve sus ids. */
    List<Integer> insertarPlanes(int idMaquinaria, List<DatosPlan> planes) throws SQLException;

    void actualizarPlan(int id, DatosPlan d) throws SQLException;

    void borrarPlan(int id) throws SQLException;

    /** Mantenimientos de ese servicio ya registrados en el equipo (con o sin plan). */
    int mantenimientos(int idMaquinaria, int idServicio) throws SQLException;

    /**
     * Planes ACTIVOS de equipos no dados de baja de la empresa, con su referencia (último mantenimiento del servicio
     * o la base del plan) y la lectura actual; {@code estado} viene {@code null} (lo pone el motor).
     */
    List<AlertaMtto> referencias(int idEmpresa) throws SQLException;

    List<PerfilMtto> perfiles() throws SQLException;

    Optional<PerfilMtto> perfil(int id) throws SQLException;

    Optional<PerfilMtto> perfilPorNombre(String nombre) throws SQLException;

    /** Inserta el perfil con sus renglones, todo o nada; devuelve su id. */
    int insertarPerfil(DatosPerfil d, List<RenglonPerfil> renglones) throws SQLException;

    void actualizarPerfil(int id, DatosPerfil d) throws SQLException;

    /** Borra el perfil y sus renglones (la plantilla; los equipos ya configurados no cambian). */
    void borrarPerfil(int id) throws SQLException;

    List<RenglonPerfil> renglones(int idPerfil) throws SQLException;

    int insertarRenglon(int idPerfil, int idServicio, CriterioMtto c) throws SQLException;

    void actualizarRenglon(int id, int idServicio, CriterioMtto c) throws SQLException;

    void borrarRenglon(int id) throws SQLException;
}
