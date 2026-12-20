package mx.sicra.core.personal;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del catálogo Personal de Campo, acordadas el 21-dic-2026 (PLAN_MIGRACION_JAVAFX «Diseño del catálogo
 * Personal de Campo»). Las pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Obligatorios: nombre (MAYÚSCULAS, sin espacios de más), municipio y grupo. Localidad opcional.</li>
 *   <li>Teléfonos opcionales: si se capturan, 10 dígitos. RFC (persona física, 13) y CURP (18) opcionales,
 *       con formato y en MAYÚSCULAS; no se verifican contra SAT/RENAPO.</li>
 *   <li>Nombre repetido: se permite (homónimos), pero la pantalla avisa con {@link #homonimos} antes.</li>
 *   <li>Baja/Reactivar; eliminar solo si nunca participó (sin mano de obra ni reportes del móvil).</li>
 *   <li>Grupos: nombre obligatorio y único; se elimina solo si no tiene personal (activo ni de baja).</li>
 * </ul>
 */
public class CatalogoPersonalServicio {

    static final int MAX_NOMBRE = 80;
    static final int MAX_LOCALIDAD = 65;
    static final int MAX_GRUPO = 60;

    private static final Pattern RFC = Pattern.compile("^[A-ZÑ&]{4}\\d{6}[A-Z0-9]{3}$");
    private static final Pattern CURP = Pattern.compile("^[A-Z][AEIOUX][A-Z]{2}\\d{6}[HMX]"
            + "(AS|BC|BS|CC|CL|CM|CS|CH|DF|DG|GT|GR|HG|JC|MC|MN|MS|NT|NL|OC|PL|QT|QR|SP|SL|SR|TC|TS|TL|VZ|YN|ZS|NE)"
            + "[B-DF-HJ-NP-TV-Z]{3}[A-Z0-9]\\d$");

    private final CatalogoPersonalRepositorio repo;

    public CatalogoPersonalServicio() {
        this(new CatalogoPersonalDAO());
    }

    public CatalogoPersonalServicio(CatalogoPersonalRepositorio repo) {
        this.repo = repo;
    }

    // ------------------------------------------------------------------ normalizar y validar (sin base)

    /** «  juan   pérez » → «JUAN PÉREZ». */
    public static String normalizarNombre(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Solo los dígitos; {@code null} si no hay ninguno. */
    public static String soloDigitos(String s) {
        if (s == null) {
            return null;
        }
        String d = s.replaceAll("\\D", "");
        return d.isEmpty() ? null : d;
    }

    /** «9211234567» → «(921) 123-4567»; otro largo se muestra tal cual; {@code null} → ''. */
    public static String formatoTelefono(String digitos) {
        if (digitos == null) {
            return "";
        }
        return digitos.length() == 10
                ? "(" + digitos.substring(0, 3) + ") " + digitos.substring(3, 6) + "-" + digitos.substring(6) : digitos;
    }

    /** Valida y normaliza lo capturado: para validar en vivo y antes de guardar. */
    public static DatosEmpleado validar(DatosEmpleado d) {
        String nombre = normalizarNombre(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre de la persona.");
        }
        if (nombre.length() > MAX_NOMBRE) {
            throw new ErrorNegocio("El nombre admite hasta " + MAX_NOMBRE + " caracteres.");
        }
        if (d.idMunicipio() <= 0) {
            throw new ErrorNegocio("Elija el municipio.");
        }
        if (d.idGrupo() <= 0) {
            throw new ErrorNegocio("Elija el grupo de trabajo.");
        }
        String localidad = d.localidad() == null ? "" : d.localidad().trim().replaceAll("\\s+", " ");
        if (localidad.length() > MAX_LOCALIDAD) {
            throw new ErrorNegocio("La localidad admite hasta " + MAX_LOCALIDAD + " caracteres.");
        }
        String telP = telefono(d.telParticular(), "particular");
        String telC = telefono(d.telContacto(), "de contacto");
        String rfc = clave(d.rfc());
        if (rfc != null && !RFC.matcher(rfc).matches()) {
            throw new ErrorNegocio("El RFC de persona física lleva 13 caracteres: 4 letras, la fecha de nacimiento "
                    + "AAMMDD y 3 de homoclave (p. ej. XAXX010101000).");
        }
        String curp = clave(d.curp());
        if (curp != null && !CURP.matcher(curp).matches()) {
            throw new ErrorNegocio("La CURP lleva 18 caracteres: 4 letras, la fecha AAMMDD, H/M, la clave del estado, "
                    + "3 consonantes y 2 de homoclave.");
        }
        return new DatosEmpleado(nombre, d.idMunicipio(), localidad, telP, telC, rfc, curp, d.idGrupo());
    }

    private static String telefono(String s, String cual) {
        String t = soloDigitos(s);
        if (t != null && t.length() != 10) {
            throw new ErrorNegocio("El teléfono " + cual + " debe tener 10 dígitos (lleva " + t.length() + ").");
        }
        return t;
    }

    private static String clave(String s) {
        if (s == null) {
            return null;
        }
        String c = s.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        return c.isEmpty() ? null : c;
    }

    /** Nombre de grupo normalizado y validado. */
    public static String validarNombreGrupo(String s) {
        String n = normalizarNombre(s);
        if (n.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del grupo.");
        }
        if (n.length() > MAX_GRUPO) {
            throw new ErrorNegocio("El nombre del grupo admite hasta " + MAX_GRUPO + " caracteres.");
        }
        return n;
    }

    // ------------------------------------------------------------------ empleados

    public List<FichaEmpleado> listar() throws SQLException {
        return repo.listar();
    }

    /** Otros empleados (activos o de baja) con el mismo nombre: la pantalla pide confirmar si hay. */
    public List<FichaEmpleado> homonimos(String nombre, int idPropio) throws SQLException {
        String n = normalizarNombre(nombre);
        if (n.isEmpty()) {
            return List.of();
        }
        return repo.buscarPorNombre(n).stream().filter(f -> f.id() != idPropio).toList();
    }

    public FichaEmpleado crear(DatosEmpleado datos) throws SQLException {
        DatosEmpleado d = validar(datos);
        exigirReferencias(d);
        int id = repo.insertar(d);
        return repo.buscar(id).orElseThrow(() -> new SQLException("No se encontró el empleado recién creado"));
    }

    public FichaEmpleado actualizar(int id, DatosEmpleado datos) throws SQLException {
        DatosEmpleado d = validar(datos);
        FichaEmpleado actual = existente(id);
        if (validarSinError(actual.datos()).equals(d)) {
            return actual;   // sin cambios
        }
        exigirReferencias(d);
        repo.actualizar(id, d);
        return repo.buscar(id).orElse(actual);
    }

    /** La baja no sale en los selectores y conserva su historial. */
    public FichaEmpleado darDeBaja(int id) throws SQLException {
        return cambiarActivo(id, false);
    }

    public FichaEmpleado reactivar(int id) throws SQLException {
        return cambiarActivo(id, true);
    }

    private FichaEmpleado cambiarActivo(int id, boolean activo) throws SQLException {
        FichaEmpleado f = existente(id);
        if (f.activo() == activo) {
            return f;
        }
        repo.cambiarActivo(id, activo);
        return repo.buscar(id).orElse(f);
    }

    /** Solo si nunca participó; si no, se da de baja. */
    public void eliminar(int id) throws SQLException {
        Optional<FichaEmpleado> f = repo.buscar(id);
        if (f.isEmpty()) {
            return;
        }
        int n = f.get().participaciones();
        if (n > 0) {
            throw new ErrorNegocio("No se puede eliminar a " + f.get().nombre() + ": tiene " + n
                    + (n == 1 ? " registro" : " registros") + " de mano de obra. Dele de baja: deja de aparecer "
                    + "en los selectores y conserva su historial.");
        }
        repo.borrar(id);
    }

    private FichaEmpleado existente(int id) throws SQLException {
        return repo.buscar(id).orElseThrow(() -> new ErrorNegocio(
                "El empleado ya no existe; otro usuario pudo haberlo eliminado."));
    }

    /** Los datos guardados normalizados como se capturarían (datos viejos pueden no pasar la validación). */
    private static DatosEmpleado validarSinError(DatosEmpleado d) {
        try {
            return validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }

    private void exigirReferencias(DatosEmpleado d) throws SQLException {
        if (!repo.existeMunicipio(d.idMunicipio())) {
            throw new ErrorNegocio("El municipio elegido ya no existe en el catálogo.");
        }
        if (repo.buscarGrupo(d.idGrupo()).isEmpty()) {
            throw new ErrorNegocio("El grupo de trabajo elegido ya no existe.");
        }
    }

    // ------------------------------------------------------------------ grupos

    public List<ResumenGrupo> grupos() throws SQLException {
        return repo.grupos();
    }

    public ResumenGrupo crearGrupo(String nombre) throws SQLException {
        String n = validarNombreGrupo(nombre);
        exigirGrupoLibre(n, 0);
        int id = repo.insertarGrupo(n);
        return repo.buscarGrupo(id).orElseThrow(() -> new SQLException("No se encontró el grupo recién creado"));
    }

    public ResumenGrupo renombrarGrupo(int id, String nombre) throws SQLException {
        String n = validarNombreGrupo(nombre);
        ResumenGrupo g = repo.buscarGrupo(id).orElseThrow(() -> new ErrorNegocio("El grupo ya no existe."));
        if (g.nombre().equals(n)) {
            return g;
        }
        exigirGrupoLibre(n, id);
        repo.renombrarGrupo(id, n);
        return repo.buscarGrupo(id).orElse(g);
    }

    /** Solo si no tiene personal (activo ni de baja). */
    public void eliminarGrupo(int id) throws SQLException {
        Optional<ResumenGrupo> g = repo.buscarGrupo(id);
        if (g.isEmpty()) {
            return;
        }
        int n = g.get().total();
        if (n > 0) {
            throw new ErrorNegocio("No se puede eliminar el grupo " + g.get().nombre() + ": tiene " + n
                    + (n == 1 ? " persona" : " personas") + " (activas o de baja). Cámbielas de grupo primero.");
        }
        repo.borrarGrupo(id);
    }

    private void exigirGrupoLibre(String nombre, int idPropio) throws SQLException {
        Optional<ResumenGrupo> otro = repo.buscarGrupoPorNombre(nombre);
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe el grupo " + otro.get().nombre() + ".");
        }
    }
}
