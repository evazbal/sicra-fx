package mx.sicra.core.cosecha;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Acceso a datos de embarques y su detalle de cosecha. */
public interface CosechaRepositorio {

    /** Un trabajo que corre con un repositorio ligado a UNA conexión en transacción. */
    @FunctionalInterface
    interface Trabajo<T> {
        T correr(CosechaRepositorio enTransaccion) throws SQLException;
    }

    /** Corre el trabajo en una transacción: todo o nada. */
    <T> T enTransaccion(Trabajo<T> t) throws SQLException;

    /** Embarques de la empresa, del más reciente al más antiguo. */
    List<ResumenEmbarque> embarques(int idEmpresa) throws SQLException;

    /** El embarque con sus bloques (en el orden de captura); vacío si ya no existe. */
    Optional<CapturaEmbarque> captura(int idEmbarque) throws SQLException;

    /** Tamaños de fruta activos, en el orden del catálogo. */
    List<TamanoFruta> tamanos() throws SQLException;

    /** Cultivos cuya unidad de cosecha por omisión es la pieza (fruta): a ellos aplica el modelo de estibas. */
    Set<Integer> cultivosPorPieza() throws SQLException;

    /** Abonos de cobranza del embarque. */
    Cobros cobros(int idEmbarque) throws SQLException;

    int insertarCabecera(int idEmpresa, Embarque e) throws SQLException;

    void actualizarCabecera(Embarque e) throws SQLException;

    /** Borra el detalle del embarque y escribe estos bloques; los de «último corte» marcan su melga como cosechada. */
    void reemplazarBloques(int idEmbarque, List<Bloque> bloques) throws SQLException;

    /** Borra el embarque y su detalle (no regresa melgas a «sin cosechar»). */
    void eliminar(int idEmbarque) throws SQLException;

    /** Deja constancia en la bitácora de auditoría (INSERT, UPDATE o DELETE de {@code embarques}). */
    void auditar(String operacion, int idEmbarque);
}
