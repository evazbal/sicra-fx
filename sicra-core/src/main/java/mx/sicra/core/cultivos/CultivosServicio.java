package mx.sicra.core.cultivos;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del Catálogo de cultivos (PLAN_MIGRACION_JAVAFX «Diseño del Catálogo de cultivos», 20-dic-2026). Las
 * pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Nombre obligatorio, MAYÚSCULAS, sin espacios de más, ÚNICO.</li>
 *   <li>Grupo obligatorio al crear y FIJO después (define inducción floral, perenne y melgas).</li>
 *   <li>Referencia de CE opcional: en foliar y suelo, óptimo mínimo ≤ óptimo máximo ≤ máxima tolerable.</li>
 *   <li>Baja/Reactivar; eliminar solo si ninguna tabla lo usa (y se dice cuáles lo usan).</li>
 * </ul>
 */
public class CultivosServicio {

    static final int MAX_NOMBRE = 80, MAX_CIENTIFICO = 120;
    static final int MAX_MITIGANTES = 255, MAX_NOTAS = 600, MAX_VIA = 600, MAX_CONCENTRACION = 700;
    static final BigDecimal MAX_CE = new BigDecimal("9999.99");

    private final CultivosRepositorio repo;

    public CultivosServicio() {
        this(new CultivosDAO());
    }

    public CultivosServicio(CultivosRepositorio repo) {
        this.repo = repo;
    }

    // ------------------------------------------------------------------ normalizar y validar (sin base)

