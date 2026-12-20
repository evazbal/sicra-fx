package mx.sicra.core.proveedores;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del catálogo de Proveedores (PLAN_MIGRACION_JAVAFX «Diseño del catálogo de Proveedores», 20-dic-2026).
 * Las pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Razón social obligatoria, MAYÚSCULAS, sin espacios de más, ÚNICA.</li>
 *   <li>RFC opcional: persona moral (12) o física (13), en MAYÚSCULAS, único si se captura.</li>
 *   <li>Teléfonos opcionales de 10 dígitos; correos opcionales con formato.</li>
 *   <li>Baja/Reactivar; eliminar solo si no tiene entradas, devoluciones ni compras de combustible.</li>
 * </ul>
 */
public class ProveedoresServicio {

    static final int MAX_RAZON = 80, MAX_DIRECCION = 80, MAX_CORREO = 60, MAX_CONTACTO = 60, MAX_NOTAS = 500;

    /** Persona moral: 3 letras + fecha + homoclave (12); física: 4 letras + fecha + homoclave (13). */
    private static final Pattern RFC = Pattern.compile("^[A-ZÑ&]{3,4}\\d{6}[A-Z0-9]{3}$");
    private static final Pattern CORREO = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

    private final ProveedoresRepositorio repo;

    public ProveedoresServicio() {
        this(new ProveedoresDAO());
    }

    public ProveedoresServicio(ProveedoresRepositorio repo) {
        this.repo = repo;
    }

    // ------------------------------------------------------------------ normalizar y validar (sin base)

