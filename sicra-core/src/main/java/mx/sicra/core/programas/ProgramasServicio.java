package mx.sicra.core.programas;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import mx.sicra.core.nutricion.AnalisisSolucion;
import mx.sicra.core.nutricion.CalculadoraAplicacion;
import mx.sicra.core.nutricion.InsumoAplicado;
import mx.sicra.core.nutricion.QuimicaSolucion;
import mx.sicra.core.nutricion.RangosBalance;
import mx.sicra.core.nutricion.Semaforo;
import mx.sicra.core.nutricion.TotalesAplicacion;
import mx.sicra.core.nutricion.TotalesPrograma;
import mx.sicra.core.servicio.ErrorNegocio;

/** Programas de nutrición: lectura y cálculo de aplicaciones y programas (las reglas, en {@code nutricion}). */
public class ProgramasServicio {

    private final ProgramasRepositorio repo;

    public ProgramasServicio() {
        this(new ProgramasDAO());
    }

    public ProgramasServicio(ProgramasRepositorio repo) {
        this.repo = repo;
    }

    /** Todas las aplicaciones de la empresa para el selector global de reportes (id mayor primero). */
    public List<AplicacionParaReporte> aplicacionesParaReporte(int idEmpresa) throws SQLException {
        return repo.aplicacionesParaReporte(idEmpresa);
    }

    public List<ProgramaListado> programas(int idEmpresa) throws SQLException {
        return repo.programas(idEmpresa);
    }

    public List<ZonaProduccion> zonas(int idCultivo) throws SQLException {
        return repo.zonas(idCultivo);
    }

    public List<AplicacionListado> aplicaciones(int idPrograma) throws SQLException {
        return repo.aplicaciones(idPrograma);
    }

    public Optional<EncabezadoAplicacion> encabezado(int idAplicacion) throws SQLException {
        return repo.encabezado(idAplicacion);
    }

    public LinkedHashMap<String, String> etapasObjetivo(int idCultivo) throws SQLException {
        return repo.etapasObjetivo(idCultivo);
    }

    /** El diseño de la aplicación con el último precio de cada insumo como costo (0 si no tiene precio). */
    public List<RenglonDiseno> diseno(int idAplicacion) throws SQLException {
        Map<Integer, Float> precios = repo.ultimosPrecios();
        List<RenglonDiseno> l = new ArrayList<>();
        for (RenglonDiseno r : repo.diseno(idAplicacion)) {
            l.add(r.conCosto(precios.getOrDefault(r.idInsumo(), 0f)));
        }
        return l;
    }

    /** Insumos para añadir al diseño (dosis 0, con su último precio), en el orden pedido; omite los que no existen. */
    public List<RenglonDiseno> paraAnadir(List<Integer> idsInsumo) throws SQLException {
        Map<Integer, Float> precios = repo.ultimosPrecios();
        List<RenglonDiseno> l = new ArrayList<>();
        for (int id : idsInsumo) {
            repo.insumoParaDiseno(id).ifPresent(r -> l.add(r.conCosto(precios.getOrDefault(id, 0f))));
        }
        return l;
    }

    /**
     * Totales, semáforo y calculadora de un diseño.
     *
     * @param zona banda de la zona de producción; {@code null} = sin semáforo
     */
    public static AnalisisAplicacion analizar(List<RenglonDiseno> diseno, int volAgua, RangosBalance zona) {
        List<InsumoAplicado> aplicados = new ArrayList<>();
        List<QuimicaSolucion.Componente> mezcla = new ArrayList<>();
        for (RenglonDiseno r : diseno) {
            aplicados.add(r.aplicado());
            if (r.esNutriente()) {
                mezcla.add(r.componente());
            }
        }
        TotalesAplicacion t = CalculadoraAplicacion.totales(aplicados, volAgua);
        Semaforo s = zona == null ? null : CalculadoraAplicacion.semaforoAplicacion(t, zona);
        return new AnalisisAplicacion(t, s, AnalisisSolucion.de(mezcla, volAgua));
    }

    /** Aporte acumulado y costo de todas las aplicaciones del programa. */
    public TotalesPrograma totalesPrograma(int idPrograma) throws SQLException {
        return CalculadoraAplicacion.totalesPrograma(repo.aportesPrograma(idPrograma));
    }

    /** Acumulado del programa fecha por fecha (gráficas de acumulados por hectárea y por planta). */
    public java.util.List<CalculadoraAplicacion.PuntoAcumulado> acumuladoPorFecha(int idPrograma) throws SQLException {
        return CalculadoraAplicacion.acumuladoPorFecha(repo.aportesFechadosPrograma(idPrograma));
    }

