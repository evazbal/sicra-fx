package mx.sicra.core.cultivos;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos del catálogo de cultivos (cat_cultivo + cultivo_ce_referencia). */
public interface CultivosRepositorio {

    List<GrupoCultivo> grupos() throws SQLException;

    /** Todos (activos y no), con grupo, referencia de CE y usos, por nombre. */
    List<FichaCultivo> listar() throws SQLException;

    Optional<FichaCultivo> buscar(int id) throws SQLException;

    /** Por nombre, sin distinguir mayúsculas ni espacios de más. */
    Optional<FichaCultivo> buscarPorNombre(String nombre) throws SQLException;

    /** Inserta el cultivo (activo) y su referencia de CE si tiene datos; devuelve el id. */
    int insertar(DatosCultivo d) throws SQLException;

    /** Actualiza nombre, nombre científico, tipo de planta y la referencia de CE (vacía = se borra). */
    void actualizar(int id, DatosCultivo d) throws SQLException;

    void cambiarActivo(int id, boolean activo) throws SQLException;

    /** Borra el cultivo (su referencia de CE se va en cascada). */
    void borrar(int id) throws SQLException;
}
