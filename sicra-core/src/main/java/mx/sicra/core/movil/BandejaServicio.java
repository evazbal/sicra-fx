package mx.sicra.core.movil;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import mx.sicra.core.aplicaciones.AplicacionElegible;
import mx.sicra.core.aplicaciones.AplicacionesSeleccionDAO;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.eventos.AplicacionMultipleServicio;
import mx.sicra.core.eventos.CabeceraActividad;
import mx.sicra.core.eventos.CapturaActividad;
import mx.sicra.core.eventos.DestinoMultiple;
import mx.sicra.core.eventos.EventoEspecial;
import mx.sicra.core.eventos.EventosDAO;
import mx.sicra.core.eventos.RenglonAplicacion;
import mx.sicra.core.eventos.RenglonInsumoCampo;
import mx.sicra.core.eventos.RenglonPersona;
import mx.sicra.core.eventos.RepartoMultiple;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.melgas.MelgasSeleccionDAO;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Bandeja de reportes de SiCRA Móvil: revisar, corregir, validar (pasar a producción) o rechazar.
 * <p>
 * <b>Validar</b> no tiene fórmulas propias: arma la captura TOTAL del reporte y la da de alta con
 * {@link AplicacionMultipleServicio} (mismas reglas, mismo reparto POR PLANTAS de mano de obra, insumos y
 * aplicaciones, misma boleta), y marca el reporte como validado en la MISMA transacción (decisión del usuario,
 * 24-dic-2026: «estandarizar los criterios de repartir por plantas»).
 */
public class BandejaServicio {

    public static final int MAX_MOTIVO = 255;

    /** Resultado de {@link #guardar}. */
    public sealed interface Guardado {

        record Hecho(DetalleReporte detalle) implements Guardado {
        }

        record SinCambios(DetalleReporte detalle) implements Guardado {
        }

        /** Otro lo cambió, validó, rechazó o borró mientras se editaba; {@code actual} null si ya no existe. */
        record EnConflicto(DetalleReporte actual) implements Guardado {
        }
    }

    /** Resultado de {@link #validar}. */
    public sealed interface Validacion {

        /** Pasó a producción: una actividad por melga ({@code ids}) con la {@code boleta}. */
        record Hecha(int boleta, List<Integer> ids, String aviso) implements Validacion {
        }

        /** Lo revisado ya no es lo que hay en la base; no se validó nada. */
        record EnConflicto(DetalleReporte actual) implements Validacion {
        }
    }

    /** Parte de cada melga al validar (vista previa). */
    public record Parte(MelgaReportada melga, double plantasEquivalentes, double fraccion) {
    }

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public BandejaServicio() {
        this(ProveedorConexion.POOL, RegistroCambios.NINGUNO);
    }

    public BandejaServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ------------------------------------------------------------------ lectura

    public List<ReporteCampo> listar(FiltroBandeja filtro) throws SQLException {
        return new BandejaDAO(conexiones).listar(filtro);
    }

    public Optional<DetalleReporte> detalle(int idReporte) throws SQLException {
        return detalle(new BandejaDAO(conexiones), idReporte, false);
    }

    private static Optional<DetalleReporte> detalle(BandejaDAO dao, int idReporte, boolean apartar)
            throws SQLException {
        Optional<ReporteCampo> r = dao.reporte(idReporte, apartar);
        if (r.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new DetalleReporte(r.get(), dao.melgas(idReporte), dao.personas(idReporte),
                dao.insumos(idReporte), dao.aplicaciones(idReporte)));
    }

    /** Último precio registrado del insumo ({idPrecio, precio}); se fija al agregarlo al reporte. */
    public double[] ultimoPrecio(int idInsumo) throws SQLException {
        return new BandejaDAO(conexiones).ultimoPrecio(idInsumo);
    }

    /** Cómo se repartirá entre las melgas (por plantas × porcentaje), para mostrarlo antes de validar. */
    public static List<Parte> reparto(List<MelgaReportada> melgas) {
        List<Double> eq = new ArrayList<>();
        for (MelgaReportada m : melgas) {
            eq.add(RepartoMultiple.plantasEquivalentes(m.plantas(), m.porcentaje()));
        }
        double total = eq.stream().mapToDouble(Double::doubleValue).sum();
        List<Parte> l = new ArrayList<>();
        for (int i = 0; i < melgas.size(); i++) {
            l.add(new Parte(melgas.get(i), eq.get(i), total > 0 ? eq.get(i) / total : 0));
        }
        return l;
    }

