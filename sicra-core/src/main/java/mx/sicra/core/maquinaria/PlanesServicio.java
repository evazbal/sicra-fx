package mx.sicra.core.maquinaria;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import mx.sicra.core.melgas.MelgasSeleccionServicio;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Planes preventivos por equipo, perfiles (plantillas) y alertas (PLAN «Diseño de Maquinaria», F3). Las pantallas,
 * el Dashboard y los reportes llaman SOLO a esta clase; el semáforo es {@link MotorMantenimiento}.
 */
public class PlanesServicio {

    static final double USO_MAXIMO = 100_000;
    static final int MESES_MAXIMO = 120, MAX_PERFIL = 80, MAX_DESCRIPCION = 255;

    /** Vencidos, próximos, al día y sin datos; dentro, por equipo (orden natural) y servicio. */
    public static final Comparator<AlertaMtto> ORDEN = Comparator
            .comparingInt((AlertaMtto a) -> a.estado().semaforo().orden())
            .thenComparing(AlertaMtto::noEconomico, MelgasSeleccionServicio::natural)
            .thenComparing(AlertaMtto::servicio, String.CASE_INSENSITIVE_ORDER);

    private final MaquinariaRepositorio equipos;
    private final PlanesRepositorio repo;
    private final LecturasServicio lecturas;

    public PlanesServicio() {
        this(new MaquinariaDAO(), new PlanesDAO(), new LecturasServicio());
    }

    public PlanesServicio(MaquinariaRepositorio equipos, PlanesRepositorio repo, LecturasServicio lecturas) {
        this.equipos = equipos;
        this.repo = repo;
        this.lecturas = lecturas;
    }

    // ------------------------------------------------------------------ criterio (sin base)

    /**
     * Valida y normaliza un criterio (2 decimales).
     *
     * @param conMedidor {@code false}: el equipo no tiene medidor (solo calendario); {@code null}: un perfil (aún sin
     *                   equipo)
     */
    public static CriterioMtto validar(CriterioMtto c, Boolean conMedidor) {
        Double uso = redondear(c.intervaloUso()), margenUso = redondear(c.margenUso());
        Integer meses = c.intervaloMeses(), margenDias = c.margenDias();
        if (uso == null && meses == null) {
            throw new ErrorNegocio("Defina cuándo vence: cada cuántas horas/km, cada cuántos meses, o los dos (lo que "
                    + "ocurra primero).");
        }
        if (uso != null && (uso <= 0 || uso > USO_MAXIMO)) {
            throw new ErrorNegocio("El intervalo por uso va de más de 0 a " + SerieLecturas.numero(USO_MAXIMO) + ".");
        }
        if (meses != null && (meses < 1 || meses > MESES_MAXIMO)) {
            throw new ErrorNegocio("El intervalo por calendario va de 1 a " + MESES_MAXIMO + " meses.");
        }
        if (margenUso != null) {
            if (uso == null) {
                throw new ErrorNegocio("El margen en horas/km solo aplica si el servicio vence por uso.");
            }
            if (margenUso < 0 || margenUso >= uso) {
                throw new ErrorNegocio("El margen por uso debe ser menor que el intervalo (" + SerieLecturas.numero(uso)
                        + "): es la anticipación con que se avisa.");
            }
        }
        if (margenDias != null) {
            if (meses == null) {
                throw new ErrorNegocio("El margen en días solo aplica si el servicio vence por calendario.");
            }
            if (margenDias < 0 || margenDias >= meses * 30) {
                throw new ErrorNegocio("El margen en días debe ser menor que el intervalo (" + meses
                        + (meses == 1 ? " mes" : " meses") + "): es la anticipación con que se avisa.");
            }
        }
        if (Boolean.FALSE.equals(conMedidor) && uso != null) {
            throw new ErrorNegocio("El equipo no tiene medidor: su plan solo puede vencer por calendario. Deje vacío "
                    + "el intervalo por horas/km.");
        }
        return new CriterioMtto(uso, meses, margenUso, margenDias);
    }

    private static Double redondear(Double v) {
        return v == null ? null : SerieLecturas.redondear(v);
    }

    // ------------------------------------------------------------------ alertas

    /** Planes activos de la empresa, evaluados y en {@link #ORDEN}. */
    public List<AlertaMtto> alertas(int idEmpresa, LocalDate hoy) throws SQLException {
        List<AlertaMtto> l = new ArrayList<>();
        for (AlertaMtto a : repo.referencias(idEmpresa)) {
            l.add(evaluar(a, hoy));
        }
        l.sort(ORDEN);
        return l;
    }

    /** Solo vencidos y próximos (Dashboard, reporte de vencimientos). */
    public List<AlertaMtto> pendientes(int idEmpresa, LocalDate hoy) throws SQLException {
        return alertas(idEmpresa, hoy).stream().filter(a -> a.estado().semaforo().requiereAtencion()).toList();
    }