    // ------------------------------------------------------------------ escritura del programa

    static final int MAX_NOMBRE = 80, MAX_VARIEDAD = 50, MAX_DESTINO = 80;
    private static final Pattern CICLO = Pattern.compile("\\d{4}-\\d{4}");

    /**
     * Resultado de guardar: el id, cuántas aplicaciones se actualizaron y qué tomaron del programa (zona nueva,
     * densidad nueva).
     */
    public record Guardado(int id, int aplicacionesActualizadas, boolean zona, boolean densidad) {
    }

    /** «  plan   md2 » → «PLAN MD2»; {@code null} → «». */
    static String limpiar(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /**
     * Valida y normaliza lo capturado (como ProgNutUI): nombre, cultivo, zona, ciclo «AAAA-AAAA» y densidad mayor
     * a cero obligatorios; nombre, variedad y destino en mayúsculas y sin pasarse del largo de la columna.
     */
    public static DatosPrograma validar(DatosPrograma d) {
        String nombre = limpiar(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del programa.");
        }
        largo(nombre, MAX_NOMBRE, "El nombre");
        if (d.idCultivo() <= 0) {
            throw new ErrorNegocio("Elija el cultivo del programa.");
        }
        if (d.idZona() <= 0) {
            throw new ErrorNegocio("Elija la zona de producción (la banda del semáforo).");
        }
        String ciclo = d.ciclo() == null ? "" : d.ciclo().trim();
        if (!CICLO.matcher(ciclo).matches()) {
            throw new ErrorNegocio("Escriba el ciclo de producción como AAAA-AAAA (p. ej. "
                    + "2025-2027).");
        }
        if (d.densidad() <= 0) {
            throw new ErrorNegocio("La densidad de siembra (plantas/ha) debe ser mayor a cero.");
        }
        String variedad = limpiar(d.variedad());
        largo(variedad, MAX_VARIEDAD, "La variedad");
        String destino = limpiar(d.destino());
        largo(destino, MAX_DESTINO, "El destino");
        return new DatosPrograma(nombre, d.idCultivo(), d.idZona(), variedad, ciclo, destino, d.densidad());
    }

    private static void largo(String s, int max, String que) {
        if (s.length() > max) {
            throw new ErrorNegocio(que + " admite hasta " + max + " caracteres (tiene "
                    + s.length() + ").");
        }
    }

    /** Alta de un programa (sin aplicaciones). */
    public Guardado crear(int idEmpresa, DatosPrograma d) throws SQLException {
        return new Guardado(repo.crear(idEmpresa, validar(d)), 0, false, false);
    }

    /**
     * Guarda los cambios del programa. Lo que cambie de la zona de producción o de la densidad de siembra lo toman
     * también TODAS sus aplicaciones (decisión del usuario, 21-dic-2026): el semáforo se calcula con la banda de la
     * zona y los aportes por planta con la densidad. La pantalla lo confirma antes.
     *
     * @param antes el programa como estaba (para saber qué cambió)
     */
    public Guardado actualizar(ProgramaListado antes, DatosPrograma d) throws SQLException {
        DatosPrograma v = validar(d);
        boolean zona = v.idZona() != antes.idZona();
        boolean densidad = v.densidad() != antes.densidad();
        int n = repo.actualizar(antes.id(), v, zona, densidad);
        return new Guardado(antes.id(), n, zona, densidad);
    }

    /** Copia el programa con sus aplicaciones e insumos; devuelve el id de la copia. */
    public int clonar(int idPrograma) throws SQLException {
        return repo.clonar(idPrograma);
    }

    public UsosPrograma usos(int idPrograma) throws SQLException {
        return repo.usos(idPrograma);
    }

    /**
     * Elimina el programa con sus aplicaciones, salvo que esté en uso (lote, actividades de campo, requisiciones,
     * órdenes técnicas o reportes de SiCRA Móvil): entonces {@link ErrorNegocio} con el
     * motivo.
     */
    public void eliminar(int idPrograma) throws SQLException {
        UsosPrograma u = repo.usos(idPrograma);
        if (u.enUso()) {
            throw new ErrorNegocio(motivoEnUso(u));
        }
        repo.eliminar(idPrograma);
    }

    /** «No se puede eliminar: lo sigue 1 lote y 3 actividades de campo registran sus aplicaciones.» */
    public static String motivoEnUso(UsosPrograma u) {
        List<String> m = new ArrayList<>();
        if (u.lotes() > 0) {
            m.add(u.lotes() == 1 ? "lo sigue 1 lote" : "lo siguen " + u.lotes() + " lotes");
        }
        if (u.actividades() > 0) {
            m.add(u.actividades() + (u.actividades() == 1 ? " actividad de campo registra" : " actividades de campo "
                    + "registran") + " sus aplicaciones");
        }
        if (u.requisiciones() > 0) {
            m.add("tiene aplicaciones en " + u.requisiciones() + (u.requisiciones() == 1 ? " requisición"
                    : " renglones de requisición"));
        }
        if (u.ordenesTecnicas() > 0) {
            m.add("tiene aplicaciones en " + u.ordenesTecnicas() + (u.ordenesTecnicas() == 1 ? " orden técnica"
                    : " órdenes técnicas"));
        }
        if (u.reportesMovil() > 0) {
            m.add("tiene aplicaciones reportadas desde SiCRA Móvil (" + u.reportesMovil() + ")");
        }
        String lista = m.size() == 1 ? m.get(0)
                : String.join(", ", m.subList(0, m.size() - 1)) + " y " + m.get(m.size() - 1);
        return "No se puede eliminar: " + lista + ". Puede clonarlo para hacer uno nuevo.";
    }

    public List<PlantillaProtocolo> plantillas(int idCultivo) throws SQLException {
        return repo.plantillas(idCultivo);
    }

    /**
     * Semáforo del programa contra la zona (la misma regla que ProgNutUI y los reportes); {@code null} si no hay
     * zona.
     */
    public static Semaforo semaforo(TotalesPrograma t, ZonaProduccion zona) {
        return zona == null || t == null ? null : CalculadoraAplicacion.semaforoPrograma(t, zona.rangos());
    }
    // ------------------------------------------------------------------ aplicaciones

    static final int MAX_DESCRIPCION = 100, MAX_OBSERVACIONES = 300;

    /** Resultado de guardar una aplicación: su id y si se guardaron los insumos (no, si ya se usó en campo). */
    public record AplicacionGuardada(int id, boolean insumosGuardados) {
    }

    /**
     * Valida y normaliza una aplicación (como ProgNutUI): programa, zona, fecha y descripción obligatorias
     * (mayúsculas, hasta 100), al menos un insumo, sin repetir y con dosis mayor a cero, agua no negativa,
     * observaciones hasta 300 (vacías = {@code null}).
     */
    public static DatosAplicacion validarAplicacion(DatosAplicacion d, List<RenglonDiseno> insumos) {
        if (d.idPrograma() <= 0) {
            throw new ErrorNegocio("Elija primero el programa de la aplicación.");
        }
        String desc = limpiar(d.descripcion());
        if (desc.isEmpty()) {
            throw new ErrorNegocio("Escriba la descripción de la aplicación.");
        }
        largo(desc, MAX_DESCRIPCION, "La descripción");
        if (d.fecha() == null) {
            throw new ErrorNegocio("Elija la fecha de la aplicación.");
        }
        if (d.idZona() <= 0) {
            throw new ErrorNegocio("El programa no tiene zona de producción: elíjala en la pestaña Programas.");
        }
        if (d.volAgua() < 0) {
            throw new ErrorNegocio("El volumen de agua no puede ser negativo.");
        }
        if (insumos == null || insumos.isEmpty()) {
            throw new ErrorNegocio("Agregue al menos un insumo a la aplicación.");
        }
        java.util.Set<Integer> vistos = new java.util.HashSet<>();
        for (RenglonDiseno r : insumos) {
            if (!vistos.add(r.idInsumo())) {
                throw new ErrorNegocio("«" + r.nombre() + "» está repetido: cada insumo va una sola vez.");
            }
            if (!(r.dosis() > 0)) {
                throw new ErrorNegocio("Escriba la dosis de «" + r.nombre() + "» (mayor a cero).");
            }
        }
        String obs = d.observaciones() == null ? "" : d.observaciones().trim();
        largo(obs, MAX_OBSERVACIONES, "Las observaciones");
        String etapa = d.etapaObjetivo() == null || d.etapaObjetivo().isBlank() ? null : d.etapaObjetivo();
        return new DatosAplicacion(d.idPrograma(), d.idZona(), desc, d.fecha(), d.volAgua(), d.densidad(),
                d.objetivoNutrimental(), etapa, obs.isEmpty() ? null : obs);
    }

    public AplicacionGuardada crearAplicacion(int idEmpresa, DatosAplicacion d, List<RenglonDiseno> insumos)
            throws SQLException {
        return new AplicacionGuardada(repo.crearAplicacion(idEmpresa, validarAplicacion(d, insumos), insumos), true);
    }

    /**
     * Guarda los cambios. Si la aplicación ya se registró en actividades de campo solo se guarda el encabezado (lo
     * aplicado en campo no puede cambiar de insumos), como en ProgNutUI.
     */
    public AplicacionGuardada actualizarAplicacion(int idAplicacion, DatosAplicacion d, List<RenglonDiseno> insumos)
            throws SQLException {
        return new AplicacionGuardada(idAplicacion,
                repo.actualizarAplicacion(idAplicacion, validarAplicacion(d, insumos), insumos));
    }

    public int clonarAplicacion(int idAplicacion, int idEmpresa) throws SQLException {
        return repo.clonarAplicacion(idAplicacion, idEmpresa);
    }

    public int actividadesDeAplicacion(int idAplicacion) throws SQLException {
        return repo.actividadesDeAplicacion(idAplicacion);
    }

    /** La saca del programa (sin borrarla), salvo que ya se haya usado en actividades de campo. */
    public void quitarAplicacionDelPrograma(int idAplicacion) throws SQLException {
        revisarMovible(idAplicacion, "quitar del programa");
        if (!repo.quitarAplicacionDelPrograma(idAplicacion)) {   // alguien la usó entre la revisión y el cambio
            revisarMovible(idAplicacion, "quitar del programa");
            throw new ErrorNegocio("La aplicación ya no existe.");
        }
    }

    /**
     * La pasa a otro programa con su zona y densidad, salvo que ya se haya usado en actividades de campo o que el
     * destino sea el mismo programa.
     */
    public void moverAplicacion(int idAplicacion, int idProgramaActual, ProgramaListado destino) throws SQLException {
        if (destino == null || destino.id() == idProgramaActual) {
            throw new ErrorNegocio("Elija un programa distinto al actual.");
        }
        revisarMovible(idAplicacion, "mover a otro programa");
        if (!repo.moverAplicacion(idAplicacion, destino.id(), destino.idZona(), destino.densidad())) {
            revisarMovible(idAplicacion, "mover a otro programa");
            throw new ErrorNegocio("La aplicación ya no existe.");
        }
    }

    /**
     * Una aplicación sale de su programa (quitar o mover) solo si no se ha usado en campo ni se ha dirigido a
     * melgas concretas: esas melgas son del lote del programa y quedarían ligadas a otro programa (o a ninguno).
     */
    private void revisarMovible(int idAplicacion, String accion) throws SQLException {
        String motivo = motivoNoMovible(idAplicacion, accion);
        if (motivo != null) {
            throw new ErrorNegocio(motivo);
        }
    }

    /**
     * Por qué la aplicación no puede salir de su programa (ver {@link #revisarMovible}), o {@code null} si puede. Lo
     * usa también ProgNutUI, para que las dos pantallas apliquen la misma regla.
     *
     * @param accion «quitar del programa», «mover a otro programa»
     */
    public String motivoNoMovible(int idAplicacion, String accion) throws SQLException {
        if (repo.actividadesDeAplicacion(idAplicacion) > 0) {
            return "No se puede " + accion + ": la aplicación ya se registró en actividades de campo.";
        }
        int melgas = repo.melgasAsignadas(idAplicacion);
        if (melgas > 0) {
            return "No se puede " + accion + ": la aplicación ya está asignada a " + (melgas == 1 ? "1 melga"
                    : melgas + " melgas") + " del lote (Melgas destino). Si de verdad no corresponde, quite primero "
                    + "esa asignación.";
        }
        return null;
    }

    public Optional<LotePrograma> loteDelPrograma(int idPrograma) throws SQLException {
        return repo.loteDelPrograma(idPrograma);
    }

    public List<MelgaDestino> melgasDestino(int idLote, int idAplicacion) throws SQLException {
        return repo.melgasDestino(idLote, idAplicacion);
    }

    /** Fija el área de la aplicación; «algunas melgas» exige al menos una. */
    public void guardarDestino(int idAplicacion, DestinoAplicacion modo, List<Integer> idsMelgas) throws SQLException {
        List<Integer> ids = idsMelgas == null ? List.of() : List.copyOf(idsMelgas);
        if (modo == DestinoAplicacion.ALGUNAS_MELGAS && ids.isEmpty()) {
            throw new ErrorNegocio("Marque al menos una melga.");
        }
        repo.guardarDestino(idAplicacion, modo, ids);
    }

    /** Área de aplicación de cada aplicación del programa (pestaña «Melgas destino»). */
    public List<AreaAplicacion> areasDelPrograma(int idPrograma) throws SQLException {
        return repo.areasDelPrograma(idPrograma);
    }

    /** Aplicaciones del programa sin área definida (aviso al cerrar, como ProgNutUI). */
    public List<AreaAplicacion> sinArea(int idPrograma) throws SQLException {
        return repo.areasDelPrograma(idPrograma).stream().filter(a -> !a.definida()).toList();
    }
}
