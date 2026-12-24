package mx.sicra.core.cobranza;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Acceso a datos de la cobranza de embarques. */
public interface CobranzaRepositorio {

    /** Un trabajo que corre con un repositorio ligado a UNA conexión en transacción. */
    @FunctionalInterface
    interface Trabajo<T> {
        T correr(CobranzaRepositorio enTransaccion) throws SQLException;
    }

    /** Corre el trabajo en una transacción: todo o nada. */
    <T> T enTransaccion(Trabajo<T> t) throws SQLException;

    /** Embarques de la empresa con su situación de cobro, del más reciente al más antiguo. */
    List<ResumenCobranza> embarques(int idEmpresa) throws SQLException;

    /** Situación de cobro de un embarque; vacío si ya no existe. */
    Optional<ResumenCobranza> resumen(int idEmbarque) throws SQLException;

    /** Lotes de la empresa («NOMBRE / CICLO»), para el filtro de reportes. */
    List<LoteCobranza> lotes(int idEmpresa) throws SQLException;

    /** Abonos del embarque por fecha. */
    List<Pago> pagos(int idEmbarque) throws SQLException;

    /** Un abono; vacío si ya no existe. */
    Optional<Pago> pago(int idPago) throws SQLException;

    /**
     * Dentro de una transacción, aparta el embarque hasta terminar (otro equipo que cobre el mismo embarque espera):
     * así dos cobros simultáneos no rebasan el saldo. {@code false} si el embarque ya no existe.
     */
    boolean apartarEmbarque(int idEmbarque) throws SQLException;

    int insertar(Pago p) throws SQLException;

    void actualizar(Pago p) throws SQLException;

    void eliminar(int idPago) throws SQLException;

    /** Deja constancia en la bitácora de auditoría (INSERT, UPDATE o DELETE de {@code cobranza_embarques}). */
    void auditar(String operacion, int idPago);
}