    /** «  maíz  dulce » → «MAÍZ DULCE». */
    public static String normalizarNombre(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Valida y normaliza lo capturado (para validar en vivo y antes de guardar). */
    public static DatosCultivo validar(DatosCultivo d) {
        String nombre = normalizarNombre(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del cultivo.");
        }
        largo(nombre, MAX_NOMBRE, "El nombre");
        String cientifico = d.nombreCientifico() == null ? "" : d.nombreCientifico().trim().replaceAll("\\s+", " ");
        largo(cientifico, MAX_CIENTIFICO, "El nombre científico");
        if (d.idGrupo() <= 0) {
            throw new ErrorNegocio("Elija el grupo del cultivo.");
        }
        return new DatosCultivo(nombre, cientifico.isEmpty() ? null : cientifico, d.idGrupo(),
                d.requiereTipoPlanta(), validarCE(d.ce()));
    }

    /** Valida y normaliza la referencia de CE (2 decimales; textos sin espacios a los lados; vacía → VACIA). */
    public static ReferenciaCE validarCE(ReferenciaCE ce) {
        if (ce == null) {
            return ReferenciaCE.VACIA;
        }
        BigDecimal[] foliar = rango("foliar", ce.foliarMin(), ce.foliarMax(), ce.foliarMaxima());
        BigDecimal[] suelo = rango("al suelo", ce.sueloMin(), ce.sueloMax(), ce.sueloMaxima());
        ReferenciaCE r = new ReferenciaCE(foliar[0], foliar[1], foliar[2], suelo[0], suelo[1], suelo[2],
                texto(ce.mitigantes(), MAX_MITIGANTES, "Los mitigantes"), texto(ce.notas(), MAX_NOTAS, "Las notas"),
                texto(ce.via(), MAX_VIA, "La vía de aplicación"),
                texto(ce.concentracion(), MAX_CONCENTRACION, "La concentración de aplicación"));
        return r.vacia() ? ReferenciaCE.VACIA : r;
    }

    private static BigDecimal[] rango(String cual, BigDecimal min, BigDecimal max, BigDecimal maxima) {
        BigDecimal a = valor(min, cual, "el óptimo mínimo");
        BigDecimal b = valor(max, cual, "el óptimo máximo");
        BigDecimal c = valor(maxima, cual, "la máxima tolerable");
        if ((a == null) != (b == null)) {
            throw new ErrorNegocio("CE " + cual + ": capture el rango óptimo completo (mínimo y máximo).");
        }
        if (a != null && a.compareTo(b) > 0) {
            throw new ErrorNegocio("CE " + cual + ": el óptimo mínimo (" + a.toPlainString()
                    + ") no puede ser mayor que el óptimo máximo (" + b.toPlainString() + ").");
        }
        if (c != null && b != null && c.compareTo(b) < 0) {
            throw new ErrorNegocio("CE " + cual + ": la máxima tolerable (" + c.toPlainString()
                    + ") no puede ser menor que el óptimo máximo (" + b.toPlainString() + ").");
        }
        return new BigDecimal[]{a, b, c};
    }

    private static BigDecimal valor(BigDecimal v, String cual, String que) {
        if (v == null) {
            return null;
        }
        BigDecimal r = v.setScale(2, RoundingMode.HALF_UP);
        if (r.signum() < 0 || r.compareTo(MAX_CE) > 0) {
            throw new ErrorNegocio("CE " + cual + ": " + que + " debe estar entre 0 y 9,999.99 dS/m.");
        }
        return r;
    }

    private static String texto(String s, int max, String que) {
        String t = s == null ? "" : s.strip();
        largo(t, max, que);
        return t.isEmpty() ? null : t;
    }

    private static void largo(String s, int max, String que) {
        if (s.length() > max) {
            throw new ErrorNegocio(que + " admite hasta " + max + " caracteres (tiene " + s.length() + ").");
        }
    }

    // ------------------------------------------------------------------ catálogo

    public List<GrupoCultivo> grupos() throws SQLException {
        return repo.grupos();
    }

    public List<FichaCultivo> listar() throws SQLException {
        return repo.listar();
    }

    public FichaCultivo crear(DatosCultivo capturado) throws SQLException {
        DatosCultivo d = validar(capturado);
        GrupoCultivo g = repo.grupos().stream().filter(x -> x.id() == d.idGrupo()).findFirst()
                .orElseThrow(() -> new ErrorNegocio("El grupo elegido ya no existe."));
        if (!g.activo()) {
            throw new ErrorNegocio("El grupo " + g.nombre() + " está inactivo: elija otro.");
        }
        exigirUnico(d.nombre(), 0);
        int id = repo.insertar(d);
        return existente(id);
    }

    /** Guarda los cambios; el grupo no cambia. Sin cambios no escribe. */
    public FichaCultivo actualizar(int id, DatosCultivo capturado) throws SQLException {
        FichaCultivo actual = existente(id);
        DatosCultivo d = validar(capturado);
        if (d.idGrupo() != actual.datos().idGrupo()) {
            throw new ErrorNegocio("El grupo de " + actual.nombre() + " no se cambia: define su manejo (inducción, "
                    + "melgas, ciclo) y ya lo usan sus datos. Si se registró en otro grupo, cree el cultivo de nuevo.");
        }
        if (d.equals(validar(actual.datos()))) {
            return actual;
        }
        exigirUnico(d.nombre(), id);
        repo.actualizar(id, d);
        return existente(id);
    }

    public FichaCultivo darDeBaja(int id) throws SQLException {
        existente(id);
        repo.cambiarActivo(id, false);
        return existente(id);
    }

    public FichaCultivo reactivar(int id) throws SQLException {
        existente(id);
        repo.cambiarActivo(id, true);
        return existente(id);
    }

    /** Borra el cultivo solo si ninguna tabla lo usa. */
    public void eliminar(int id) throws SQLException {
        FichaCultivo f = existente(id);
        if (!f.usos().isEmpty()) {
            throw new ErrorNegocio("No se puede eliminar " + f.nombre() + ": lo usan " + f.usadoEn() + ". "
                    + "Dele de baja: deja de ofrecerse al registrar lotes y conserva su información.");
        }
        repo.borrar(id);
    }

    private FichaCultivo existente(int id) throws SQLException {
        return repo.buscar(id).orElseThrow(() -> new ErrorNegocio("El cultivo ya no existe (id " + id + ")."));
    }

    private void exigirUnico(String nombre, int idPropio) throws SQLException {
        Optional<FichaCultivo> otro = repo.buscarPorNombre(nombre);
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe el cultivo " + otro.get().nombre()
                    + (otro.get().activo() ? "." : " (dado de baja: puede reactivarlo)."));
        }
    }
}
