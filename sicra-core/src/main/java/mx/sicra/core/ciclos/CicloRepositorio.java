package mx.sicra.core.ciclos;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Acceso a los datos de los ciclos. {@link CicloDAO} lo implementa sobre MySQL; las pruebas del
 * servicio usan una versión en memoria. Sin reglas de negocio: esas viven en {@link CicloServicio}.
 */
public interface CicloRepositorio {

    /** Todos los ciclos con el resumen de sus lotes, del más reciente al más antiguo. */
    List<Ciclo> listar() throws SQLException;

    Optional<Ciclo> buscar(int id) throws SQLException;

    Optional<Ciclo> buscarPorNombre(String nombre) throws SQLException;

    /** Inserta el ciclo y devuelve su id. */
    int insertar(String nombre) throws SQLException;

    /**
     * Cambia el nombre del ciclo y, en la MISMA transacción, las copias del nombre en
     * {@code lotes.Ciclo} (por id) y {@code prognut.Ciclo} (por el nombre anterior).
     */
    void renombrar(int id, String nombreNuevo) throws SQLException;

    UsosCiclo usos(int id) throws SQLException;

    void borrar(int id) throws SQLException;
}
