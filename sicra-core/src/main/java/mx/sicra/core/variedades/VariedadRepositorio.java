package mx.sicra.core.variedades;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos de las variedades. Las reglas están en {@link VariedadServicio}. */
public interface VariedadRepositorio {

    /** Por cultivo y nombre; {@code idCultivo} null = todas. */
    List<Variedad> listar(Integer idCultivo) throws SQLException;

    Optional<Variedad> buscar(int id) throws SQLException;

    /** Por nombre dentro del cultivo, sin distinguir mayúsculas. */
    Optional<Variedad> buscarPorNombre(int idCultivo, String nombre) throws SQLException;

    boolean existeCultivo(int idCultivo) throws SQLException;

    /** @return el id nuevo */
    int insertar(DatosVariedad datos) throws SQLException;

    /**
     * Actualiza la variedad y, si cambió el nombre, los programas nutricionales cuyo texto era exactamente el
     * nombre anterior; todo en una transacción.
     */
    void actualizar(int id, DatosVariedad datos) throws SQLException;

    UsosVariedad usos(int id) throws SQLException;

    void borrar(int id) throws SQLException;
}
