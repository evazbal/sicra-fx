package mx.sicra.core.actividades;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos de categorías de inversión (catinversion) y sus actividades (actividades). */
public interface CategoriasRepositorio {

    /** Todas las categorías, por nombre. */
    List<Categoria> categorias() throws SQLException;

    /** Todas las actividades, por categoría y nombre. */
    List<Actividad> actividades() throws SQLException;

    Optional<Categoria> buscarCategoria(int id) throws SQLException;

    Optional<Actividad> buscarActividad(int id) throws SQLException;

    int insertarCategoria(DatosCategoria d) throws SQLException;

    void actualizarCategoria(int id, DatosCategoria d) throws SQLException;

    /** Cambia el estado de la categoría; si {@code conActividades}, también el de todas sus actividades. */
    void cambiarActivoCategoria(int id, boolean activo, boolean conActividades) throws SQLException;

    void borrarCategoria(int id) throws SQLException;

    int insertarActividad(DatosActividad d) throws SQLException;

    void actualizarActividad(int id, DatosActividad d) throws SQLException;

    void cambiarActivoActividad(int id, boolean activo) throws SQLException;

    void borrarActividad(int id) throws SQLException;
}
