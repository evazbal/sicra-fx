package mx.sicra.core.cosecha;

import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import mx.sicra.core.cobranza.CalculoCobranza;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Cosecha: embarques y su detalle por melga. Guarda cabecera y bloques en UNA transacción, solo lo que cambió, y no
 * pisa lo que otra ventana o equipo cambió mientras se editaba.
 */
public class CosechaServicio {

    /** Resultado de {@link #guardar}. */
    public sealed interface Guardado {

        /** Se grabó; {@code captura} es lo releído de la base. */
        record Hecho(CapturaEmbarque captura) implements Guardado {
        }

        /** No había nada distinto de lo leído: no se grabó nada. */
        record SinCambios(CapturaEmbarque captura) implements Guardado {
        }

        /** Otro lo cambió (o lo borró: {@code actual} null) mientras se editaba; no se grabó nada. */
        record EnConflicto(CapturaEmbarque actual) implements Guardado {
        }
    }

    private final CosechaRepositorio repo;

    public CosechaServicio() {
        this(new CosechaDAO());
    }

    public CosechaServicio(CosechaRepositorio repo) {
        this.repo = repo;
    }

    public CosechaRepositorio repositorio() {
        return repo;
    }

    public List<ResumenEmbarque> embarques(int idEmpresa) throws SQLException {
        return repo.embarques(idEmpresa);
    }

    public Optional<CapturaEmbarque> captura(int idEmbarque) throws SQLException {
        return repo.captura(idEmbarque);
    }

    public List<TamanoFruta> tamanos() throws SQLException {
        return repo.tamanos();
    }

    /** Cultivos a los que aplica la captura por estibas (unidad de cosecha por omisión: la pieza). */
    public Set<Integer> cultivosPorPieza() throws SQLException {
        return repo.cultivosPorPieza();
    }

    public Cobros cobros(int idEmbarque) throws SQLException {
        return repo.cobros(idEmbarque);
    }

    /** Un embarque nuevo vacío con la fecha dada. */
    public static CapturaEmbarque nueva(LocalDate fecha) {
        return new CapturaEmbarque(Embarque.nuevo(fecha), List.of());
    }

    /**
     * Graba {@code nueva}. {@code original} es lo leído al empezar a editar (null o embarque nuevo para un alta); si en
     * la base ya no es igual a lo leído, no graba y regresa {@link Guardado.EnConflicto}.
     *
     * @throws ErrorNegocio si falta un dato o no es válido
     */
    public Guardado guardar(int idEmpresa, CapturaEmbarque original, CapturaEmbarque nueva) throws SQLException {
        ReglasCosecha.validar(nueva);
        boolean alta = nueva.embarque().esNuevo();
        if (!alta && original != null && nueva.mismoContenido(original)) {
            return new Guardado.SinCambios(original);
        }
        Guardado g = repo.enTransaccion(r -> {
            int id;
            if (alta) {
                id = r.insertarCabecera(idEmpresa, nueva.embarque());
                r.reemplazarBloques(id, nueva.bloques());
            } else {
                id = nueva.embarque().id();
                CapturaEmbarque actual = r.captura(id).orElse(null);
                if (actual == null || original == null || !actual.mismoContenido(original)) {
                    return new Guardado.EnConflicto(actual);
                }
                if (!nueva.cabeceraIgual(actual)) {
                    noQuedaBajoLoCobrado(r, nueva.embarque());
                    r.actualizarCabecera(nueva.embarque());
                }
                if (!nueva.bloquesIguales(actual)) {
                    r.reemplazarBloques(id, nueva.bloques());
                }
            }
            return new Guardado.Hecho(r.captura(id).orElseThrow(
                    () -> new SQLException("No se pudo releer el embarque " + id)));
        });
        if (g instanceof Guardado.Hecho h) {
            repo.auditar(alta ? "INSERT" : "UPDATE", h.captura().embarque().id());
        }
        return g;
    }

    /**
     * Borra el embarque y su detalle. No se borra si tiene abonos de cobranza: hay que quitarlos antes en Cobranza
     * (antes se borraban en cascada sin avisar).
     *
     * @throws ErrorNegocio si tiene abonos
     */
    public void eliminar(int idEmbarque) throws SQLException {
        repo.enTransaccion(r -> {
            Cobros c = r.cobros(idEmbarque);
            if (c.hay()) {
                throw new ErrorNegocio("El embarque tiene " + c.abonos() + " abono(s) de cobranza por "
                        + moneda(c.importe()) + ". Quítelos primero en Cobranza; así no se pierde el registro de lo "
                        + "cobrado.");
            }
            r.eliminar(idEmbarque);
            return null;
        });
        repo.auditar("DELETE", idEmbarque);
    }

    /**
     * Con abonos registrados, el nuevo importe (peso × precio) no puede quedar por debajo de lo ya cobrado: el saldo
     * sería negativo (decisión del usuario, 24-dic-2026).
     */
    private static void noQuedaBajoLoCobrado(CosechaRepositorio r, Embarque e) throws SQLException {
        Cobros c = r.cobros(e.id());
        double facturado = CalculoCobranza.facturado(e.pesoNeto(), e.precio());
        if (c.hay() && c.importe() > facturado + 0.005) {
            throw new ErrorNegocio("El embarque ya tiene cobrados " + moneda(c.importe()) + " en " + c.abonos()
                    + " abono(s); con este peso y precio su importe sería " + moneda(facturado) + ", menos de lo "
                    + "cobrado. Revise el peso o el precio, o corrija primero los abonos en Cobranza.");
        }
    }

    private static String moneda(double v) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX")).format(v);
    }
}