    /** Los de un equipo (ficha RP-127, pestaña Planes). */
    public List<AlertaMtto> alertasDeEquipo(int idEmpresa, int idMaquinaria, LocalDate hoy) throws SQLException {
        return alertas(idEmpresa, hoy).stream().filter(a -> a.idMaquinaria() == idMaquinaria).toList();
    }

    static AlertaMtto evaluar(AlertaMtto a, LocalDate hoy) {
        EstadoPlan e = MotorMantenimiento.evaluar(a.criterio(), a.fechaReferencia(), a.lecturaReferencia(),
                a.lecturaActual(), a.unidad(), hoy);
        return new AlertaMtto(a.idPlan(), a.idMaquinaria(), a.noEconomico(), a.equipo(), a.servicio(), a.unidad(),
                a.criterio(), a.fechaReferencia(), a.lecturaReferencia(), a.referenciaEsMantenimiento(),
                a.lecturaActual(), e);
    }

    // ------------------------------------------------------------------ planes

    public List<PlanMtto> planes(int idMaquinaria) throws SQLException {
        return repo.planes(idMaquinaria);
    }

    /**
     * Valida un plan para el equipo. La fecha base es obligatoria mientras el servicio no tenga mantenimientos en el
     * equipo (es desde donde se cuenta); la lectura base también, si vence por uso. La lectura base debe cuadrar
     * con las lecturas del equipo (se registra en Lecturas).
     */
    DatosPlan validar(Equipo e, DatosPlan d, int mantenimientos, LocalDate hoy) throws SQLException {
        if (e.deBaja()) {
            throw new ErrorNegocio("El equipo " + e.etiqueta() + " está dado de baja: no se le configuran planes.");
        }
        UnidadUso u = e.datos().unidad();
        CriterioMtto c = validar(d.criterio(), u.llevaLecturas());
        if (d.idServicio() <= 0) {
            throw new ErrorNegocio("Elija el servicio de mantenimiento.");
        }
        if (d.fechaBase() != null && d.fechaBase().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha base no puede ser futura.");
        }
        Double lectura = u.llevaLecturas() ? redondear(d.lecturaBase()) : null;
        if (mantenimientos == 0) {
            if (d.fechaBase() == null) {
                throw new ErrorNegocio("Capture la fecha base: desde cuándo se cuenta mientras no haya un servicio "
                        + "registrado (normalmente, la fecha del último servicio que se le hizo o hoy).");
            }
            if (c.porUso() && lectura == null) {
                throw new ErrorNegocio("Capture la lectura base del " + u.etiqueta().toLowerCase() + " en esa fecha: "
                        + "desde ahí se cuenta el uso.");
            }
        }
        if (lectura != null) {
            if (d.fechaBase() == null) {
                throw new ErrorNegocio("Capture la fecha de la lectura base.");
            }
            RevisionLectura r = lecturas.serie(e.id()).revisar(d.fechaBase(), lectura, u, hoy);
            if (!r.valida()) {
                throw new ErrorNegocio("Lectura base: " + r.error());
            }
        }
        return new DatosPlan(d.idServicio(), c, d.fechaBase(), lectura, d.activo());
    }

    public PlanMtto crearPlan(int idMaquinaria, DatosPlan datos, LocalDate hoy) throws SQLException {
        Equipo e = equipo(idMaquinaria);
        ServicioMtto s = equipos.servicio(datos.idServicio()).orElseThrow(() -> new ErrorNegocio("Elija el servicio."));
        if (!s.activo()) {
            throw new ErrorNegocio("El servicio «" + s.nombre() + "» está inactivo en el catálogo.");
        }
        for (PlanMtto p : repo.planes(idMaquinaria)) {
            if (p.datos().idServicio() == s.id()) {
                throw new ErrorNegocio("El equipo ya tiene un plan para «" + s.nombre() + "»: selecciónelo y "
                        + "modifíquelo.");
            }
        }
        DatosPlan d = validar(e, datos, repo.mantenimientos(idMaquinaria, s.id()), hoy);
        int id = repo.insertarPlanes(idMaquinaria, List.of(d)).get(0);
        registrarBase(e, d, hoy);
        return repo.plan(id).orElseThrow(() -> new SQLException("No se encontró el plan recién creado"));
    }

