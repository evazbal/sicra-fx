package mx.sicra.core.cobranza;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Cobranza de embarques: abonos (alta, cambio y baja). Cada operación corre en UNA transacción con el embarque apartado,
 * de modo que el saldo se revisa con lo que hay en la base en ese momento (dos equipos no cobran dos veces el mismo
 * saldo), solo se graba lo que cambió y no se pisa lo que otro cambió mientras se editaba.
 */
public class CobranzaServicio {

    /** Resultado de {@link #guardar} y {@link #eliminar}. */
    public sealed interface Resultado {

        /** Se grabó; {@code cuenta} es lo releído de la base y {@code pago} el abono grabado (null al eliminar). */
        record Hecho(Pago pago, CuentaEmbarque cuenta) implements Resultado {
        }

        /** No había nada distinto de lo leído: no se grabó nada. */
        record SinCambios(Pago pago) implements Resultado {
        }

        /** Otro cambió (o borró: {@code actual} null) el abono mientras se editaba; no se grabó nada. */
        record EnConflicto(Pago actual) implements Resultado {
        }

        /**
         * El importe rebasa lo que falta por cobrar ({@code disponible}, ya contando lo que el abono editado aportaba);
         * no se grabó nada. La pantalla puede ofrecer ajustarlo a {@code disponible}.
         */
        record ExcedeSaldo(double disponible) implements Resultado {
        }
    }

    private final CobranzaRepositorio repo;

    public CobranzaServicio() {
        this(new CobranzaDAO());
    }

    public CobranzaServicio(CobranzaRepositorio repo) {
        this.repo = repo;
    }

    public CobranzaRepositorio repositorio() {
        return repo;
    }

    public List<ResumenCobranza> embarques(int idEmpresa) throws SQLException {
        return repo.embarques(idEmpresa);
    }

    /** Lotes de la empresa, para el filtro de reportes. */
    public List<LoteCobranza> lotes(int idEmpresa) throws SQLException {
        return repo.lotes(idEmpresa);
    }

    /** El embarque con sus abonos; vacío si ya no existe. */
    public Optional<CuentaEmbarque> cuenta(int idEmbarque) throws SQLException {
        return cuenta(repo, idEmbarque);
    }

    private static Optional<CuentaEmbarque> cuenta(CobranzaRepositorio r, int idEmbarque) throws SQLException {
        Optional<ResumenCobranza> res = r.resumen(idEmbarque);
        if (res.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new CuentaEmbarque(res.get(), r.pagos(idEmbarque)));
    }

    /**
     * Graba {@code nuevo}. {@code original} es el abono leído al empezar a editar (null para un alta); si en la base ya
     * no es igual, no graba y regresa {@link Resultado.EnConflicto}. Si el importe rebasa el saldo regresa
     * {@link Resultado.ExcedeSaldo} sin grabar.
     *
     * @param hoy para no aceptar fechas futuras
     * @throws ErrorNegocio si falta un dato, no es válido o el embarque ya no existe
     */
    public Resultado guardar(Pago original, Pago nuevo, LocalDate hoy) throws SQLException {
        ReglasCobranza.validar(nuevo, hoy);
        Pago aGrabar = nuevo.conImporte(CalculoCobranza.centavos(nuevo.importe()));
        boolean alta = aGrabar.esNuevo();
        if (!alta && original != null && aGrabar.mismoContenido(original)) {
            return new Resultado.SinCambios(original);
        }
        Resultado res = repo.enTransaccion(r -> {
            if (!r.apartarEmbarque(aGrabar.idEmbarque())) {
                throw new ErrorNegocio("El embarque ya no existe (otro equipo lo eliminó). Actualice la lista.");
            }
            CuentaEmbarque cuenta = cuenta(r, aGrabar.idEmbarque()).orElseThrow();
            if (!alta) {
                Pago actual = r.pago(aGrabar.id()).orElse(null);
                if (actual == null || original == null || actual.idEmbarque() != aGrabar.idEmbarque()
                        || !actual.mismoContenido(original)) {
                    return new Resultado.EnConflicto(actual);
                }
            }
            double disponible = cuenta.disponiblePara(aGrabar);
            if (aGrabar.importe() > disponible + 0.005) {
                return new Resultado.ExcedeSaldo(Math.max(0, disponible));
            }
            int id;
            if (alta) {
                id = r.insertar(aGrabar);
            } else {
                id = aGrabar.id();
                r.actualizar(aGrabar);
            }
            return new Resultado.Hecho(aGrabar.conId(id), cuenta(r, aGrabar.idEmbarque()).orElseThrow());
        });
        if (res instanceof Resultado.Hecho h) {
            repo.auditar(alta ? "INSERT" : "UPDATE", h.pago().id());
        }
        return res;
    }

    /**
     * Borra el abono {@code original} (tal como se leyó). Si otro lo cambió o ya lo borró, no hace nada y regresa
     * {@link Resultado.EnConflicto}.
     */
    public Resultado eliminar(Pago original) throws SQLException {
        Resultado res = repo.enTransaccion(r -> {
            r.apartarEmbarque(original.idEmbarque());
            Pago actual = r.pago(original.id()).orElse(null);
            if (actual == null || !actual.mismoContenido(original)) {
                return new Resultado.EnConflicto(actual);
            }
            r.eliminar(original.id());
            return new Resultado.Hecho(null, cuenta(r, original.idEmbarque()).orElse(null));
        });
        if (res instanceof Resultado.Hecho) {
            repo.auditar("DELETE", original.id());
        }
        return res;
    }
}