    // ------------------------------------------------------------------ reglas de la edición

    /** Lanza {@link ErrorNegocio} con el primer renglón inválido de la edición. */
    public static void validarEdicion(DetalleReporte d) {
        Set<Integer> melgas = new HashSet<>();
        for (MelgaReportada m : d.melgas()) {
            if (!melgas.add(m.idMelga())) {
                throw new ErrorNegocio("La melga «" + m.nombre() + "» está dos veces.");
            }
            if (m.porcentaje() < 1 || m.porcentaje() > 100) {
                throw new ErrorNegocio("El porcentaje trabajado de «" + m.nombre() + "» debe ser de 1 a 100.");
            }
        }
        Set<String> personas = new HashSet<>();
        for (PersonaReportada p : d.personas()) {
            if (!(p.jornales() > 0)) {
                throw new ErrorNegocio("Los jornales de «" + p.nombre() + "» deben ser mayores a cero.");
            }
            if (!personas.add(p.idEmpleado() + "|" + p.idSalario())) {
                throw new ErrorNegocio("«" + p.nombre() + "» está dos veces"
                        + (p.conSalario() ? " con el salario «" + p.salario() + "»" : "") + ".");
            }
        }
        Set<Integer> insumos = new HashSet<>();
        for (InsumoReportado i : d.insumos()) {
            if (!insumos.add(i.idInsumo())) {
                throw new ErrorNegocio("«" + i.nombre() + "» está dos veces: sume las cantidades en un renglón.");
            }
            if (!(i.cantidad() > 0)) {
                throw new ErrorNegocio("La cantidad de «" + i.nombre() + "» debe ser mayor a cero.");
            }
        }
        Set<Integer> apl = new HashSet<>();
        for (AplicacionReportada a : d.aplicaciones()) {
            if (!apl.add(a.idAplicacion())) {
                throw new ErrorNegocio("La aplicación «" + a.descripcion() + "» está dos veces.");
            }
            if (!(a.unidades() > 0)) {
                throw new ErrorNegocio("Las unidades de la aplicación «" + a.descripcion()
                        + "» deben ser mayores a cero.");
            }
        }
    }

    // ------------------------------------------------------------------ guardar

    /**
     * Graba la edición de un reporte PENDIENTE: solo lo que cambió y en una transacción. Si en la base ya no es igual
     * a {@code original} (otro lo editó, validó o rechazó), no graba nada.
     */
    public Guardado guardar(DetalleReporte original, DetalleReporte nuevo) throws SQLException {
        validarEdicion(nuevo);
        if (nuevo.mismoContenido(original)) {
            return new Guardado.SinCambios(original);
        }
        int id = original.reporte().id();
        return enTransaccion(dao -> {
            DetalleReporte actual = detalle(dao, id, true).orElse(null);
            if (actual == null || !actual.reporte().pendiente() || !actual.mismoContenido(original)) {
                return new Guardado.EnConflicto(actual);
            }
            sincronizar(dao, id, original.melgas(), nuevo.melgas(), MelgaReportada::id, MelgaReportada::mismoContenido,
                    "movil_reporte_melga", "idReporteMelga", m -> dao.escribirMelga(id, m));
            sincronizar(dao, id, original.personas(), nuevo.personas(), PersonaReportada::id,
                    PersonaReportada::mismoContenido, "movil_reporte_personal", "idReportePersonal",
                    p -> dao.escribirPersona(id, p));
            sincronizar(dao, id, original.insumos(), nuevo.insumos(), InsumoReportado::id,
                    InsumoReportado::mismoContenido, "movil_reporte_insumo", "idReporteInsumo",
                    i -> dao.escribirInsumo(id, i));
            sincronizar(dao, id, original.aplicaciones(), nuevo.aplicaciones(), AplicacionReportada::id,
                    AplicacionReportada::mismoContenido, "movil_reporte_aplicacion", "idReporteAplicacion",
                    a -> dao.escribirAplicacion(id, a));
            return new Guardado.Hecho(detalle(dao, id, false).orElseThrow());
        }, g -> g instanceof Guardado.Hecho
                ? List.<String[]>of(new String[]{"movil_actividad_reportada", "UPDATE", String.valueOf(id)})
                : List.<String[]>of());
    }