    public PlanMtto actualizarPlan(int idPlan, DatosPlan datos, LocalDate hoy) throws SQLException {
        PlanMtto actual = repo.plan(idPlan).orElseThrow(() -> new ErrorNegocio("El plan ya no existe."));
        Equipo e = equipo(actual.idMaquinaria());
        if (datos.idServicio() != actual.datos().idServicio()) {
            throw new ErrorNegocio("El servicio de un plan no se cambia: elimine este plan y cree el del otro servicio.");
        }
        DatosPlan d = validar(e, datos, actual.mantenimientos(), hoy);
        if (d.equals(actual.datos())) {
            return actual;
        }
        repo.actualizarPlan(idPlan, d);
        if (!java.util.Objects.equals(d.lecturaBase(), actual.datos().lecturaBase())
                || !java.util.Objects.equals(d.fechaBase(), actual.datos().fechaBase())) {
            registrarBase(e, d, hoy);
        }
        return repo.plan(idPlan).orElse(actual);
    }

    /** Borra un plan; los mantenimientos ya hechos se conservan (son del equipo y el servicio, no del plan). */
    public PlanMtto eliminarPlan(int idPlan) throws SQLException {
        PlanMtto p = repo.plan(idPlan).orElseThrow(() -> new ErrorNegocio("El plan ya no existe."));
        repo.borrarPlan(idPlan);
        return p;
    }

    /** La lectura base se registra en Lecturas (el uso se cuenta desde ahí). Ya se revisó al validar el plan. */
    private void registrarBase(Equipo e, DatosPlan d, LocalDate hoy) throws SQLException {
        if (d.lecturaBase() != null && d.fechaBase() != null) {
            var serie = lecturas.serie(e.id());
            boolean igual = serie.del(d.fechaBase()).map(l -> l.valor() == d.lecturaBase()).orElse(false);
            if (!igual) {
                lecturas.registrar(e.id(), d.fechaBase(), d.lecturaBase(), hoy);
            }
        }
    }

    private Equipo equipo(int id) throws SQLException {
        return equipos.equipo(id).orElseThrow(() -> new ErrorNegocio("El equipo ya no existe."));
    }

    // ------------------------------------------------------------------ perfiles

    public List<PerfilMtto> perfiles() throws SQLException {
        return repo.perfiles();
    }

    /** Perfiles activos que se pueden aplicar a este tipo de equipo. */
    public List<PerfilMtto> perfilesPara(TipoEquipo tipo) throws SQLException {
        return repo.perfiles().stream().filter(p -> p.datos().activo() && p.datos().aplicaA().aplicaA(tipo)).toList();
    }

    public List<RenglonPerfil> renglones(int idPerfil) throws SQLException {
        return repo.renglones(idPerfil);
    }

    public static DatosPerfil validar(DatosPerfil d) {
        String n = MaquinariaServicio.limpio(d.nombre());
        if (n.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del perfil.");
        }
        if (n.length() > MAX_PERFIL) {
            throw new ErrorNegocio("El nombre del perfil admite hasta " + MAX_PERFIL + " caracteres.");
        }
        String desc = MaquinariaServicio.limpio(d.descripcion());
        if (desc.length() > MAX_DESCRIPCION) {
            throw new ErrorNegocio("La descripción admite hasta " + MAX_DESCRIPCION + " caracteres.");
        }
        return new DatosPerfil(n, desc, d.aplicaA() == null ? AplicaA.TODOS : d.aplicaA(), d.activo());
    }

    public PerfilMtto crearPerfil(DatosPerfil datos) throws SQLException {
        DatosPerfil d = validar(datos);
        nombreLibre(d.nombre(), 0);
        int id = repo.insertarPerfil(d, List.of());
        return repo.perfil(id).orElseThrow(() -> new SQLException("No se encontró el perfil recién creado"));
    }

    public PerfilMtto actualizarPerfil(int id, DatosPerfil datos) throws SQLException {
        PerfilMtto actual = repo.perfil(id).orElseThrow(() -> new ErrorNegocio("El perfil ya no existe."));
        DatosPerfil d = validar(datos);
        if (d.equals(actual.datos())) {
            return actual;
        }
        nombreLibre(d.nombre(), id);
        repo.actualizarPerfil(id, d);
        return repo.perfil(id).orElse(actual);
    }

    /** Borra la plantilla y sus servicios; los equipos que ya se configuraron con ella no cambian. */
    public PerfilMtto eliminarPerfil(int id) throws SQLException {
        PerfilMtto p = repo.perfil(id).orElseThrow(() -> new ErrorNegocio("El perfil ya no existe."));
        repo.borrarPerfil(id);
        return p;
    }

    private void nombreLibre(String nombre, int propio) throws SQLException {
        var otro = repo.perfilPorNombre(nombre);
        if (otro.isPresent() && otro.get().id() != propio) {
            throw new ErrorNegocio("Ya existe el perfil «" + otro.get().nombre() + "».");
        }
    }

