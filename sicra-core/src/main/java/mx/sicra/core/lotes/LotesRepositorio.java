package mx.sicra.core.lotes;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

/** Acceso a predios, lotes y melgas. */
public interface LotesRepositorio {

    /** Superficie de los lotes de un predio en un ciclo. */
    record SuperficieCiclo(int idCiclo, String ciclo, double superficie) {
    }

    // ---- catálogos
    List<Opcion> ciclos() throws SQLException;

    /** Primero «Sin Estación (Histórico 2024)» (id null); la etiqueta incluye la fuente de datos. */
    List<Opcion> estaciones() throws SQLException;

    List<CultivoLote> cultivos() throws SQLException;

    /** Si el cultivo gestiona melgas reales; ante la duda, sí. */
    boolean seSubdivideEnMelgas(int idCultivo) throws SQLException;

    /** Plantillas de protocolo activas del cultivo; idCultivo ≤ 0 = todas. */
    List<Opcion> protocolos(int idCultivo) throws SQLException;

    /** Plantilla con que se generó el programa; 0 = ninguna. */
    int protocoloBaseDePrograma(int idProgNut) throws SQLException;

    /** Densidad (pl/ha) del programa del lote; 0 = sin programa o sin densidad. */
    int densidadPrograma(int idLote) throws SQLException;

    /** Días de inducción a cosecha (DDTIF), parámetro global; 170 si no está. */
    int diasCosechaPostInduccion() throws SQLException;

    // ---- predios
    List<Predio> predios(int idEmpresa) throws SQLException;

    /** Superficie del predio (ha); null si no existe. */
    Double superficiePredio(int idPredio) throws SQLException;

    boolean tieneVencimientoRenta(int idPredio) throws SQLException;

    LocalDate ultimoVencimientoRenta(int idPredio) throws SQLException;

    /** Vencimientos de renta del predio, del más antiguo al más reciente. */
    List<VencimientoRenta> vencimientosRenta(int idPredio) throws SQLException;

    int insertarVencimientoRenta(int idPredio, LocalDate fecha) throws SQLException;

    void actualizarVencimientoRenta(int id, LocalDate fecha) throws SQLException;

    /** @return true si se borró */
    boolean borrarVencimientoRenta(int id) throws SQLException;

    List<SuperficieCiclo> superficiePorCiclo(int idPredio) throws SQLException;

    int plantasPredio(int idPredio, int idCiclo) throws SQLException;

    int insertarPredio(Predio p) throws SQLException;

    void actualizarPredio(Predio p) throws SQLException;

    Borrado.Predio borrarPredio(int idPredio) throws SQLException;

    // ---- lotes
    List<Lote> lotes(int idPredio) throws SQLException;

    List<Lote> lotes(int idPredio, int idCiclo) throws SQLException;

    Lote lote(int idLote) throws SQLException;

    double superficieLotes(int idPredio, int idCiclo) throws SQLException;

    /** Lotes distintos de la empresa por nombre (el más reciente de cada nombre), para el origen de la melga. */
    List<Opcion> lotesParaOrigen(int idEmpresa) throws SQLException;

    /**
     * Alta del lote, su sistema de cultivo y, si el cultivo no se subdivide, su melga implícita, en una transacción.
     *
     * @param sistema   null = no se guarda
     * @param implicita datos de la melga implícita (se usa solo si el cultivo no se subdivide; null → hoy y 0 plantas)
     */
    int insertarLote(Lote l, SistemaCultivo sistema, MelgaImplicita implicita) throws SQLException;

    /** Cambios del lote, su sistema de cultivo y (si no es null) su melga implícita, en una transacción. */
    void actualizarLote(Lote l, SistemaCultivo sistema, MelgaImplicita implicita) throws SQLException;

    void cambiarEstado(int idLote, boolean activo) throws SQLException;

    Borrado.Lote borrarLote(int idLote) throws SQLException;

    MelgaImplicita melgaImplicita(int idLote) throws SQLException;

    /** Actualiza o crea (lotes de granos que quedaron sin ella) la melga implícita. */
    void guardarMelgaImplicita(int idLote, MelgaImplicita m) throws SQLException;

    SistemaCultivo sistemaCultivo(int idLote) throws SQLException;

    void guardarSistemaCultivo(int idLote, SistemaCultivo sc) throws SQLException;

    // ---- melgas
    /** Melgas activas reales (sin la implícita), por identificación. */
    List<Melga> melgas(int idLote) throws SQLException;

    int insertarMelga(Melga m) throws SQLException;

    void actualizarMelga(Melga m) throws SQLException;

    Borrado.Melga borrarMelga(int idMelga) throws SQLException;

    // ---- croquis
    boolean tieneCroquis(int idLote) throws SQLException;

    /** null = el lote no tiene croquis. */
    Croquis croquis(int idLote) throws SQLException;

    void guardarCroquis(int idLote, String nombreArchivo, byte[] pdf) throws SQLException;

    boolean borrarCroquis(int idLote) throws SQLException;
}
