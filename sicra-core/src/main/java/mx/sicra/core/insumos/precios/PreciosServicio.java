package mx.sicra.core.insumos.precios;

import java.sql.SQLException;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas de Precios de insumos (PLAN_MIGRACION_JAVAFX «Diseño de Precios de insumos», 22-dic-2026). Las pantallas
 * llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Precio &gt; 0 con fecha.</li>
 *   <li>Sin dos precios del mismo insumo en la misma fecha: el alta (o el cambio de fecha) a una fecha ocupada NO se
 *       guarda; se señala el precio existente.</li>
 *   <li>Un precio en uso (actividades, mano de obra, reportes móviles) solo corrige su importe: la fecha queda fija y
 *       no se borra.</li>
 *   <li>Las mezclas no se capturan a mano: su precio sale de los componentes.</li>
 *   <li>Al guardar o borrar, se re-cotizan las mezclas que usan el insumo.</li>
 * </ul>
 */
public class PreciosServicio {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Resultado de guardar: el id del precio y cuántas mezclas se re-cotizaron. */
    public record Guardado(int idPrecio, int mezclasActualizadas) {
    }

    private final PreciosRepositorio repo;

    public PreciosServicio() {
        this(new PreciosDAO());
    }

    public PreciosServicio(PreciosRepositorio repo) {
        this.repo = repo;
    }

    public List<InsumoConPrecio> insumos() throws SQLException {
        return repo.insumos();
    }

    public List<PrecioRegistrado> precios(int idInsumo) throws SQLException {
        return repo.precios(idInsumo);
    }

    /** Insumo al que pertenece el precio («Ir a corregir»); 0 si no existe. */
    public int insumoDelPrecio(int idPrecio) throws SQLException {
        return repo.insumoDelPrecio(idPrecio);
    }

    /** Valida el importe capturado (sin base). */
    public static void validarImporte(double precio) {
        if (!(precio > 0) || Double.isInfinite(precio)) {
            throw new ErrorNegocio("El precio debe ser mayor que cero.");
        }
    }

    /** Alta de un precio. No se guarda si la fecha ya tiene precio para el insumo. */
    public Guardado alta(int idInsumo, LocalDate fecha, double precio) throws SQLException {
        if (idInsumo <= 0) {
            throw new ErrorNegocio("Seleccione un insumo.");
        }
        validarFecha(fecha);
        validarImporte(precio);
        noMezcla(idInsumo);
        fechaLibre(idInsumo, fecha, 0);
        int id;
        try {
            id = repo.alta(idInsumo, fecha, redondear(precio));
        } catch (SQLException e) {
            throw fechaOcupadaAlGuardar(e, idInsumo, fecha, 0);
        }
        return new Guardado(id, repo.propagarAMezclas(idInsumo));
    }

    /**
     * Corrige un precio. En uso, solo el importe (la fecha debe ser la misma); sin uso, también la fecha, que no puede
     * quedar en una ocupada.
     */
    public Guardado corregir(int idPrecio, LocalDate fecha, double precio) throws SQLException {
        PrecioRegistrado actual = repo.precio(idPrecio)
                .orElseThrow(() -> new ErrorNegocio("El precio ya no existe; vuelva a cargar la lista."));
        int idInsumo = repo.insumoDelPrecio(idPrecio);
        validarFecha(fecha);
        validarImporte(precio);
        noMezcla(idInsumo);
        if (!fecha.equals(actual.fecha())) {
            if (actual.enUso()) {
                throw new ErrorNegocio("Este precio ya se usó en " + usos(actual.usos()) + ": solo se puede corregir "
                        + "su importe, no su fecha. Si el precio cambió, capture un precio nuevo con su fecha.");
            }
            fechaLibre(idInsumo, fecha, idPrecio);
        }
        try {
            repo.actualizar(idPrecio, fecha, redondear(precio));
        } catch (SQLException e) {
            throw fechaOcupadaAlGuardar(e, idInsumo, fecha, idPrecio);
        }
        return new Guardado(idPrecio, repo.propagarAMezclas(idInsumo));
    }

    /** Borra un precio sin uso. */
    public int borrar(int idPrecio) throws SQLException {
        PrecioRegistrado actual = repo.precio(idPrecio)
                .orElseThrow(() -> new ErrorNegocio("El precio ya no existe; vuelva a cargar la lista."));
        int idInsumo = repo.insumoDelPrecio(idPrecio);
        noMezcla(idInsumo);
        if (actual.enUso()) {
            throw new ErrorNegocio("Este precio ya se usó en " + usos(actual.usos()) + " y no se puede borrar; "
                    + "si el importe está mal, corríjalo.");
        }
        repo.borrar(idPrecio);
        return repo.propagarAMezclas(idInsumo);
    }

    /** «N registros» de uso, para avisos («cambiará el costo de …»). */
    public static String usos(int n) {
        return n == 1 ? "1 registro (actividad, mano de obra o reporte móvil)"
                : n + " registros (actividades, mano de obra o reportes móviles)";
    }

    // ------------------------------------------------------------------ reglas

    private static void validarFecha(LocalDate fecha) {
        if (fecha == null) {
            throw new ErrorNegocio("Indique la fecha del precio.");
        }
    }

    private void noMezcla(int idInsumo) throws SQLException {
        if (repo.esMezcla(idInsumo)) {
            throw new ErrorNegocio("Es un insumo compuesto (mezcla): su precio se calcula con el de sus componentes "
                    + "y no se captura a mano.");
        }
    }

    /**
     * El índice único {@code (idInsumos, fecha)} rechazó el guardado: otro usuario (u otra PC) registró esa fecha entre
     * la verificación y el guardado. Se responde con el mismo aviso de negocio; cualquier otro error sigue igual.
     */
    private SQLException fechaOcupadaAlGuardar(SQLException e, int idInsumo, LocalDate fecha, int excluirId)
            throws SQLException {
        if (esDuplicado(e)) {
            fechaLibre(idInsumo, fecha, excluirId);   // lanza el aviso con el precio que ya quedó
        }
        return e;
    }

    /** Violación de llave única (MySQL 1062, SQLSTATE 23000). */
    static boolean esDuplicado(SQLException e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLException s && (s.getErrorCode() == 1062
                    || t instanceof java.sql.SQLIntegrityConstraintViolationException
                    && "23000".equals(s.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    private void fechaLibre(int idInsumo, LocalDate fecha, int excluirId) throws SQLException {
        Optional<PrecioRegistrado> ya = repo.precioEnFecha(idInsumo, fecha, excluirId);
        if (ya.isPresent()) {
            NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
            f.setMinimumFractionDigits(2);
            f.setMaximumFractionDigits(2);
            throw new ErrorNegocio("Ya hay un precio de este insumo el " + FECHA.format(fecha) + " ($"
                    + f.format(ya.get().precio()) + "). No se registran dos precios en la misma fecha: si ese importe "
                    + "está mal, corrija el precio existente.");
        }
    }

    /** El importe se guarda hasta 4 decimales (hay precios como 383.737; la columna es float). */
    static double redondear(double precio) {
        return Math.round(precio * 10_000.0) / 10_000.0;
    }
}