    /** «  agro   del sur  sa » → «AGRO DEL SUR SA». */
    public static String normalizarNombre(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Solo los dígitos ('' si no hay). */
    public static String soloDigitos(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }

    /** «9211234567» → «(921) 123-4567»; otro largo tal cual. */
    public static String formatoTelefono(String digitos) {
        if (digitos == null) {
            return "";
        }
        return digitos.length() == 10
                ? "(" + digitos.substring(0, 3) + ") " + digitos.substring(3, 6) + "-" + digitos.substring(6) : digitos;
    }

    /** Valida y normaliza lo capturado (para validar en vivo y antes de guardar). */
    public static DatosProveedor validar(DatosProveedor d) {
        String razon = normalizarNombre(d.razonSocial());
        if (razon.isEmpty()) {
            throw new ErrorNegocio("Escriba la razón social del proveedor.");
        }
        largo(razon, MAX_RAZON, "La razón social");
        String rfc = d.rfc() == null ? "" : d.rfc().replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (!rfc.isEmpty() && !RFC.matcher(rfc).matches()) {
            throw new ErrorNegocio("El RFC lleva 12 caracteres (persona moral: 3 letras, fecha AAMMDD y 3 de "
                    + "homoclave) o 13 (persona física: 4 letras, fecha y homoclave).");
        }
        String direccion = limpio(d.direccion());
        largo(direccion, MAX_DIRECCION, "La dirección");
        String contacto = limpio(d.contacto());
        largo(contacto, MAX_CONTACTO, "El nombre del contacto");
        String notas = d.notas() == null ? "" : d.notas().strip();
        largo(notas, MAX_NOTAS, "Las notas");
        return new DatosProveedor(razon, rfc.isEmpty() ? null : rfc, direccion,
                telefono(d.telOficina1(), "de oficina 1"), telefono(d.telOficina2(), "de oficina 2"),
                correo(d.correoEmpresa(), "de la empresa"), contacto, telefono(d.telContacto(), "del contacto"),
                correo(d.correoContacto(), "del contacto"), notas.isEmpty() ? null : notas);
    }

    private static String limpio(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    private static void largo(String s, int max, String que) {
        if (s.length() > max) {
            throw new ErrorNegocio(que + " admite hasta " + max + " caracteres.");
        }
    }

    private static String telefono(String s, String cual) {
        String t = soloDigitos(s);
        if (!t.isEmpty() && t.length() != 10) {
            throw new ErrorNegocio("El teléfono " + cual + " debe tener 10 dígitos (lleva " + t.length() + ").");
        }
        return t;
    }

    private static String correo(String s, String cual) {
        String c = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        if (c.isEmpty()) {
            return "";
        }
        largo(c, MAX_CORREO, "El correo " + cual);
        if (!CORREO.matcher(c).matches()) {
            throw new ErrorNegocio("El correo " + cual + " no tiene un formato válido (p. ej. ventas@empresa.com).");
        }
        return c;
    }

    // ------------------------------------------------------------------ catálogo

    public List<FichaProveedor> listar() throws SQLException {
        return repo.listar();
    }

    /** Solo los activos (para los selectores). */
    public List<FichaProveedor> activos() throws SQLException {
        return repo.listar().stream().filter(FichaProveedor::activo).toList();
    }

    public FichaProveedor crear(DatosProveedor datos) throws SQLException {
        DatosProveedor d = validar(datos);
        exigirUnico(d, 0);
        int id = repo.insertar(d);
        return repo.buscar(id).orElseThrow(() -> new SQLException("No se encontró el proveedor recién creado"));
    }

    public FichaProveedor actualizar(int id, DatosProveedor datos) throws SQLException {
        DatosProveedor d = validar(datos);
        FichaProveedor actual = existente(id);
        if (sinError(actual.datos()).equals(d)) {
            return actual;   // sin cambios
        }
        exigirUnico(d, id);
        repo.actualizar(id, d);
        return repo.buscar(id).orElse(actual);
    }

    /** El dado de baja no sale en los selectores y conserva sus movimientos. */
    public FichaProveedor darDeBaja(int id) throws SQLException {
        return cambiarActivo(id, false);
    }

    public FichaProveedor reactivar(int id) throws SQLException {
        return cambiarActivo(id, true);
    }

    private FichaProveedor cambiarActivo(int id, boolean activo) throws SQLException {
        FichaProveedor f = existente(id);
        if (f.activo() == activo) {
            return f;
        }
        repo.cambiarActivo(id, activo);
        return repo.buscar(id).orElse(f);
    }

    /** Solo si no tiene movimientos; si no, se da de baja. */
    public void eliminar(int id) throws SQLException {
        Optional<FichaProveedor> f = repo.buscar(id);
        if (f.isEmpty()) {
            return;
        }
        FichaProveedor p = f.get();
        if (p.usos() > 0) {
            throw new ErrorNegocio("No se puede eliminar a " + p.razonSocial() + ": tiene " + usos(p)
                    + ". Dele de baja: deja de aparecer en los selectores y conserva sus movimientos.");
        }
        repo.borrar(id);
    }

    /** «3 entradas de almacén y 1 devolución». */
    public static String usos(FichaProveedor p) {
        List<String> l = new ArrayList<>();
        cuenta(l, p.entradas(), "entrada de almacén", "entradas de almacén");
        cuenta(l, p.devoluciones(), "devolución", "devoluciones");
        cuenta(l, p.combustibles(), "compra de combustible", "compras de combustible");
        if (l.isEmpty()) {
            return "sin movimientos";
        }
        return l.size() == 1 ? l.get(0)
                : String.join(", ", l.subList(0, l.size() - 1)) + " y " + l.get(l.size() - 1);
    }

    private static void cuenta(List<String> l, int n, String uno, String varios) {
        if (n > 0) {
            l.add(n + " " + (n == 1 ? uno : varios));
        }
    }

    private FichaProveedor existente(int id) throws SQLException {
        return repo.buscar(id).orElseThrow(() -> new ErrorNegocio(
                "El proveedor ya no existe; otro usuario pudo haberlo eliminado."));
    }

    private void exigirUnico(DatosProveedor d, int idPropio) throws SQLException {
        Optional<FichaProveedor> otro = repo.buscarPorRazonSocial(d.razonSocial());
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe el proveedor " + otro.get().razonSocial()
                    + (otro.get().activo() ? "." : " (dado de baja: puede reactivarlo)."));
        }
        if (d.rfc() != null) {
            Optional<FichaProveedor> mismoRfc = repo.buscarPorRfc(d.rfc());
            if (mismoRfc.isPresent() && mismoRfc.get().id() != idPropio) {
                throw new ErrorNegocio("El RFC " + d.rfc() + " ya es de " + mismoRfc.get().razonSocial() + ".");
            }
        }
    }

    /** Datos guardados normalizados como se capturarían (los viejos pueden no pasar la validación). */
    private static DatosProveedor sinError(DatosProveedor d) {
        try {
            return validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }
}
