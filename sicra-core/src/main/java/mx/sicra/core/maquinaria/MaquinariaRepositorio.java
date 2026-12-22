package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a {@code maquinaria} y {@code catalogo_servicio_mtto}. */
public interface MaquinariaRepositorio {

    /** Todos los equipos de la empresa (también los de baja), por No. económico. */
    List<Equipo> equipos(int idEmpresa) throws SQLException;

    Optional<Equipo> equipo(int id) throws SQLException;

    /** Otro equipo de la empresa con el mismo No. económico (sin distinguir mayúsculas). */
    Optional<Equipo> equipoPorNoEconomico(int idEmpresa, String noEconomico) throws SQLException;

    int insertarEquipo(int idEmpresa, DatosEquipo d) throws SQLException;

    void actualizarEquipo(int id, DatosEquipo d) throws SQLException;

    void cambiarEstatus(int id, EstatusEquipo estatus) throws SQLException;

    void borrarEquipo(int id) throws SQLException;

    /** Todo el catálogo (activos e inactivos), por nombre. */
    List<ServicioMtto> servicios() throws SQLException;

    Optional<ServicioMtto> servicio(int id) throws SQLException;

    Optional<ServicioMtto> servicioPorNombre(String nombre) throws SQLException;

    int insertarServicio(DatosServicio d) throws SQLException;

    void actualizarServicio(int id, DatosServicio d) throws SQLException;

    void cambiarActivoServicio(int id, boolean activo) throws SQLException;

    void borrarServicio(int id) throws SQLException;
}