    public RenglonPerfil guardarRenglon(int idPerfil, int idRenglon, int idServicio, CriterioMtto criterio)
            throws SQLException {
        repo.perfil(idPerfil).orElseThrow(() -> new ErrorNegocio("El perfil ya no existe."));
        if (idServicio <= 0) {
            throw new ErrorNegocio("Elija el servicio.");
        }
        CriterioMtto c = validar(criterio, null);
        List<RenglonPerfil> actuales = repo.renglones(idPerfil);
        for (RenglonPerfil r : actuales) {
            if (r.idServicio() == idServicio && r.id() != idRenglon) {
                throw new ErrorNegocio("El perfil ya incluye «" + r.servicio() + "».");
            }
        }
        int id = idRenglon;
        if (idRenglon == 0) {
            ServicioMtto s = equipos.servicio(idServicio).orElseThrow(() -> new ErrorNegocio("Elija el servicio."));
            if (!s.activo()) {
                throw new ErrorNegocio("El servicio «" + s.nombre() + "» está inactivo en el catálogo.");
            }
            id = repo.insertarRenglon(idPerfil, idServicio, c);
        } else {
            repo.actualizarRenglon(idRenglon, idServicio, c);
        }
        int buscado = id;
        return repo.renglones(idPerfil).stream().filter(r -> r.id() == buscado).findFirst()
                .orElseThrow(() -> new SQLException("No se encontró el renglón guardado"));
    }

    public void quitarRenglon(int idRenglon) throws SQLException {
        repo.borrarRenglon(idRenglon);
    }

    /** Nuevo perfil con los planes ACTIVOS del equipo (sin su fecha ni lectura base, que son de cada equipo). */
    public PerfilMtto crearPerfilDesdeEquipo(int idMaquinaria, DatosPerfil datos) throws SQLException {
        DatosPerfil d = validar(datos);
        nombreLibre(d.nombre(), 0);
        List<RenglonPerfil> r = new ArrayList<>();
        for (PlanMtto p : repo.planes(idMaquinaria)) {
            if (p.datos().activo()) {
                r.add(new RenglonPerfil(0, 0, p.datos().idServicio(), p.servicio(), p.criterio()));
            }
        }
        if (r.isEmpty()) {
            throw new ErrorNegocio("El equipo no tiene planes activos que guardar como perfil.");
        }
        int id = repo.insertarPerfil(d, r);
        return repo.perfil(id).orElseThrow(() -> new SQLException("No se encontró el perfil recién creado"));
    }

    /**
     * Copia los servicios del perfil como planes del equipo (los que ya tenga se respetan). Fecha base obligatoria;
     * lectura base obligatoria si el equipo tiene medidor y algún servicio vence por uso. Todo o nada.
     */
    public ResultadoAplicar aplicarPerfil(int idPerfil, int idMaquinaria, LocalDate fechaBase, Double lecturaBase,
            LocalDate hoy) throws SQLException {
        Equipo e = equipo(idMaquinaria);
        PerfilMtto perfil = repo.perfil(idPerfil).orElseThrow(() -> new ErrorNegocio("El perfil ya no existe."));
        if (!perfil.datos().activo()) {
            throw new ErrorNegocio("El perfil «" + perfil.nombre() + "» está inactivo.");
        }
        if (!perfil.datos().aplicaA().aplicaA(e.datos().tipo())) {
            throw new ErrorNegocio("El perfil «" + perfil.nombre() + "» es para " + perfil.datos().aplicaA().etiqueta()
                    .toLowerCase() + "; el equipo es " + e.datos().tipo().etiqueta().toLowerCase() + ".");
        }
        boolean medidor = e.datos().unidad().llevaLecturas();
        Set<Integer> yaTiene = new HashSet<>();
        repo.planes(idMaquinaria).forEach(p -> yaTiene.add(p.datos().idServicio()));
        List<DatosPlan> nuevos = new ArrayList<>();
        int omitidos = 0, noAplicables = 0, usoIgnorado = 0;
        for (RenglonPerfil r : repo.renglones(idPerfil)) {
            if (yaTiene.contains(r.idServicio())) {
                omitidos++;
                continue;
            }
            CriterioMtto c = r.criterio();
            if (!medidor && c.porUso()) {
                if (!c.porCalendario()) {
                    noAplicables++;
                    continue;
                }
                usoIgnorado++;
                c = c.soloCalendario();
            }
            nuevos.add(new DatosPlan(r.idServicio(), c, fechaBase, medidor ? lecturaBase : null, true));
        }
        List<DatosPlan> validados = new ArrayList<>();
        for (DatosPlan d : nuevos) {
            validados.add(validar(e, d, repo.mantenimientos(idMaquinaria, d.idServicio()), hoy));
        }
        List<Integer> ids = List.of();
        if (!validados.isEmpty()) {
            ids = repo.insertarPlanes(idMaquinaria, validados);
            registrarBase(e, validados.get(0), hoy);
        }
        return new ResultadoAplicar(validados.size(), omitidos, noAplicables, usoIgnorado, ids);
    }
}
