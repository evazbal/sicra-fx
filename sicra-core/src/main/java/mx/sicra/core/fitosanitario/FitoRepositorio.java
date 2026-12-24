package mx.sicra.core.fitosanitario;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;

/** Acceso a las tablas {@code fito_*} (agentes, fichas por cultivo y sus hijos, relaciones, galería). */
public interface FitoRepositorio {

    /** Un trabajo que corre con un repositorio ligado a UNA conexión en transacción. */
    @FunctionalInterface
    interface Trabajo<T> {
        T correr(FitoRepositorio enTransaccion) throws SQLException;
    }

    /** Corre el trabajo en una transacción: todo o nada. */
    <T> T enTransaccion(Trabajo<T> t) throws SQLException;

    /** Cultivos activos (id → nombre), por nombre. */
    LinkedHashMap<Integer, String> cultivos() throws SQLException;

    /** Etapas base del grupo del cultivo (id → «Clave — Título»), en orden. */
    LinkedHashMap<Integer, String> etapas(int idCultivo) throws SQLException;

    Optional<Integer> cultivoPorNombre(String nombre) throws SQLException;

    /** Cuántas fichas hay por cultivo (id → número). */
    java.util.Map<Integer, Integer> fichasPorCultivo() throws SQLException;

    /** Agentes activos; {@code tipo} null = todos; {@code texto} en nombre común o científico. */
    List<Agente> agentes(TipoAgente tipo, String texto) throws SQLException;

    /** Todos (activos o no), por id: para publicar el catálogo. */
    List<Agente> todosLosAgentes() throws SQLException;

    Optional<Agente> agente(int idAgente) throws SQLException;

    Optional<Agente> agentePorClave(String claveCatalogo) throws SQLException;

    /** La ficha completa (con hijos) del agente en el cultivo. */
    Optional<Ficha> ficha(int idAgente, int idCultivo) throws SQLException;

    /** Las fichas completas del agente en todos los cultivos. */
    List<Ficha> fichasDeAgente(int idAgente) throws SQLException;

    List<Relacion> relaciones(int idAgente) throws SQLException;

    /** Alta (id ≤ 0) o cambio de la base del agente (no toca las columnas de catálogo); devuelve el id. */
    int guardarAgente(Agente a) throws SQLException;

    /** Alta o cambio de la ficha; reemplaza sus umbrales, controles y predisposiciones. Devuelve el id. */
    int guardarFicha(Ficha f) throws SQLException;

    /** Reemplaza las relaciones del agente. */
    void guardarRelaciones(int idAgente, List<Relacion> relaciones) throws SQLException;

    /** Agrega la relación solo si no existe (sincronización, no destructiva). */
    void agregarRelacionSiNoExiste(int idAgente, int idAgenteRel, String tipo, String notas) throws SQLException;

    void catalogoAgente(int idAgente, Catalogo c) throws SQLException;

    void catalogoFicha(int idFicha, Catalogo c) throws SQLException;

    void catalogoFoto(int idFoto, Catalogo c) throws SQLException;

    /** Borra el agente con sus fichas, relaciones y fotos (en cascada). */
    void eliminarAgente(int idAgente) throws SQLException;

    /** Fotos del agente sin bytes, por orden. */
    List<Foto> fotos(int idAgente) throws SQLException;

    byte[] imagen(int idFoto) throws SQLException;

    int agregarFoto(int idAgente, String etiqueta, byte[] imagen, Integer orden) throws SQLException;

    void etiquetaFoto(int idFoto, String etiqueta) throws SQLException;

    void imagenFoto(int idFoto, byte[] imagen) throws SQLException;

    void eliminarFoto(int idFoto) throws SQLException;
}
