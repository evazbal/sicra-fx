package mx.sicra.core.municipios;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos de los municipios. Las reglas están en {@link MunicipioServicio}. */
public interface MunicipioRepositorio {

    /** Todos, por nombre y estado, con sus usos. */
    List<Municipio> listar() throws SQLException;

    Optional<Municipio> buscar(int id) throws SQLException;

    /** Por nombre dentro del estado, sin distinguir mayúsculas ni acentos. */
    Optional<Municipio> buscarPorNombre(int idEstado, String nombre) throws SQLException;

    /** Los 32 estados, por nombre. */
    List<Estado> estados() throws SQLException;

    boolean existeEstado(int idEstado) throws SQLException;

    /** @return el id nuevo */
    int insertar(DatosMunicipio datos) throws SQLException;

    void actualizar(int id, DatosMunicipio datos) throws SQLException;

    UsosMunicipio usos(int id) throws SQLException;

    void borrar(int id) throws SQLException;
}
