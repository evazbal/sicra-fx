package mx.sicra.core.insumos.catalogo;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos del catálogo de insumos ({@code insumos}, {@code nutrientes}, ingredientes, receta, precio). */
public interface InsumosCatalogoRepositorio {

    /** Por nombre; con {@code incluirInactivos} también los dados de baja. */
    List<InsumoListado> listar(boolean incluirInactivos) throws SQLException;

    /** Completo: datos, composición, ingredientes activos, receta (si es mezcla) y último precio. */
    Optional<FichaInsumo> buscar(int id) throws SQLException;

    /** Activas, por id, con «(sin especificar)» al inicio. */
    List<UnidadMedida> unidades() throws SQLException;

    /** Catálogo de ingredientes activos (solo los activos), por nombre. */
    List<IngredienteActivo> ingredientesActivos() throws SQLException;

    /** Activos, que no son mezcla y distintos de {@code idExcluir}, por nombre. */
    List<CandidatoComponente> candidatosComponente(int idExcluir) throws SQLException;

    /** Los datos de cada componente de una receta (composición, densidad, unidad, último precio) para derivar. */
    List<CalculadoraMezcla.Componente> resolver(List<ComponenteMezcla> receta) throws SQLException;

    /**
     * Alta en una transacción: insumo, composición (si la lleva), ingredientes activos y su precio inicial; una
     * mezcla guarda su receta y la deriva (composición, ingredientes y precio de hoy). Devuelve el id.
     */
    int insertar(DatosInsumo d, PrecioInsumo precioInicial) throws SQLException;

    /** Edición en una transacción (el precio no se toca, salvo el derivado de una mezcla). */
    void actualizar(int id, DatosInsumo d) throws SQLException;

    /**
     * Vuelve a derivar las mezclas que usan este insumo como componente (cada una en su transacción).
     *
     * @return cuántas se actualizaron
     */
    int propagarAMezclas(int idComponente) throws SQLException;

    void cambiarActivo(int id, boolean activo) throws SQLException;

    /** Nombres de las mezclas ACTIVAS que lo usan como componente. */
    List<String> mezclasActivasQueUsan(int id) throws SQLException;

    /** Nombre del PDF de la ficha técnica, o {@code null} para quitarla. */
    void guardarFichaTecnica(int id, String archivo) throws SQLException;

    /** Id de la unidad por su clave (p. ej. KG), 0 si no existe. */
    int idUnidad(String clave) throws SQLException;

    /** NUTRIENTE activos sin CE, pH, solubilidad, densidad o forma de N. */
    List<InsumoIncompleto> incompletos() throws SQLException;
}