    @FunctionalInterface
    private interface Escritura<T> {
        void escribir(T t) throws SQLException;
    }

    @FunctionalInterface
    private interface Igual<T> {
        boolean igual(T a, T b);
    }

    /** Borra los renglones que ya no están, inserta los nuevos y actualiza los que cambiaron. */
    private static <T> void sincronizar(BandejaDAO dao, int idReporte, List<T> antes, List<T> ahora,
            ToIntFunction<T> id, Igual<T> igual, String tabla, String llave, Escritura<T> escribir)
            throws SQLException {
        Map<Integer, T> previos = new HashMap<>();
        for (T t : antes) {
            previos.put(id.applyAsInt(t), t);
        }
        Set<Integer> siguen = new HashSet<>();
        for (T t : ahora) {
            int i = id.applyAsInt(t);
            if (i > 0) {
                siguen.add(i);
            }
        }
        for (Integer i : previos.keySet()) {
            if (!siguen.contains(i)) {
                dao.borrar(tabla, llave, i);
            }
        }
        for (T t : ahora) {
            int i = id.applyAsInt(t);
            T previo = previos.get(i);
            if (i <= 0 || previo == null) {
                escribir.escribir(t);
            } else if (!igual.igual(previo, t)) {
                escribir.escribir(t);
            }
        }
    }

    // ------------------------------------------------------------------ validar

    /**
     * Pasa el reporte a producción con el evento especial elegido. {@code revisado} es lo que la oficina tenía en
     * pantalla (null = sin revisión de conflicto, p. ej. desde la pantalla anterior); si ya no coincide con la base, no
     * valida nada.
     *
     * @throws ErrorNegocio si el reporte ya no está pendiente o falta algo para validarlo
     */
    public Validacion validar(int idReporte, DetalleReporte revisado, int idValidador, EventoEspecial evento,
            LocalDate hoy) throws SQLException {
        List<Integer> creados = new ArrayList<>();
        Validacion v = enTransaccion(dao -> {
            DetalleReporte d = detalle(dao, idReporte, true)
                    .orElseThrow(() -> new ErrorNegocio("El reporte ya no existe."));
            if (revisado != null && !d.mismoContenido(revisado)) {
                return new Validacion.EnConflicto(d);
            }
            if (!d.reporte().pendiente()) {
                throw new ErrorNegocio("El reporte ya no está pendiente (se validó o rechazó).");
            }
            validarEdicion(d);
            ProveedorConexion misma = dao.conexion();
            EventosDAO eventos = new EventosDAO(misma);
            CapturaActividad total = capturaTotal(d, new AplicacionesSeleccionDAO(misma),
                    new AplicacionMultipleServicio(eventos, new MelgasSeleccionDAO(misma)));
            AplicacionMultipleServicio am = new AplicacionMultipleServicio(eventos, new MelgasSeleccionDAO(misma));
            ReporteCampo r = d.reporte();
            CabeceraActividad cab = new CabeceraActividad(r.fechaActividad(), r.idActividad(),
                    eventos.siguienteBoleta(), r.observaciones(),
                    (evento == null ? EventoEspecial.NINGUNO : evento).status());
            List<DestinoMultiple> destinos = d.melgas().stream()
                    .map(m -> new DestinoMultiple(m.idMelga(), m.porcentaje())).toList();
            AplicacionMultipleServicio.Procesada p = am.procesar(r.idLote(), cab, destinos, total, hoy, true);
            dao.marcarValidado(idReporte, p.ids().get(0), p.boleta(), idValidador);
            creados.addAll(p.ids());
            return new Validacion.Hecha(p.boleta(), p.ids(), p.aviso());
        }, x -> List.<String[]>of());
        if (v instanceof Validacion.Hecha) {
            for (int id : creados) {
                cambios.registrar("actividadmelgas", "INSERT", id);
            }
            cambios.registrar("movil_actividad_reportada", "UPDATE", idReporte);
        }
        return v;
    }

