package mx.sicra.core.melgas;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos del selector de melga. */
public interface MelgasSeleccionRepositorio {

    /**
     * Melgas activas (Status=1) de un lote (aunque esté cerrado) o, con {@code idLote}=0, de los lotes activos
     * (y de los cerrados si {@code incluirCerrados}).
     */
    List<MelgaElegible> listar(int idLote, boolean incluirCerrados) throws SQLException;

    /** Una melga cualquiera (para saber el cultivo del origen). */
    Optional<MelgaElegible> buscar(int idMelga) throws SQLException;
}
