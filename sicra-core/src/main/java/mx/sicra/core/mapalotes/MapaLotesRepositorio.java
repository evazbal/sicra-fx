package mx.sicra.core.mapalotes;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a los datos del Mapa de lotes. */
public interface MapaLotesRepositorio {

    /** Lotes ACTIVOS de los predios de la empresa, ubicados o no, por predio, lote y ciclo. */
    List<LoteEnMapa> listar(int idEmpresa) throws SQLException;

    /** Un lote ACTIVO por id (de cualquier empresa); vacío si no existe o ya no está activo. */
    Optional<LoteEnMapa> buscarActivo(int idLote) throws SQLException;

    /** Guarda la ubicación del lote. */
    void fijarUbicacion(int idLote, double latitud, double longitud) throws SQLException;

    /** Plantilla de mosaicos satelitales y llave CIFRADA (cualquiera puede ser {@code null}); vacío sin V238. */
    Optional<String[]> satelite() throws SQLException;

    /** Guarda la llave satelital ya CIFRADA ({@code null} = quitarla). */
    void guardarLlaveSatelite(String llaveCifrada) throws SQLException;
}