    /** La captura TOTAL del reporte en los términos del núcleo de Eventos (la reparte Aplicación Múltiple). */
    static CapturaActividad capturaTotal(DetalleReporte d, AplicacionesSeleccionDAO aplicaciones,
            AplicacionMultipleServicio am) throws SQLException {
        if (d.melgas().isEmpty()) {
            throw new ErrorNegocio("El reporte no tiene melgas: agregue al menos una antes de validar.");
        }
        if (d.personas().isEmpty()) {
            throw new ErrorNegocio("El reporte no tiene personal: agregue al menos una persona antes de validar.");
        }
        List<RenglonPersona> personas = new ArrayList<>();
        for (PersonaReportada p : d.personas()) {
            if (!p.conSalario()) {
                throw new ErrorNegocio("«" + p.nombre() + "» no tiene salario: asígnelo en la ficha Personal antes de "
                        + "validar.");
            }
            personas.add(new RenglonPersona(0, p.idEmpleado(), p.nombre(), p.idSalario(), p.salario(), p.idPrecio(),
                    p.tarifa(), p.jornales(), true));
        }
        List<RenglonInsumoCampo> insumos = new ArrayList<>();
        for (InsumoReportado i : d.insumos()) {
            if (i.idPrecio() <= 0) {
                throw new ErrorNegocio("«" + i.nombre() + "» no tiene precio registrado: captúrelo en Precios de "
                        + "insumos antes de validar.");
            }
            insumos.add(new RenglonInsumoCampo(0, i.idInsumo(), i.nombre(), i.unidad(), i.idPrecio(), i.precio(),
                    i.cantidad(), 1.0, 0));
        }
        List<RenglonAplicacion> apl = new ArrayList<>();
        if (!d.aplicaciones().isEmpty()) {
            int idPrograma = d.reporte().idPrograma();
            Map<Integer, AplicacionElegible> delPrograma = new HashMap<>();
            if (idPrograma > 0) {
                for (AplicacionElegible a : aplicaciones.listar(idPrograma)) {
                    delPrograma.put(a.id(), a);
                }
            }
            for (AplicacionReportada a : d.aplicaciones()) {
                AplicacionElegible e = delPrograma.get(a.idAplicacion());
                if (e == null) {
                    throw new ErrorNegocio("La aplicación «" + a.descripcion() + "» ya no está en el programa del "
                            + "lote: quítela del reporte.");
                }
                // sus insumos (dosis, último precio) y su revisión: las del núcleo de Eventos
                apl.add(am.aplicacion(a.idAplicacion(), a.descripcion(), e.costo(), a.unidades()));
            }
        }
        return new CapturaActividad(personas, insumos, apl);
    }

    // ------------------------------------------------------------------ rechazar

    /** Rechaza un reporte pendiente con su motivo. */
    public void rechazar(int idReporte, String motivo, int idValidador) throws SQLException {
        String m = motivo == null ? "" : motivo.strip();
        if (m.isEmpty()) {
            throw new ErrorNegocio("Indique el motivo del rechazo (el encargado lo ve en «Mis reportes»).");
        }
        if (m.length() > MAX_MOTIVO) {
            throw new ErrorNegocio("El motivo admite hasta " + MAX_MOTIVO + " caracteres.");
        }
        if (!new BandejaDAO(conexiones).rechazar(idReporte, m, idValidador)) {
            throw new ErrorNegocio("El reporte ya no está pendiente (se validó o rechazó).");
        }
        cambios.registrar("movil_actividad_reportada", "UPDATE", idReporte);
    }

    // ------------------------------------------------------------------ transacción

    @FunctionalInterface
    private interface Trabajo<T> {
        T correr(BandejaDAO dao) throws SQLException;
    }

    private <T> T enTransaccion(Trabajo<T> t, Function<T, List<String[]>> auditar) throws SQLException {
        T r;
        try (Connection c = conexiones.abrir()) {
            ProveedorConexion misma = () -> sinCerrar(c);
            BandejaDAO dao = new BandejaDAO(misma);
            if (!c.getAutoCommit()) {
                r = t.correr(dao);
            } else {
                c.setAutoCommit(false);
                try {
                    r = t.correr(dao);
                    c.commit();
                } catch (SQLException | RuntimeException e) {
                    c.rollback();
                    throw e;
                } finally {
                    c.setAutoCommit(true);
                }
            }
        }
        for (String[] a : auditar.apply(r)) {
            cambios.registrar(a[0], a[1], Integer.parseInt(a[2]));
        }
        return r;
    }

    /** La misma conexión, pero cerrarla no la cierra (la cierra {@link #enTransaccion}). */
    static Connection sinCerrar(Connection c) {
        return (Connection) Proxy.newProxyInstance(BandejaServicio.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> {
                    if (m.getName().equals("close")) {
                        return null;
                    }
                    try {
                        return m.invoke(c, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }
}
