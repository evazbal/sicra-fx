package mx.sicra.core.gastos;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Captura del gasto de una actividad distribuible: reglas de los renglones y guardado con reparto a lotes (FUENTE
 * ÚNICA para Gastos Distribuibles y las órdenes de servicio de Maquinaria, en Swing y en JavaFX).
 */
public class GastosServicio {

    /** Unidades, cantidades e importes capturados: hasta 9,999,999.99. */
    public static final double MAXIMO = 9_999_999.99;
    /** Un servicio se reparte en a lo más un año. */
    public static final int DIAS_MAXIMOS = 366;

    private final GastosRepositorio repo;

    public GastosServicio() {
        this(new GastosDAO());
    }

    public GastosServicio(GastosRepositorio repo) {
        this.repo = repo;
    }

    public GastoActividad gasto(int idActividad) throws SQLException {
        return repo.gasto(idActividad);
    }

    /** Revisa los renglones y los devuelve normalizados (documentos en MAYÚSCULAS, 2 decimales en lo capturado). */
    public static GastoActividad validar(GastoActividad g) {
        Set<String> personas = new HashSet<>();
        for (RenglonManoObra r : g.manoObra()) {
            if (!(r.unidades() > 0) || r.unidades() > MAXIMO) {
                throw new ErrorNegocio("Capture las unidades de " + r.nombre() + " (mayores que cero).");
            }
            if (r.tarifa() < 0) {
                throw new ErrorNegocio("La tarifa de " + r.nombre() + " no puede ser negativa.");
            }
            if (!personas.add(r.idEmpleado() + "/" + r.idSalario())) {
                throw new ErrorNegocio(r.nombre() + " aparece dos veces con el salario «" + r.salario()
                        + "»: sume sus unidades en un solo renglón.");
            }
        }
        for (RenglonInsumo r : g.insumos()) {
            if (!(r.cantidad() > 0) || r.cantidad() > MAXIMO) {
                throw new ErrorNegocio("Capture la cantidad de «" + r.nombre() + "» (mayor que cero).");
            }
            if (r.precio() < 0 || r.precio() > MAXIMO) {
                throw new ErrorNegocio("Revise el precio de «" + r.nombre() + "».");
            }
        }
        for (RenglonServicio r : g.servicios()) {
            if (!(r.cantidad() > 0) || r.cantidad() > MAXIMO) {
                throw new ErrorNegocio("Capture la cantidad del servicio «" + r.nombre() + "» (mayor que cero).");
            }
            if (!(r.costo() > 0) || r.costo() > MAXIMO) {
                throw new ErrorNegocio("Capture el costo del servicio «" + r.nombre() + "» (mayor que cero).");
            }
            if (r.inicio() == null || r.fin() == null) {
                throw new ErrorNegocio("Capture las fechas de inicio y fin del servicio «" + r.nombre() + "».");
            }
            if (r.fin().isBefore(r.inicio())) {
                throw new ErrorNegocio("En el servicio «" + r.nombre() + "» el fin es anterior al inicio.");
            }
            if (ChronoUnit.DAYS.between(r.inicio(), r.fin()) + 1 > DIAS_MAXIMOS) {
                throw new ErrorNegocio("El servicio «" + r.nombre() + "» abarca más de un año: divídalo por periodos.");
            }
        }
        return new GastoActividad(g.manoObra().stream().map(r -> r.conUnidades(dos(r.unidades()))).toList(),
                g.insumos().stream().map(r -> new RenglonInsumo(r.id(), r.idInsumo(), r.nombre(), documento(r.documento()),
                        dos(r.cantidad()), r.precio())).toList(),
                g.servicios().stream().map(r -> new RenglonServicio(r.id(), r.idServicio(), r.nombre(),
                        documento(r.documento()), dos(r.cantidad()), dos(r.costo()), r.inicio(), r.fin())).toList());
    }

    static String documento(String s) {
        String d = s == null ? "" : s.trim().replaceAll("\\s+", " ").toUpperCase();
        if (d.length() > 50) {
            throw new ErrorNegocio("El documento «" + d + "» pasa de 50 caracteres.");
        }
        return d;
    }

    static double dos(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    /** Valida y reparte sin guardar (para la orden, que guarda todo en su propia transacción). */
    public Preparado preparar(int idEmpresa, LocalDate fecha, GastoActividad g) throws SQLException {
        if (fecha == null) {
            throw new ErrorNegocio("Capture la fecha de la actividad.");
        }
        GastoActividad v = validar(g);
        return new Preparado(v, v.vacio() ? new Reparto(List.of(), List.of())
                : RepartoGasto.repartir(fecha, v, repo.lotes(idEmpresa)));
    }

    /** Gasto validado y su reparto, listos para escribir. */
    public record Preparado(GastoActividad gasto, Reparto reparto) {
    }

    /** Guarda el gasto de la actividad y vuelve a repartirlo (todo o nada). Devuelve los avisos de días omitidos. */
    public Reparto guardar(int idEmpresa, int idActividad, LocalDate fecha, GastoActividad g) throws SQLException {
        Preparado p = preparar(idEmpresa, fecha, g);
        repo.guardar(idActividad, p.gasto(), p.reparto().filas());
        return p.reparto();
    }

    /** Vuelve a repartir lo ya capturado (p. ej. tras cambiar la fecha de la actividad). */
    public Reparto repartirDeNuevo(int idEmpresa, int idActividad, LocalDate fecha) throws SQLException {
        return guardar(idEmpresa, idActividad, fecha, repo.gasto(idActividad));
    }
}
