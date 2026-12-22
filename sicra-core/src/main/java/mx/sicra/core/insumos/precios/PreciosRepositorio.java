package mx.sicra.core.insumos.precios;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Acceso a datos de Precios de insumos (lo implementa {@link PreciosDAO}; las pruebas, uno en memoria). */
public interface PreciosRepositorio {

    /** Insumos activos con su último precio, por nombre. */
    List<InsumoConPrecio> insumos() throws SQLException;

    /** Precios del insumo, del más reciente al más antiguo. */
    List<PrecioRegistrado> precios(int idInsumo) throws SQLException;

    /** Un precio por id (con sus usos), si existe. */
    Optional<PrecioRegistrado> precio(int idPrecio) throws SQLException;

    /** Insumo del precio (0 si no existe). */
    int insumoDelPrecio(int idPrecio) throws SQLException;

    /** ¿El insumo es una mezcla (precio derivado de sus componentes)? */
    boolean esMezcla(int idInsumo) throws SQLException;

    /** Precio del insumo en esa fecha, sin contar {@code excluirId} (0 = ninguno), si existe. */
    Optional<PrecioRegistrado> precioEnFecha(int idInsumo, LocalDate fecha, int excluirId) throws SQLException;

    /** Da de alta y devuelve el id nuevo. */
    int alta(int idInsumo, LocalDate fecha, double precio) throws SQLException;

    /** Cambia fecha e importe. */
    void actualizar(int idPrecio, LocalDate fecha, double precio) throws SQLException;

    void borrar(int idPrecio) throws SQLException;

    /** Re-deriva (precio incluido) las mezclas que usan el insumo; devuelve cuántas. */
    int propagarAMezclas(int idInsumo) throws SQLException;
}
