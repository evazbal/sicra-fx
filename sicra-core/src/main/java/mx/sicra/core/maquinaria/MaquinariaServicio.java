package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import mx.sicra.core.melgas.MelgasSeleccionServicio;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del Inventario de flota y del Catálogo de servicios de mantenimiento (PLAN_MIGRACION_JAVAFX «Diseño de
 * Maquinaria», F1, 22-dic-2026). Las pantallas llaman SOLO a esta clase.
 */
public class MaquinariaServicio {

    static final int MAX_NO_ECONOMICO = 20, MAX_MARCA = 50, MAX_OBSERVACIONES = 255, MAX_SERVICIO = 80,
            MAX_DESCRIPCION = 255, ANIO_MINIMO = 1950, VIDA_MAXIMA = 50;
    static final double VALOR_MAXIMO = 9_999_999_999.99;   // decimal(12,2)

    /** Equipos por No. económico en orden natural («2» antes que «10»). */
    public static final Comparator<Equipo> ORDEN = Comparator.comparing(Equipo::noEconomico,
            MelgasSeleccionServicio::natural);

    private final MaquinariaRepositorio repo;

    public MaquinariaServicio() {
        this(new MaquinariaDAO());
    }

    public MaquinariaServicio(MaquinariaRepositorio repo) {
        this.repo = repo;
    }

    // ------------------------------------------------------------------ equipos: validar (sin base)

    /** «  jd  6403 » → «JD 6403». */
    public static String mayusculas(String s) {
        return limpio(s).toUpperCase(Locale.ROOT);
    }

