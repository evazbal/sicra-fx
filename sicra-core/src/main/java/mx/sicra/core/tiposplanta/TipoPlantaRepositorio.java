package mx.sicra.core.tiposplanta;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos de los tipos de planta. Las reglas están en {@link TipoPlantaServicio}. */
public interface TipoPlantaRepositorio {

    /** Por cultivo y nombre; {@code idCultivo} null = todos. */
    List<TipoPlanta> listar(Integer idCultivo) throws SQLException;

    Optional<TipoPlanta> buscar(int id) throws SQLException;

    /** Por nombre dentro del cultivo, sin distinguir mayúsculas. */
    Optional<TipoPlanta> buscarPorNombre(int idCultivo, String nombre) throws SQLException;

    /** El cultivo existe, está activo y se siembra con material clasificado por tipo de planta. */
    boolean cultivoAdmiteTipoPlanta(int idCultivo) throws SQLException;

    /** @return el id nuevo */
    int insertar(DatosTipoPlanta datos) throws SQLException;

    void actualizar(int id, DatosTipoPlanta datos) throws SQLException;

    /** Melgas sembradas con este material ({@code melgas.idTipoPlanta}); es su único uso. */
    int melgas(int id) throws SQLException;

    void borrar(int id) throws SQLException;
}