    static String limpio(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    /** Valida y normaliza lo capturado (para validar en vivo y antes de guardar). */
    public static DatosEquipo validar(DatosEquipo d, LocalDate hoy) {
        String ne = mayusculas(d.noEconomico());
        if (ne.isEmpty()) {
            throw new ErrorNegocio("Escriba el No. económico del equipo.");
        }
        largo(ne, MAX_NO_ECONOMICO, "El No. económico");
        if (d.tipo() == null) {
            throw new ErrorNegocio("Elija el tipo de equipo.");
        }
        if (d.unidad() == null) {
            throw new ErrorNegocio("Elija la unidad de uso (horas, kilómetros o sin medidor).");
        }
        String marca = mayusculas(d.marca()), modelo = mayusculas(d.modelo());
        largo(marca, MAX_MARCA, "La marca");
        largo(modelo, MAX_MARCA, "El modelo");
        if (d.anio() != null && (d.anio() < ANIO_MINIMO || d.anio() > hoy.getYear() + 1)) {
            throw new ErrorNegocio("El año del modelo debe estar entre " + ANIO_MINIMO + " y " + (hoy.getYear() + 1)
                    + ".");
        }
        if (d.fechaAdquisicion() != null && d.fechaAdquisicion().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha de adquisición no puede ser futura.");
        }
        if (d.valorAdquisicion() != null && (d.valorAdquisicion() < 0 || d.valorAdquisicion() > VALOR_MAXIMO)) {
            throw new ErrorNegocio("El valor de adquisición debe ser de 0 a 9,999,999,999.99.");
        }
        if (d.vidaUtilAnios() != null && (d.vidaUtilAnios() < 1 || d.vidaUtilAnios() > VIDA_MAXIMA)) {
            throw new ErrorNegocio("La vida útil va de 1 a " + VIDA_MAXIMA + " años (vacía = la del tipo de equipo).");
        }
        String obs = limpio(d.observaciones());
        largo(obs, MAX_OBSERVACIONES, "Las observaciones");
        EstatusEquipo est = d.estatus() == null ? EstatusEquipo.ACTIVO : d.estatus();
        Double valor = d.valorAdquisicion() == null ? null : Math.round(d.valorAdquisicion() * 100.0) / 100.0;
        return new DatosEquipo(ne, d.tipo(), marca, modelo, d.anio(), d.unidad(), est, d.fechaAdquisicion(), valor,
                d.vidaUtilAnios(), obs);
    }

    private static void largo(String s, int max, String que) {
        if (s.length() > max) {
            throw new ErrorNegocio(que + " admite hasta " + max + " caracteres.");
        }
    }

    // ------------------------------------------------------------------ equipos

    /** Equipos de la empresa (también los de baja), en orden natural. */
    public List<Equipo> equipos(int idEmpresa) throws SQLException {
        return repo.equipos(idEmpresa).stream().sorted(ORDEN).toList();
    }

    public Equipo crear(int idEmpresa, DatosEquipo datos) throws SQLException {
        return crear(idEmpresa, datos, LocalDate.now());
    }

    Equipo crear(int idEmpresa, DatosEquipo datos, LocalDate hoy) throws SQLException {
        DatosEquipo d = validar(datos, hoy);
        if (d.estatus() == EstatusEquipo.BAJA) {
            d = conEstatus(d, EstatusEquipo.ACTIVO);
        }
        exigirUnico(idEmpresa, d.noEconomico(), 0);
        int id = repo.insertarEquipo(idEmpresa, d);
        return repo.equipo(id).orElseThrow(() -> new SQLException("No se encontró el equipo recién creado"));
    }

    public Equipo actualizar(int id, DatosEquipo datos) throws SQLException {
        return actualizar(id, datos, LocalDate.now());
    }

    Equipo actualizar(int id, DatosEquipo datos, LocalDate hoy) throws SQLException {
        Equipo actual = existente(id);
        DatosEquipo d = validar(datos, hoy);
        // La baja solo se pone y se quita con sus botones: editar un equipo de baja lo deja de baja.
        if (actual.deBaja() || d.estatus() == EstatusEquipo.BAJA) {
            d = conEstatus(d, actual.deBaja() ? EstatusEquipo.BAJA : actual.datos().estatus());
        }
        if (d.unidad() != actual.datos().unidad() && actual.unidadFija()) {
            throw new ErrorNegocio("La unidad de uso no se puede cambiar: el equipo ya tiene "
                    + unidadEnUso(actual) + " en " + actual.datos().unidad().etiqueta().toLowerCase(Locale.ROOT)
                    + ". Si el medidor cambió, registre un equipo nuevo o pida apoyo al administrador.");
        }
        if (d.equals(actual.datos())) {
            return actual;   // sin cambios
        }
        exigirUnico(actual.idEmpresa(), d.noEconomico(), id);
        repo.actualizarEquipo(id, d);
        return repo.equipo(id).orElse(actual);
    }

    private static String unidadEnUso(Equipo e) {
        List<String> l = new ArrayList<>();
        cuenta(l, e.lecturas(), "lectura", "lecturas");
        cuenta(l, e.planesPorUso(), "plan por uso", "planes por uso");
        return juntar(l);
    }

    private static DatosEquipo conEstatus(DatosEquipo d, EstatusEquipo e) {
        return new DatosEquipo(d.noEconomico(), d.tipo(), d.marca(), d.modelo(), d.anio(), d.unidad(), e,
                d.fechaAdquisicion(), d.valorAdquisicion(), d.vidaUtilAnios(), d.observaciones());
    }

    /** El de baja no sale en lecturas, planes, órdenes ni alertas; conserva su historial. */
    public Equipo darDeBaja(int id) throws SQLException {
        Equipo e = existente(id);
        if (e.deBaja()) {
            return e;
        }
        repo.cambiarEstatus(id, EstatusEquipo.BAJA);
        return repo.equipo(id).orElse(e);
    }

    /** Vuelve como Activo. */
    public Equipo reactivar(int id) throws SQLException {
        Equipo e = existente(id);
        if (!e.deBaja()) {
            return e;
        }
        repo.cambiarEstatus(id, EstatusEquipo.ACTIVO);
        return repo.equipo(id).orElse(e);
    }

    /** Solo si no tiene lecturas, planes, mantenimientos ni gastos; si no, se da de baja. */
    public void eliminar(int id) throws SQLException {
        Optional<Equipo> o = repo.equipo(id);
        if (o.isEmpty()) {
            return;
        }
        Equipo e = o.get();
        if (e.usos() > 0) {
            throw new ErrorNegocio("No se puede eliminar el equipo " + e.etiqueta() + ": tiene " + usos(e)
                    + ". Dele de baja: deja de aparecer en lecturas, planes y órdenes y conserva su historial.");
        }
        repo.borrarEquipo(id);
    }

    /** «12 lecturas, 3 planes y 1 gasto». */
    public static String usos(Equipo e) {
        List<String> l = new ArrayList<>();
        cuenta(l, e.lecturas(), "lectura", "lecturas");
        cuenta(l, e.planes(), "plan de mantenimiento", "planes de mantenimiento");
        cuenta(l, e.mantenimientos(), "servicio realizado", "servicios realizados");
        cuenta(l, e.gastos(), "gasto registrado", "gastos registrados");
        return l.isEmpty() ? "sin registros" : juntar(l);
    }

    private Equipo existente(int id) throws SQLException {
        return repo.equipo(id).orElseThrow(() -> new ErrorNegocio(
                "El equipo ya no existe; otro usuario pudo haberlo eliminado."));
    }

    private void exigirUnico(int idEmpresa, String noEconomico, int idPropio) throws SQLException {
        Optional<Equipo> otro = repo.equipoPorNoEconomico(idEmpresa, noEconomico);
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe el equipo " + otro.get().etiqueta() + " con el No. económico "
                    + noEconomico + (otro.get().deBaja() ? " (dado de baja: puede reactivarlo)." : "."));
        }
    }

    // ------------------------------------------------------------------ servicios

    /** Valida y normaliza un servicio (se respetan mayúsculas y minúsculas). */
    public static DatosServicio validar(DatosServicio d) {
        String nombre = limpio(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del servicio.");
        }
        largo(nombre, MAX_SERVICIO, "El nombre del servicio");
        String desc = limpio(d.descripcion());
        largo(desc, MAX_DESCRIPCION, "La descripción");
        return new DatosServicio(nombre, desc, d.aplicaA() == null ? AplicaA.TODOS : d.aplicaA());
    }

    /** Todo el catálogo (activos e inactivos), por nombre. */
    public List<ServicioMtto> servicios() throws SQLException {
        return repo.servicios();
    }

    public ServicioMtto crearServicio(DatosServicio datos) throws SQLException {
        DatosServicio d = validar(datos);
        exigirServicioUnico(d.nombre(), 0);
        int id = repo.insertarServicio(d);
        return repo.servicio(id).orElseThrow(() -> new SQLException("No se encontró el servicio recién creado"));
    }

    public ServicioMtto actualizarServicio(int id, DatosServicio datos) throws SQLException {
        ServicioMtto actual = servicioExistente(id);
        DatosServicio d = validar(datos);
        if (d.equals(actual.datos())) {
            return actual;
        }
        exigirServicioUnico(d.nombre(), id);
        repo.actualizarServicio(id, d);
        return repo.servicio(id).orElse(actual);
    }

    /** El inactivo no se ofrece en planes, perfiles ni órdenes nuevas; lo ya registrado lo conserva. */
    public ServicioMtto desactivarServicio(int id) throws SQLException {
        return activoServicio(id, false);
    }

    public ServicioMtto reactivarServicio(int id) throws SQLException {
        return activoServicio(id, true);
    }

    private ServicioMtto activoServicio(int id, boolean activo) throws SQLException {
        ServicioMtto s = servicioExistente(id);
        if (s.activo() == activo) {
            return s;
        }
        repo.cambiarActivoServicio(id, activo);
        return repo.servicio(id).orElse(s);
    }

    /** Solo si no lo usa ningún plan, servicio realizado ni perfil; si no, se desactiva. */
    public void eliminarServicio(int id) throws SQLException {
        Optional<ServicioMtto> o = repo.servicio(id);
        if (o.isEmpty()) {
            return;
        }
        ServicioMtto s = o.get();
        if (s.usos() > 0) {
            throw new ErrorNegocio("No se puede eliminar «" + s.nombre() + "»: lo usan " + usos(s)
                    + ". Desactívelo: deja de ofrecerse y lo ya registrado lo conserva.");
        }
        repo.borrarServicio(id);
    }

    /** «3 planes y 2 servicios realizados». */
    public static String usos(ServicioMtto s) {
        List<String> l = new ArrayList<>();
        cuenta(l, s.planes(), "plan", "planes");
        cuenta(l, s.mantenimientos(), "servicio realizado", "servicios realizados");
        cuenta(l, s.perfiles(), "perfil", "perfiles");
        return l.isEmpty() ? "sin uso" : juntar(l);
    }

    private ServicioMtto servicioExistente(int id) throws SQLException {
        return repo.servicio(id).orElseThrow(() -> new ErrorNegocio(
                "El servicio ya no existe; otro usuario pudo haberlo eliminado."));
    }

    private void exigirServicioUnico(String nombre, int idPropio) throws SQLException {
        Optional<ServicioMtto> otro = repo.servicioPorNombre(nombre);
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe el servicio «" + otro.get().nombre() + "»"
                    + (otro.get().activo() ? "." : " (inactivo: puede reactivarlo)."));
        }
    }

    // ------------------------------------------------------------------ apoyo

    private static void cuenta(List<String> l, int n, String uno, String varios) {
        if (n > 0) {
            l.add(n + " " + (n == 1 ? uno : varios));
        }
    }

    private static String juntar(List<String> l) {
        return l.size() == 1 ? l.get(0) : String.join(", ", l.subList(0, l.size() - 1)) + " y " + l.get(l.size() - 1);
    }
}
