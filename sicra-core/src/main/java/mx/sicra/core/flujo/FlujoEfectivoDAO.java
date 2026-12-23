package mx.sicra.core.flujo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import mx.sicra.core.insumos.precios.PrecioVigente;
import mx.sicra.core.lotes.ReglasLotes;

/**
 * Núcleo de datos del módulo de FLUJO DE EFECTIVO (F1): arma la serie por periodo con los movimientos
 * DERIVADOS de la base de datos del cultivo, sin almacenar nada (se recalcula al vuelo):
 *
 * <ul>
 *   <li><b>Gastos reales</b> (pasado): mano de obra ({@code manoobraactividad}), insumos
 *       ({@code insumosactividad}) y distribuibles ({@code gasto_distribuido_lote_detalle}), fechados por
 *       {@code am.FechaActividad} / {@code gdd.FechaGasto}. Mismas fórmulas que {@code RentabilidadDAO}.</li>
 *   <li><b>Superficie sembrada</b> en el periodo ({@code melgas.fechaSiembra}).</li>
 *   <li><b>Cosecha proyectada</b> (futuro): plantas y superficie a cosechar de cada melga NO cosechada,
 *       ubicadas en su fecha de cosecha estimada (inducción objetivo + DDTIF), misma prioridad que el
 *       Tren/BioBalance.</li>
 * </ul>
 *
 * <p>El <b>bucketing</b> por periodicidad (semanal/quincenal/mensual) se hace en Java (ver
 * {@link Periodicidad#inicio(LocalDate)}), así que las consultas solo devuelven fechas crudas.
 *
 * <p>El importe $ del ingreso (unidad de venta × rendimiento × precio − merma), el saldo acumulado y los
 * movimientos manuales llegan en fases posteriores (requieren las tablas de la migración V185).
 */
public final class FlujoEfectivoDAO {

    /**
     * Periodicidad del flujo; el inicio del periodo identifica el bucket.
     *
     * <p><b>La rejilla arranca en la fecha "Desde" del escenario</b>: el primer periodo empieza exactamente
     * ahí (no en el lunes ni en el día 1 anterior) y cada uno empieza donde termina el anterior. Así un flujo
     * semanal con Desde = domingo 01/11 tiene periodos 01/11, 08/11, 15/11…, y una fecha del 03/11 cae en el
     * primero. La única forma de saber a qué periodo pertenece una fecha es junto con ese origen.
     */
    public enum Periodicidad {
        SEMANAL, QUINCENAL, MENSUAL;

        /**
         * Inicio del periodo al que pertenece {@code f}, con {@code origen} (la fecha Desde del escenario)
         * como inicio del primer periodo. Se calcula con la MISMA cadena que usa el flujo, así no puede
         * desalinearse.
         *
         * <p>Una fecha ANTERIOR al origen no pertenece a ningún periodo de la serie: se devuelve
         * {@code origen.minusDays(1)}, un valor inequívocamente anterior al primer periodo, para que las
         * comparaciones con el piso del flujo la descarten (si devolviera el origen, el histórico entraría
         * como si fuera del primer periodo).
         */
        public LocalDate inicio(LocalDate f, LocalDate origen) {
            if (f == null || origen == null) return null;
            if (f.isBefore(origen)) return origen.minusDays(1);   // fuera de la serie, por la izquierda
            if (f.equals(origen)) return origen;
            if (this == SEMANAL) {                       // cadena exacta de +7 días: aritmética directa
                long dias = java.time.temporal.ChronoUnit.DAYS.between(origen, f);
                return origen.plusDays((dias / 7) * 7);
            }
            LocalDate ini = origen;                      // QUINCENAL / MENSUAL: recorrer la cadena
            for (int guard = 0; guard < 5000; guard++) {
                LocalDate sig = siguienteInicio(ini);
                if (f.isBefore(sig)) return ini;
                ini = sig;
            }
            return ini;
        }

        /** Inicio del periodo siguiente, dado el inicio de uno (para recorrer la línea de tiempo sin huecos). */
        public LocalDate siguienteInicio(LocalDate ini) {
            switch (this) {
                case SEMANAL:   return ini.plusWeeks(1);
                case QUINCENAL: return ini.getDayOfMonth() <= 15 ? ini.withDayOfMonth(16)
                                                                 : ini.plusMonths(1).withDayOfMonth(1);
                case MENSUAL:
                default:        return ini.plusMonths(1);
            }
        }

        /**
         * Primer periodo que el flujo proyecta (no real): el siguiente al que contiene el corte real, o el
         * inicio del flujo si el corte quedó antes de "Desde". Lo usan el flujo y el servicio con el mismo
         * cálculo, para que el recorte de la proyección y el de las cédulas coincidan.
         */
        public LocalDate primerPeriodoFuturo(LocalDate corte, LocalDate origen) {
            if (corte == null || origen == null) return origen;
            if (corte.isBefore(origen)) return origen;
            return siguienteInicio(inicio(corte, origen));
        }
    }

    /** Una fila del flujo (un periodo) con los movimientos derivados. */
    public static final class FilaPeriodo {
        public LocalDate inicio;
        public double manoObra, insumos, distribuibles;   // gastos reales
        public double supSembrada;                          // ha sembradas en el periodo
        public double plantasCosecha, supCosecha;           // a cosechar (proyectado) en el periodo
        public double totalGastos() { return manoObra + insumos + distribuibles; }
    }

    private FlujoEfectivoDAO() {}

    /**
     * Serie del flujo por periodo. Los gastos y la superficie sembrada se filtran a [{@code desde},
     * {@code hastaGastos}]; la cosecha proyectada se incluye desde {@code desde} en adelante (futuro).
     *
     * @param idCultivo 0 = todos los cultivos; &gt;0 = solo ese cultivo.
     */
    public static List<FilaPeriodo> construirSerie(Periodicidad per, LocalDate desde, LocalDate hastaGastos,
            int idCultivo, Connection conn) throws SQLException {
        TreeMap<LocalDate, FilaPeriodo> mapa = new TreeMap<>();
        java.sql.Date dDesde = java.sql.Date.valueOf(desde);
        java.sql.Date dHasta = java.sql.Date.valueOf(hastaGastos);
        String filtroCult = idCultivo > 0 ? " AND l.idCultivo = ? " : "";

        // --- Mano de obra (gasto real) ---
        String qMO = "SELECT am.FechaActividad AS f, SUM(moa.UnidadesRealizadas*pi.precio) AS imp "
                + "FROM manoobraactividad moa "
                + "JOIN actividadmelgas am ON moa.idActividadMelga = am.idActividadMelga "
                + "JOIN melgas m ON am.idMelga = m.idMelga "
                + "JOIN lotes l ON m.idLote = l.idLote "
                + "JOIN precioinsumos pi ON moa.idPrecioInsumos = pi.idPrecioInsumos "
                + "WHERE am.FechaActividad BETWEEN ? AND ? " + filtroCult
                + "GROUP BY am.FechaActividad";
        acumularPorFecha(conn, qMO, dDesde, dHasta, idCultivo, per, desde, mapa, (fila, v) -> fila.manoObra += v);

        // --- Insumos aplicados (gasto real) ---
        String qIns = "SELECT am.FechaActividad AS f, SUM(ia.UnidadesAplicadas*ia.Cantidad*pi.precio) AS imp "
                + "FROM insumosactividad ia "
                + "JOIN actividadmelgas am ON ia.idActividadMelga = am.idActividadMelga "
                + "JOIN melgas m ON am.idMelga = m.idMelga "
                + "JOIN lotes l ON m.idLote = l.idLote "
                + "JOIN precioinsumos pi ON ia.idPrecio = pi.idPrecioInsumos "
                + "WHERE am.FechaActividad BETWEEN ? AND ? " + filtroCult
                + "GROUP BY am.FechaActividad";
        acumularPorFecha(conn, qIns, dDesde, dHasta, idCultivo, per, desde, mapa, (fila, v) -> fila.insumos += v);

        // --- Gastos distribuibles (ya repartidos al lote) ---
        String qDist = "SELECT gdd.FechaGasto AS f, SUM(gdd.importe) AS imp "
                + "FROM gasto_distribuido_lote_detalle gdd "
                + "JOIN lotes l ON gdd.idLote = l.idLote "
                + "WHERE gdd.FechaGasto BETWEEN ? AND ? " + filtroCult
                + "GROUP BY gdd.FechaGasto";
        acumularPorFecha(conn, qDist, dDesde, dHasta, idCultivo, per, desde, mapa, (fila, v) -> fila.distribuibles += v);

        // --- Superficie sembrada en el periodo ---
        String qSup = "SELECT m.fechaSiembra AS f, SUM(m.Superficie) AS imp "
                + "FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                + "WHERE m.distribuible = 0 AND m.fechaSiembra BETWEEN ? AND ? " + filtroCult
                + "GROUP BY m.fechaSiembra";
        acumularPorFecha(conn, qSup, dDesde, dHasta, idCultivo, per, desde, mapa, (fila, v) -> fila.supSembrada += v);

        // --- Cosecha proyectada (melgas NO cosechadas) desde 'desde' en adelante ---
        int ddtif = diasCosechaPostInduccion();
        String fcos = ReglasLotes.sqlCosechaProyectada("m", "l", ddtif);
        String qCos = "SELECT " + fcos + " AS f, m.NoPlantas AS plantas, m.Superficie AS sup "
                + "FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) "
                + "AND " + fcos + " IS NOT NULL AND " + fcos + " >= ? " + filtroCult;
        try (PreparedStatement ps = conn.prepareStatement(qCos)) {
            int i = 1;
            ps.setDate(i++, dDesde);
            if (idCultivo > 0) ps.setInt(i, idCultivo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    java.sql.Date f = rs.getDate("f");
                    if (f == null) continue;
                    FilaPeriodo fila = filaDe(mapa, per.inicio(f.toLocalDate(), desde));
                    fila.plantasCosecha += rs.getDouble("plantas");
                    fila.supCosecha += rs.getDouble("sup");
                }
            }
        }
        return new ArrayList<>(mapa.values());
    }

    private interface Acum { void aplicar(FilaPeriodo fila, double valor); }

    private static void acumularPorFecha(Connection conn, String sql, java.sql.Date desde, java.sql.Date hasta,
            int idCultivo, Periodicidad per, LocalDate origen, TreeMap<LocalDate, FilaPeriodo> mapa, Acum acum) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, desde);
            ps.setDate(2, hasta);
            if (idCultivo > 0) ps.setInt(3, idCultivo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    java.sql.Date f = rs.getDate("f");
                    if (f == null) continue;
                    acum.aplicar(filaDe(mapa, per.inicio(f.toLocalDate(), origen)), rs.getDouble("imp"));
                }
            }
        }
    }

    private static FilaPeriodo filaDe(TreeMap<LocalDate, FilaPeriodo> mapa, LocalDate inicio) {
        return mapa.computeIfAbsent(inicio, k -> { FilaPeriodo fp = new FilaPeriodo(); fp.inicio = k; return fp; });
    }

    /** Días entre la inducción floral y la cosecha (DDTIF), de la configuración del sistema. */
    public static int diasCosechaPostInduccion() {
        try {
            return new mx.sicra.core.lotes.LotesDAO().diasCosechaPostInduccion();
        } catch (SQLException | RuntimeException e) {
            return 170;
        }
    }

    /** Expresión SQL de la fecha de cosecha proyectada por melga (inducción objetivo + DDTIF), misma
     *  prioridad que el Tren/BioBalance. Requiere alias de tabla m (melgas) y l (lotes). */
    private static String fechaCosechaProyExpr() {
        int ddtif = diasCosechaPostInduccion();
        return ReglasLotes.sqlCosechaProyectada("m", "l", ddtif);
    }

    /* ================= Persistencia (requiere la migración V185 aplicada) ================= */

    // ================================================================ catálogos de la pantalla

    /** Opción de un catálogo (cultivo, unidad de venta, lote, plantilla de protocolo). */
    public record Opcion(int id, String nombre) {
        @Override
        public String toString() {
            return nombre;
        }
    }

    private static List<Opcion> opciones(Connection conn, String sql) throws SQLException {
        List<Opcion> l = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) l.add(new Opcion(rs.getInt(1), rs.getString(2)));
        }
        return l;
    }

    /** Cultivos del catálogo, por nombre. */
    public static List<Opcion> cultivos(Connection conn) throws SQLException {
        return opciones(conn, "SELECT idCultivo, Nombre FROM cat_cultivo ORDER BY Nombre");
    }

    /** Unidades de venta (cat_unidad_cosecha), por nombre. */
    public static List<Opcion> unidadesCosecha(Connection conn) throws SQLException {
        return opciones(conn, "SELECT idUnidadCosecha, Nombre FROM cat_unidad_cosecha ORDER BY Nombre");
    }

    /** Lotes con su etiqueta «(id) Nombre», para ubicar las siembras planificadas. */
    public static List<Opcion> lotes(Connection conn) throws SQLException {
        return opciones(conn, "SELECT idLote, CONCAT('(', idLote, ') ', NombreLote) FROM lotes ORDER BY NombreLote");
    }

    /** Plantillas de protocolo activas (todas los cultivos), por nombre. */
    public static List<Opcion> protocolosActivos(Connection conn) throws SQLException {
        return opciones(conn, "SELECT id_protocolo, nombre FROM cat_protocolos_nutricion WHERE status=1 ORDER BY nombre");
    }

    /** Cabecera/configuración de un escenario de flujo. */
    public static final class Escenario {
        public int id;
        public String nombre, descripcion = "";
        public int idCultivo = 0, idEmpresa = 0;
        public LocalDate fechaInicio, fechaFin;
        public String periodicidad = "MENSUAL";
        public double saldoInicial = 0;
        public String moneda = "MXN";
        public int idUnidadCosechaDefault = 0; // unidad de venta por default (0 = default del cultivo)
        public LocalDate fechaCorteReal;
        public String proyeccionGastoModo = "PROMEDIO_HISTORICO", proyeccionGastoBase = "GLOBAL";
        /** Meses hacia atrás desde el corte para promediar los distribuibles del overhead (0 = sin overhead). */
        public int mesesPromedioDistribuible = 6;
        public String notas = "";
        public int status = 1;
    }

    /** Concepto del catálogo de otros movimientos. */
    public static final class Concepto {
        public int id; public String nombre, tipo, categoria = "";
        @Override public String toString() { return tipo == null ? nombre : nombre + " (" + tipo + ")"; }
    }

    /** Protocolo (plantilla base) del módulo 21 (cat_protocolos_nutricion), fuente del gasto directo. */
    public static final class Protocolo {
        public int id, idCultivo;
        public String nombre = "";
        public Protocolo() {}
        public Protocolo(int id, String nombre) { this.id = id; this.nombre = nombre; }
        @Override public String toString() { return nombre; }
    }

    /** Siembra planificada (área a sembrar dentro del periodo del flujo): genera mantenimiento y cosecha. */
    public static final class SiembraPlaneada {
        public int id, idEscenario, idCultivo = 1, idLote;
        public int idProtocolo;   // 0 = hereda la plantilla del escenario (por cultivo)
        public String identificacion = "";
        public double superficie, plantas;
        public LocalDate fechaSiembra, fechaInduccion;
        public int idUnidadCosecha;
        public double rendimientoPorPlanta, precioPorUnidad, mermaPct;
        public boolean incluir = true;
        public String notas = "";
        public int status = 1;
    }

    private static void bindEscenario(PreparedStatement ps, Escenario e) throws SQLException {
        ps.setString(1, e.nombre);
        ps.setString(2, e.descripcion);
        ps.setInt(3, e.idCultivo);
        ps.setInt(4, e.idEmpresa);
        ps.setDate(5, java.sql.Date.valueOf(e.fechaInicio));
        ps.setDate(6, java.sql.Date.valueOf(e.fechaFin));
        ps.setString(7, e.periodicidad);
        ps.setDouble(8, e.saldoInicial);
        ps.setString(9, e.moneda);
        if (e.fechaCorteReal != null) ps.setDate(10, java.sql.Date.valueOf(e.fechaCorteReal)); else ps.setNull(10, java.sql.Types.DATE);
        ps.setString(11, e.proyeccionGastoModo);
        ps.setString(12, e.proyeccionGastoBase);
        ps.setString(13, e.notas);
        ps.setInt(14, e.status);
        ps.setInt(15, e.idUnidadCosechaDefault);
        ps.setInt(16, Math.max(0, Math.min(36, e.mesesPromedioDistribuible)));
    }

    public static int guardarEscenario(Escenario e, Connection conn) throws SQLException {
        if (e.id > 0) {
            String sql = "UPDATE flujo_escenario SET nombre=?, descripcion=?, idCultivo=?, idEmpresa=?, fecha_inicio=?, "
                + "fecha_fin=?, periodicidad=?, saldo_inicial=?, moneda=?, fecha_corte_real=?, proyeccion_gasto_modo=?, "
                + "proyeccion_gasto_base=?, notas=?, Status=?, idUnidadCosecha=?, meses_promedio_distribuible=? "
                + "WHERE idFlujoEscenario=?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bindEscenario(ps, e);
                ps.setInt(17, e.id);
                ps.executeUpdate();
            }
            return e.id;
        }
        String sql = "INSERT INTO flujo_escenario (nombre, descripcion, idCultivo, idEmpresa, fecha_inicio, fecha_fin, "
            + "periodicidad, saldo_inicial, moneda, fecha_corte_real, proyeccion_gasto_modo, proyeccion_gasto_base, "
            + "notas, Status, idUnidadCosecha, meses_promedio_distribuible) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            bindEscenario(ps, e);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) { if (k.next()) e.id = k.getInt(1); }
        }
        return e.id;
    }

    private static Escenario mapEscenario(ResultSet rs) throws SQLException {
        Escenario e = new Escenario();
        e.id = rs.getInt("idFlujoEscenario");
        e.nombre = rs.getString("nombre");
        e.descripcion = rs.getString("descripcion");
        e.idCultivo = rs.getInt("idCultivo");
        e.idEmpresa = rs.getInt("idEmpresa");
        java.sql.Date fi = rs.getDate("fecha_inicio"), ff = rs.getDate("fecha_fin"), fc = rs.getDate("fecha_corte_real");
        e.fechaInicio = fi != null ? fi.toLocalDate() : null;
        e.fechaFin = ff != null ? ff.toLocalDate() : null;
        e.fechaCorteReal = fc != null ? fc.toLocalDate() : null;
        e.periodicidad = rs.getString("periodicidad");
        e.saldoInicial = rs.getDouble("saldo_inicial");
        e.moneda = rs.getString("moneda");
        e.idUnidadCosechaDefault = rs.getInt("idUnidadCosecha");
        e.proyeccionGastoModo = rs.getString("proyeccion_gasto_modo");
        e.proyeccionGastoBase = rs.getString("proyeccion_gasto_base");
        e.mesesPromedioDistribuible = rs.getInt("meses_promedio_distribuible");
        e.notas = rs.getString("notas");
        e.status = rs.getInt("Status");
        return e;
    }

    /* ---------------- fecha de corte real: propuesta desde la BD ---------------- */

    private static final java.time.format.DateTimeFormatter FECHA_CORTA =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Última captura REAL de gasto, por fuente. Es la propuesta natural para la "fecha de corte real":
     * más allá de ahí no hay gasto capturado y el flujo tiene que proyectar. Se lee de las MISMAS tablas
     * de las que sale el gasto real del flujo (mano de obra, insumos aplicados y gastos distribuidos).
     */
    public static final class CapturaReciente {
        public LocalDate manoObra, insumos, distribuibles;

        /** La más reciente de las tres fuentes, o null si no hay ninguna captura. */
        public LocalDate ultima() {
            LocalDate u = null;
            for (LocalDate d : new LocalDate[]{manoObra, insumos, distribuibles}) {
                if (d != null && (u == null || d.isAfter(u))) u = d;
            }
            return u;
        }

        /** Detalle por fuente, para el tooltip del campo. */
        public String detalle() {
            return "mano de obra " + txt(manoObra) + ", insumos " + txt(insumos)
                    + ", distribuibles " + txt(distribuibles);
        }

        private static String txt(LocalDate d) { return d == null ? "sin datos" : d.format(FECHA_CORTA); }
    }

    /** Lee la última fecha capturada por fuente. idCultivo <= 0 = todos los cultivos. */
    public static CapturaReciente ultimaCaptura(int idCultivo, Connection conn) throws SQLException {
        String f = idCultivo > 0 ? " AND l.idCultivo = ? " : "";
        CapturaReciente c = new CapturaReciente();
        c.manoObra = maxFecha(conn, "SELECT MAX(am.FechaActividad) FROM manoobraactividad moa "
                + "JOIN actividadmelgas am ON moa.idActividadMelga = am.idActividadMelga "
                + "JOIN melgas m ON am.idMelga = m.idMelga JOIN lotes l ON m.idLote = l.idLote "
                + "WHERE 1=1 " + f, idCultivo);
        c.insumos = maxFecha(conn, "SELECT MAX(am.FechaActividad) FROM insumosactividad ia "
                + "JOIN actividadmelgas am ON ia.idActividadMelga = am.idActividadMelga "
                + "JOIN melgas m ON am.idMelga = m.idMelga JOIN lotes l ON m.idLote = l.idLote "
                + "WHERE 1=1 " + f, idCultivo);
        c.distribuibles = maxFecha(conn, "SELECT MAX(gdd.FechaGasto) FROM gasto_distribuido_lote_detalle gdd "
                + "JOIN lotes l ON gdd.idLote = l.idLote WHERE 1=1 " + f, idCultivo);
        return c;
    }

    private static LocalDate maxFecha(Connection conn, String sql, int idCultivo) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (idCultivo > 0) ps.setInt(1, idCultivo);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) { java.sql.Date d = rs.getDate(1); return d == null ? null : d.toLocalDate(); }
            }
        }
        return null;
    }

    public static Escenario getEscenario(int id, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM flujo_escenario WHERE idFlujoEscenario=?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return mapEscenario(rs); }
        }
        return null;
    }

    public static List<Escenario> listarEscenarios(Connection conn) throws SQLException {
        List<Escenario> l = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM flujo_escenario WHERE Status=1 ORDER BY fecha_creacion DESC, idFlujoEscenario DESC");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) l.add(mapEscenario(rs));
        }
        return l;
    }

    /**
     * Eliminación LÓGICA de un escenario (Status=0): deja de listarse ({@link #listarEscenarios} filtra
     * Status=1), igual que el resto de SiCRA. No se borra físicamente; sus datos asociados
     * (cosechas/siembras/protocolos) quedan inertes porque el escenario ya no se puede seleccionar.
     */
    public static void eliminarEscenario(int id, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE flujo_escenario SET Status=0 WHERE idFlujoEscenario=?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    public static List<Concepto> listarConceptos(Connection conn) throws SQLException {
        List<Concepto> l = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT idFlujoConcepto, nombre, tipo, categoria FROM flujo_concepto WHERE Status=1 ORDER BY tipo, categoria, nombre");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Concepto c = new Concepto();
                c.id = rs.getInt(1); c.nombre = rs.getString(2); c.tipo = rs.getString(3); c.categoria = rs.getString(4);
                l.add(c);
            }
        }
        return l;
    }

    public static int guardarConcepto(Concepto c, Connection conn) throws SQLException {
        if (c.id > 0) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE flujo_concepto SET nombre=?, tipo=?, categoria=? WHERE idFlujoConcepto=?")) {
                ps.setString(1, c.nombre); ps.setString(2, c.tipo); ps.setString(3, c.categoria); ps.setInt(4, c.id);
                ps.executeUpdate();
            }
            return c.id;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO flujo_concepto (nombre, tipo, categoria) VALUES (?,?,?)", PreparedStatement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, c.nombre); ps.setString(2, c.tipo); ps.setString(3, c.categoria);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) { if (k.next()) c.id = k.getInt(1); }
        }
        return c.id;
    }

    public static List<FlujoEfectivoLogica.MovimientoManual> listarMovimientos(int idEscenario, Connection conn) throws SQLException {
        List<FlujoEfectivoLogica.MovimientoManual> l = new ArrayList<>();
        String sql = "SELECT mm.*, c.nombre AS concepto FROM flujo_movimiento_manual mm "
                + "LEFT JOIN flujo_concepto c ON mm.idFlujoConcepto = c.idFlujoConcepto "
                + "WHERE mm.idFlujoEscenario=? AND mm.Status=1 ORDER BY mm.fecha";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    FlujoEfectivoLogica.MovimientoManual m = new FlujoEfectivoLogica.MovimientoManual();
                    m.id = rs.getInt("idFlujoMovimiento");
                    m.idEscenario = rs.getInt("idFlujoEscenario");
                    m.idConcepto = rs.getInt("idFlujoConcepto");
                    m.esGasto = "GASTO".equalsIgnoreCase(rs.getString("tipo"));
                    m.monto = rs.getDouble("monto");
                    java.sql.Date f = rs.getDate("fecha"), ffr = rs.getDate("fecha_fin_recurrencia");
                    m.fecha = f != null ? f.toLocalDate() : null;
                    m.fechaFinRecurrencia = ffr != null ? ffr.toLocalDate() : null;
                    m.recurrencia = parseRecurrencia(rs.getString("recurrencia"));
                    m.descripcion = rs.getString("descripcion");
                    m.notas = rs.getString("notas");
                    m.concepto = rs.getString("concepto");
                    l.add(m);
                }
            }
        }
        return l;
    }

    private static FlujoEfectivoLogica.Recurrencia parseRecurrencia(String s) {
        try { return FlujoEfectivoLogica.Recurrencia.valueOf(s == null ? "UNICA" : s.trim().toUpperCase()); }
        catch (IllegalArgumentException ex) { return FlujoEfectivoLogica.Recurrencia.UNICA; }
    }

    public static int guardarMovimiento(FlujoEfectivoLogica.MovimientoManual m, Connection conn) throws SQLException {
        String tipo = m.esGasto ? "GASTO" : "INGRESO";
        if (m.id > 0) {
            String sql = "UPDATE flujo_movimiento_manual SET idFlujoConcepto=?, tipo=?, descripcion=?, monto=?, fecha=?, "
                + "recurrencia=?, fecha_fin_recurrencia=?, notas=? WHERE idFlujoMovimiento=?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bindMovimiento(ps, m, tipo);
                ps.setInt(9, m.id);
                ps.executeUpdate();
            }
            return m.id;
        }
        String sql = "INSERT INTO flujo_movimiento_manual (idFlujoConcepto, tipo, descripcion, monto, fecha, recurrencia, "
            + "fecha_fin_recurrencia, notas, idFlujoEscenario) VALUES (?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            bindMovimiento(ps, m, tipo);
            ps.setInt(9, m.idEscenario);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) { if (k.next()) m.id = k.getInt(1); }
        }
        return m.id;
    }

    private static void bindMovimiento(PreparedStatement ps, FlujoEfectivoLogica.MovimientoManual m, String tipo) throws SQLException {
        ps.setInt(1, m.idConcepto);
        ps.setString(2, tipo);
        ps.setString(3, m.descripcion);
        ps.setDouble(4, m.monto);
        ps.setDate(5, java.sql.Date.valueOf(m.fecha));
        ps.setString(6, m.recurrencia.name());
        if (m.fechaFinRecurrencia != null) ps.setDate(7, java.sql.Date.valueOf(m.fechaFinRecurrencia)); else ps.setNull(7, java.sql.Types.DATE);
        ps.setString(8, m.notas);
    }

    public static void eliminarMovimiento(int id, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE flujo_movimiento_manual SET Status=0 WHERE idFlujoMovimiento=?")) {
            ps.setInt(1, id); ps.executeUpdate();
        }
    }

    /* ----- Otros movimientos GLOBALES por EMPRESA (V191) ----- */

    /** Movimientos de la empresa; {@code soloActivos}=true filtra los activos (para generar el flujo). */
    public static List<FlujoEfectivoLogica.MovimientoManual> listarMovimientosEmpresa(int idEmpresa, boolean soloActivos, Connection conn) throws SQLException {
        List<FlujoEfectivoLogica.MovimientoManual> l = new ArrayList<>();
        String sql = "SELECT me.*, c.nombre AS concepto FROM flujo_movimiento_empresa me "
                + "LEFT JOIN flujo_concepto c ON me.idFlujoConcepto = c.idFlujoConcepto "
                + "WHERE me.idEmpresa=? AND me.Status=1 " + (soloActivos ? "AND me.activo=1 " : "")
                + "ORDER BY me.fecha";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    FlujoEfectivoLogica.MovimientoManual m = new FlujoEfectivoLogica.MovimientoManual();
                    m.id = rs.getInt("idFlujoMovEmpresa");
                    m.idEmpresa = rs.getInt("idEmpresa");
                    m.idConcepto = rs.getInt("idFlujoConcepto");
                    m.esGasto = "GASTO".equalsIgnoreCase(rs.getString("tipo"));
                    m.monto = rs.getDouble("monto");
                    java.sql.Date f = rs.getDate("fecha"), ff = rs.getDate("fecha_fin");
                    m.fecha = f != null ? f.toLocalDate() : null;
                    m.fechaFinRecurrencia = ff != null ? ff.toLocalDate() : null;
                    m.recurrencia = parseRecurrencia(rs.getString("recurrencia"));
                    m.activo = rs.getInt("activo") == 1;
                    m.descripcion = rs.getString("descripcion");
                    m.notas = rs.getString("notas");
                    m.concepto = rs.getString("concepto");
                    l.add(m);
                }
            }
        }
        return l;
    }

    public static int guardarMovimientoEmpresa(FlujoEfectivoLogica.MovimientoManual m, Connection conn) throws SQLException {
        String tipo = m.esGasto ? "GASTO" : "INGRESO";
        if (m.id > 0) {
            String sql = "UPDATE flujo_movimiento_empresa SET idFlujoConcepto=?, tipo=?, descripcion=?, monto=?, fecha=?, "
                    + "recurrencia=?, fecha_fin=?, activo=?, notas=? WHERE idFlujoMovEmpresa=?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bindMovEmpresa(ps, m, tipo); ps.setInt(10, m.id); ps.executeUpdate();
            }
            return m.id;
        }
        String sql = "INSERT INTO flujo_movimiento_empresa (idFlujoConcepto, tipo, descripcion, monto, fecha, recurrencia, "
                + "fecha_fin, activo, notas, idEmpresa) VALUES (?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            bindMovEmpresa(ps, m, tipo); ps.setInt(10, m.idEmpresa); ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) { if (k.next()) m.id = k.getInt(1); }
        }
        return m.id;
    }

    private static void bindMovEmpresa(PreparedStatement ps, FlujoEfectivoLogica.MovimientoManual m, String tipo) throws SQLException {
        ps.setInt(1, m.idConcepto);
        ps.setString(2, tipo);
        ps.setString(3, m.descripcion);
        ps.setDouble(4, m.monto);
        ps.setDate(5, m.fecha != null ? java.sql.Date.valueOf(m.fecha) : null);
        ps.setString(6, m.recurrencia.name());
        if (m.fechaFinRecurrencia != null) ps.setDate(7, java.sql.Date.valueOf(m.fechaFinRecurrencia)); else ps.setNull(7, java.sql.Types.DATE);
        ps.setInt(8, m.activo ? 1 : 0);
        ps.setString(9, m.notas);
    }

    public static void eliminarMovimientoEmpresa(int id, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE flujo_movimiento_empresa SET Status=0 WHERE idFlujoMovEmpresa=?")) {
            ps.setInt(1, id); ps.executeUpdate();
        }
    }

    /**
     * Sincroniza {@code flujo_cosecha_estimada} con las melgas NO cosechadas (REFRESCA lo derivado y
     * AGREGA melgas nuevas, conservando lo capturado: unidad/rendimiento/precio/merma/peso). Devuelve el
     * total de filas de cosecha del escenario tras sincronizar.
     */
    public static int sincronizarCosechas(int idEscenario, int idCultivo, Connection conn) throws SQLException {
        return sincronizarCosechas(idEscenario, idCultivo, 0, conn);
    }

    /**
     * Igual que {@link #sincronizarCosechas(int,int,Connection)} pero las melgas nuevas heredan
     * {@code idUnidadDefault} (unidad de venta por default del escenario). Si es 0, se usa el
     * default del cultivo ({@code cultivo_unidad_cosecha}). No toca la unidad de filas ya existentes.
     */
    public static int sincronizarCosechas(int idEscenario, int idCultivo, int idUnidadDefault, Connection conn) throws SQLException {
        String fcos = fechaCosechaProyExpr();
        String filtroCult = idCultivo > 0 ? " AND l.idCultivo = ? " : "";

        // 1) Refresca lo DERIVADO en las filas existentes (conserva lo capturado).
        String upd = "UPDATE flujo_cosecha_estimada fc "
                + "JOIN melgas m ON m.idMelga = fc.idMelga "
                + "JOIN lotes l ON m.idLote = l.idLote "
                + "SET fc.plantas = m.NoPlantas, fc.idLote = m.idLote, fc.fecha_cosecha_estimada = " + fcos + " "
                + "WHERE fc.idFlujoEscenario = ?";
        try (PreparedStatement ps = conn.prepareStatement(upd)) { ps.setInt(1, idEscenario); ps.executeUpdate(); }

        // 2) Agrega melgas nuevas (no cosechadas y no presentes aún en el escenario).
        String ins = "INSERT INTO flujo_cosecha_estimada "
                + "(idFlujoEscenario, idLote, idMelga, plantas, fecha_cosecha_estimada, idUnidadCosecha, frutas_por_planta, incluir, Status) "
                + "SELECT ?, m.idLote, m.idMelga, m.NoPlantas, " + fcos + ", COALESCE(NULLIF(?,0), cu.idUnidadCosecha, 0), 1.00, 1, 1 "
                + "FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                + "LEFT JOIN cultivo_unidad_cosecha cu ON cu.idCultivo = l.idCultivo AND cu.EsDefault = 1 AND cu.Activo = 1 "
                + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) "
                + "AND " + fcos + " IS NOT NULL " + filtroCult
                + "AND NOT EXISTS (SELECT 1 FROM flujo_cosecha_estimada fc WHERE fc.idFlujoEscenario = ? AND fc.idMelga = m.idMelga)";
        try (PreparedStatement ps = conn.prepareStatement(ins)) {
            int i = 1;
            ps.setInt(i++, idEscenario);
            ps.setInt(i++, idUnidadDefault);
            if (idCultivo > 0) ps.setInt(i++, idCultivo);
            ps.setInt(i, idEscenario);
            ps.executeUpdate();
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM flujo_cosecha_estimada WHERE idFlujoEscenario=?")) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getInt(1); }
        }
        return 0;
    }

    /**
     * Melgas pendientes de cosecha (no cosechadas) que NO entran al flujo por NO tener fecha de cosecha
     * proyectable (sin inducción objetivo ni ciclo/cosecha objetivo). Sirve para avisar que falta capturar
     * la inducción. {@code idCultivo} 0 = todos.
     */
    public static int contarMelgasSinProyeccion(int idCultivo, Connection conn) throws SQLException {
        String fcos = fechaCosechaProyExpr();
        String sql = "SELECT COUNT(*) FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) "
                + "AND " + fcos + " IS NULL " + (idCultivo > 0 ? "AND l.idCultivo = ?" : "");
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (idCultivo > 0) ps.setInt(1, idCultivo);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getInt(1); }
        }
        return 0;
    }

    /** Una melga que NO entra al flujo por falta de fecha de cosecha proyectable, con sus datos para auditar. */
    public static final class MelgaRevision {
        public int idLote, idMelga;
        public String nombreLote, melga;
        public LocalDate fechaSiembra, indMelga, cosMelga, indLote, cosLote;
        public Integer cicloLote; // CicloObjetivoDias del lote (null si no capturado)
    }

    /**
     * DETALLE de las melgas que NO se sincronizan (activas, no cosechadas, sin fecha de cosecha proyectable),
     * con las 5 fechas de la cadena COALESCE para ver qué falta o está mal capturado. {@code idCultivo} 0 = todos.
     */
    public static List<MelgaRevision> melgasSinProyeccion(int idCultivo, Connection conn) throws SQLException {
        List<MelgaRevision> l = new ArrayList<>();
        String fcos = fechaCosechaProyExpr();
        String sql = "SELECT l.idLote, l.NombreLote, m.idMelga, m.Identificacion, m.fechaSiembra, "
                + "m.FechaInduccionObjetivo AS indMelga, m.FechaCosechaObjetivo AS cosMelga, "
                + "l.FechaInduccionObjetivo AS indLote, l.CicloObjetivoDias AS cicloLote, l.FechaCosechaObjetivo AS cosLote "
                + "FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) "
                + "AND " + fcos + " IS NULL " + (idCultivo > 0 ? "AND l.idCultivo = ? " : "")
                + "ORDER BY l.NombreLote, m.Identificacion";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (idCultivo > 0) ps.setInt(1, idCultivo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    MelgaRevision r = new MelgaRevision();
                    r.idLote = rs.getInt("idLote");
                    r.nombreLote = rs.getString("NombreLote");
                    r.idMelga = rs.getInt("idMelga");
                    r.melga = rs.getString("Identificacion");
                    r.fechaSiembra = toLocal(rs.getDate("fechaSiembra"));
                    r.indMelga = toLocal(rs.getDate("indMelga"));
                    r.cosMelga = toLocal(rs.getDate("cosMelga"));
                    r.indLote = toLocal(rs.getDate("indLote"));
                    int ciclo = rs.getInt("cicloLote"); r.cicloLote = rs.wasNull() ? null : ciclo;
                    r.cosLote = toLocal(rs.getDate("cosLote"));
                    l.add(r);
                }
            }
        }
        return l;
    }

    private static LocalDate toLocal(java.sql.Date d) { return d != null ? d.toLocalDate() : null; }

    /** Suma de gastos distribuibles en [{@code desde}, {@code hasta}] (para la tasa de overhead). idCultivo 0 = todos. */
    public static double sumaDistribuibles(LocalDate desde, LocalDate hasta, int idCultivo, Connection conn) throws SQLException {
        String sql = "SELECT COALESCE(SUM(gdd.importe),0) FROM gasto_distribuido_lote_detalle gdd "
                + "JOIN lotes l ON gdd.idLote = l.idLote "
                + "WHERE gdd.FechaGasto BETWEEN ? AND ? " + (idCultivo > 0 ? "AND l.idCultivo = ?" : "");
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, java.sql.Date.valueOf(desde));
            ps.setDate(2, java.sql.Date.valueOf(hasta));
            if (idCultivo > 0) ps.setInt(3, idCultivo);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) return rs.getDouble(1); }
        }
        return 0;
    }

    public static List<FlujoEfectivoLogica.CosechaEstimada> listarCosechas(int idEscenario, Connection conn) throws SQLException {
        List<FlujoEfectivoLogica.CosechaEstimada> l = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT fc.*, l.NombreLote AS NombreLote, m.Identificacion AS Identificacion "
                + "FROM flujo_cosecha_estimada fc "
                + "LEFT JOIN lotes l ON l.idLote = fc.idLote "
                + "LEFT JOIN melgas m ON m.idMelga = fc.idMelga "
                + "WHERE fc.idFlujoEscenario=? AND fc.Status=1 "
                + "AND (l.StatusActivo = 1 OR l.StatusActivo IS NULL) " // excluye lotes cerrados (ya cosechados)
                + "AND (m.cosechada = 0 OR m.cosechada IS NULL) "       // excluye melgas ya cosechadas
                + "ORDER BY fc.fecha_cosecha_estimada, fc.idLote, fc.idMelga")) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    FlujoEfectivoLogica.CosechaEstimada c = new FlujoEfectivoLogica.CosechaEstimada();
                    c.id = rs.getInt("idFlujoCosecha");
                    c.idEscenario = rs.getInt("idFlujoEscenario");
                    c.idLote = rs.getInt("idLote");
                    c.idMelga = rs.getInt("idMelga");
                    c.nombreLote = rs.getString("NombreLote");
                    c.nombreMelga = rs.getString("Identificacion");
                    c.plantas = rs.getDouble("plantas");
                    java.sql.Date f = rs.getDate("fecha_cosecha_estimada");
                    c.fechaCosecha = f != null ? f.toLocalDate() : null;
                    c.idUnidadCosecha = rs.getInt("idUnidadCosecha");
                    c.rendimientoPorPlanta = rs.getDouble("rendimiento_por_planta");
                    c.precioPorUnidad = rs.getDouble("precio_por_unidad");
                    c.frutasPorPlanta = rs.getDouble("frutas_por_planta");
                    c.pesoPromedioFruta = rs.getDouble("peso_promedio_fruta");
                    c.mermaPct = rs.getDouble("merma_pct");
                    c.incluir = rs.getInt("incluir") == 1;
                    c.notas = rs.getString("notas");
                    l.add(c);
                }
            }
        }
        return l;
    }

    /**
     * Cambia (y persiste) la unidad de venta de las cosechas de un escenario YA generado. Si
     * {@code idsMelga} es null o vacío, aplica a TODAS las cosechas del escenario; si trae ids,
     * solo a esas melgas. Devuelve cuántas filas se actualizaron.
     */
    public static int cambiarUnidadCosechas(int idEscenario, int idUnidad, java.util.List<Integer> idsMelga, Connection conn) throws SQLException {
        String sql; boolean todas = (idsMelga == null || idsMelga.isEmpty());
        if (todas) {
            sql = "UPDATE flujo_cosecha_estimada SET idUnidadCosecha=? WHERE idFlujoEscenario=? AND Status=1";
        } else {
            StringBuilder in = new StringBuilder();
            for (int i = 0; i < idsMelga.size(); i++) in.append(i == 0 ? "?" : ",?");
            sql = "UPDATE flujo_cosecha_estimada SET idUnidadCosecha=? WHERE idFlujoEscenario=? AND Status=1 AND idMelga IN (" + in + ")";
        }
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int p = 1;
            ps.setInt(p++, idUnidad);
            ps.setInt(p++, idEscenario);
            if (!todas) for (Integer id : idsMelga) ps.setInt(p++, id);
            return ps.executeUpdate();
        }
    }

    /** Guarda los campos CAPTURABLES de una fila de cosecha (no toca lo derivado). */
    public static void guardarCosecha(FlujoEfectivoLogica.CosechaEstimada c, Connection conn) throws SQLException {
        String sql = "UPDATE flujo_cosecha_estimada SET idUnidadCosecha=?, rendimiento_por_planta=?, precio_por_unidad=?, "
            + "frutas_por_planta=?, peso_promedio_fruta=?, merma_pct=?, incluir=?, notas=? WHERE idFlujoCosecha=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, c.idUnidadCosecha);
            ps.setDouble(2, c.rendimientoPorPlanta);
            ps.setDouble(3, c.precioPorUnidad);
            ps.setDouble(4, c.frutasPorPlanta);
            ps.setDouble(5, c.pesoPromedioFruta);
            ps.setDouble(6, c.mermaPct);
            ps.setInt(7, c.incluir ? 1 : 0);
            ps.setString(8, c.notas);
            ps.setInt(9, c.id);
            ps.executeUpdate();
        }
    }

    /* ================= Protocolos (plantillas base) y proyección directa ================= */

    /** Protocolos activos del módulo 21; {@code idCultivo} 0 = todos, &gt;0 = solo ese cultivo. */
    public static List<Protocolo> listarProtocolos(int idCultivo, Connection conn) throws SQLException {
        List<Protocolo> l = new ArrayList<>();
        String sql = "SELECT id_protocolo, nombre, idCultivo FROM cat_protocolos_nutricion WHERE status=1 "
                + (idCultivo > 0 ? "AND idCultivo=? " : "") + "ORDER BY nombre";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (idCultivo > 0) ps.setInt(1, idCultivo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Protocolo p = new Protocolo(rs.getInt("id_protocolo"), rs.getString("nombre"));
                    p.idCultivo = rs.getInt("idCultivo");
                    l.add(p);
                }
            }
        }
        return l;
    }

    /** Cultivos con melgas pendientes (no cosechadas); {@code idCultivoEscenario} &gt;0 limita a ese cultivo. */
    public static List<int[]> cultivosConMelgas(int idCultivoEscenario, Connection conn) throws SQLException {
        // devuelve pares {idCultivo} (el nombre se resuelve en la UI); usa cat_cultivo para ordenar
        List<int[]> l = new ArrayList<>();
        String sql = "SELECT DISTINCT l.idCultivo FROM melgas m JOIN lotes l ON m.idLote=l.idLote "
                + "WHERE m.distribuible=0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga=m.idMelga) "
                + (idCultivoEscenario > 0 ? "AND l.idCultivo=? " : "") + "ORDER BY l.idCultivo";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (idCultivoEscenario > 0) ps.setInt(1, idCultivoEscenario);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) l.add(new int[]{rs.getInt(1)}); }
        }
        return l;
    }

    /** Asignaciones protocolo↔cultivo del escenario: mapa {idCultivo → idProtocolo}. */
    public static java.util.Map<Integer, Integer> listarAsignaciones(int idEscenario, Connection conn) throws SQLException {
        java.util.Map<Integer, Integer> m = new java.util.LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT idCultivo, idProtocolo FROM flujo_escenario_protocolo WHERE idFlujoEscenario=?")) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) m.put(rs.getInt(1), rs.getInt(2)); }
        }
        return m;
    }

    /** Reemplaza las asignaciones del escenario (borra y reinserta; protocolo ≤0 se omite). */
    public static void guardarAsignaciones(int idEscenario, java.util.Map<Integer, Integer> asig, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM flujo_escenario_protocolo WHERE idFlujoEscenario=?")) {
            ps.setInt(1, idEscenario); ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO flujo_escenario_protocolo (idFlujoEscenario, idCultivo, idProtocolo) VALUES (?,?,?)")) {
            for (java.util.Map.Entry<Integer, Integer> e : asig.entrySet()) {
                if (e.getValue() == null || e.getValue() <= 0) continue;
                ps.setInt(1, idEscenario); ps.setInt(2, e.getKey()); ps.setInt(3, e.getValue());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /**
     * Proyección del GASTO DIRECTO futuro desde el PROTOCOLO (plantilla base) asignado a cada cultivo del
     * escenario: para cada melga no cosechada coloca cada aplicación del protocolo en {@code fechaSiembra +
     * DDS}, con costo/ha = Σ(dosis × precio vigente del insumo) — la mano de obra entra como insumo de
     * categoría "MANO DE OBRA" — escalado por la superficie de la melga. Solo fechas que caen en un periodo
     * ≥ {@code futuroDesde}, no después de {@code hasta} ni de la fecha de cosecha de la melga.
     *
     * <p><b>Recorte por los periodos que el flujo realmente contiene</b>: {@code primerBucket} es el inicio
     * del primer periodo de la serie (el lunes de la semana de {@code fecha_inicio}). Las aplicaciones que
     * caen en un periodo ANTERIOR a ese (p. ej. entre el corte real y el inicio del flujo) se descartan aquí,
     * igual que las de un periodo posterior a {@code hasta}: si no, se calcularían y el flujo no las tendría
     * dónde poner. Quedan disponibles con su importe en {@link #detalleDirectoPorArea} ({@code costoFuera})
     * para poder explicarlas en el reporte.
     *
     * @return mapa {inicio de periodo → costo directo proyectado} con SOLO periodos de la serie.
     */
    /** Subconsulta: costo/ha por aplicación del protocolo = Σ(dosis × precio vigente del insumo). */
    // Protocolo efectivo = el propio del lote/siembra si está definido (>0), si no el heredado del escenario
    // (flujo_escenario_protocolo ep). Requiere que ep venga como LEFT JOIN para no perder lotes/siembras con
    // plantilla propia cuyo cultivo no esté asignado en el escenario. Si el resuelto es NULL, el JOIN a
    // det_protocolo_aplicaciones no produce filas (equivale a "no proyecta directo", comportamiento de fallback).
    private static final String PROTO_MELGA   = "COALESCE(NULLIF(l.idProtocolo,0), ep.idProtocolo)";
    private static final String PROTO_SIEMBRA = "COALESCE(NULLIF(sp.idProtocolo,0), ep.idProtocolo)";

    private static final String COSTO_HA_SUB =
            "LEFT JOIN ( "
            + "   SELECT di.id_det_protocolo, SUM(di.dosis_sugerida * pv.precio) AS costo_ha "
            + "   FROM det_protocolo_insumos di "
            + "   JOIN ( " + PrecioVigente.tabla() + " ) pv ON pv.idInsumos = di.idInsumos "
            + "   GROUP BY di.id_det_protocolo "
            + ") c ON c.id_det_protocolo = da.id_det_protocolo ";

    public static java.util.Map<LocalDate, Double> proyectarDesdeProtocolo(Periodicidad per, LocalDate primerBucket,
            LocalDate corte, LocalDate hasta, int idEscenario, Connection conn) throws SQLException {
        java.util.Map<LocalDate, Double> mapa = new TreeMap<>();
        if (primerBucket == null || corte == null) return mapa;
        // Periodo del corte: es el primero que lleva proyección, pero SÓLO de los días posteriores al corte.
        LocalDate periodoCorte = per.inicio(corte, primerBucket);
        if (periodoCorte == null || periodoCorte.isBefore(primerBucket)) periodoCorte = primerBucket;
        String fcos = fechaCosechaProyExpr();
        int ddtif = diasCosechaPostInduccion();

        // 1) Melgas reales no cosechadas.
        String sqlM = "SELECT DATE_ADD(m.fechaSiembra, INTERVAL da.dias_despues_siembra DAY) AS f, "
                + "(COALESCE(c.costo_ha,0) * m.Superficie) AS imp, " + fcos + " AS fcosecha "
                + "FROM melgas m "
                + "JOIN lotes l ON m.idLote = l.idLote "
                + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = ? AND ep.idCultivo = l.idCultivo "
                + "JOIN det_protocolo_aplicaciones da ON da.id_protocolo = " + PROTO_MELGA + " "
                + COSTO_HA_SUB
                + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) "
                + "AND " + fcos + " IS NOT NULL";
        try (PreparedStatement ps = conn.prepareStatement(sqlM)) {
            ps.setInt(1, idEscenario);
            acumularProyeccion(ps, per, primerBucket, periodoCorte, corte, hasta, mapa);
        }

        // 2) Siembras planificadas (DDS negativos = actividades pre-siembra). Cosecha = inducción + DDTIF.
        String sqlS = "SELECT DATE_ADD(sp.fecha_siembra, INTERVAL da.dias_despues_siembra DAY) AS f, "
                + "(COALESCE(c.costo_ha,0) * sp.superficie) AS imp, "
                + ReglasLotes.sqlCosechaDeInduccion("sp.fecha_induccion", ddtif) + " AS fcosecha "
                + "FROM flujo_siembra_planeada sp "
                + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = sp.idFlujoEscenario AND ep.idCultivo = sp.idCultivo "
                + "JOIN det_protocolo_aplicaciones da ON da.id_protocolo = " + PROTO_SIEMBRA + " "
                + COSTO_HA_SUB
                + "WHERE sp.idFlujoEscenario = ? AND sp.Status = 1";
        try (PreparedStatement ps = conn.prepareStatement(sqlS)) {
            ps.setInt(1, idEscenario);
            acumularProyeccion(ps, per, primerBucket, periodoCorte, corte, hasta, mapa);
        }
        return mapa;
    }

    /** Fila de la cédula "gasto directo por área": una melga o siembra planificada con su costo en el periodo. */
    public static final class DirectoArea {
        public String ambito;     // "Melga" | "Siembra"
        public String etiqueta;   // (lote) nombre / melga
        public String protocolo;
        public boolean protocoloPropio;  // true = plantilla propia del lote/siembra; false = heredada del escenario
        public String origenProtocolo() { return protocoloPropio ? "Propio" : "Heredado"; }
        public double superficie, costo;
        /** Costo del protocolo que NO entra al flujo porque su periodo es ANTERIOR al primero de la serie
         *  (p. ej. entre el corte real y la fecha de inicio del flujo). Se informa, no se suma. */
        public double costoAntesCorte;
        public double costoEntreCorteEInicio;
        /** Costo del protocolo que NO entra al flujo porque su periodo es POSTERIOR al fin del escenario. */
        public double costoFueraDespues;
        /** Total fuera del flujo (antes + después). */
        public double costoFuera() { return costoAntesCorte + costoEntreCorteEInicio + costoFueraDespues; }
        /** Motivo por el que el área aporta (o no) al gasto directo proyectado del periodo. Para la cédula 5:
         *  deja ver un lote cuya plantilla quedó fuera del horizonte (posible error de asignación). */
        public String estado() {
            if (costo > 0) return "Proyectado";
            if (costoAntesCorte > 0) return "Ya aplicado";
            if (costoFueraDespues > 0) return "Posterior al fin";
            if (costoEntreCorteEInicio > 0) return "Entre corte e inicio";
            return "Sin costo";
        }
    }

    /**
     * Detalle del gasto directo proyectado AGREGADO por área (melga real o siembra planificada), con los
     * mismos filtros que {@link #proyectarDesdeProtocolo}. Para la cédula auxiliar del reporte: {@code costo}
     * es exactamente lo que la serie suma en la columna "Gasto directo", y {@code costoFuera} lo que el
     * protocolo costaría en periodos que el flujo no contiene.
     *
     * @param primerBucket inicio del primer periodo de la serie ({@code per.inicio(fecha_inicio)}).
     * @param futuroDesde  primer periodo proyectado (siguiente al que contiene el corte real).
     */
    public static List<DirectoArea> detalleDirectoPorArea(Periodicidad per, LocalDate primerBucket,
            LocalDate corteReal, LocalDate hasta, int idEscenario, Connection conn) throws SQLException {
        java.util.LinkedHashMap<String, DirectoArea> map = new java.util.LinkedHashMap<>();
        String fcos = fechaCosechaProyExpr();
        // Periodo del corte: es el primero que lleva proyección, pero sólo de los días posteriores al corte.
        LocalDate periodoCorte = primerBucket == null ? null : per.inicio(corteReal, primerBucket);
        if (periodoCorte == null || (primerBucket != null && periodoCorte.isBefore(primerBucket))) periodoCorte = primerBucket;

        String sqlM = "SELECT CONCAT('M', m.idMelga) AS k, "
                + "l.NombreLote AS lote, l.idLote AS idlote, m.Identificacion AS melga, m.Superficie AS sup, p.nombre AS proto, "
                + "CASE WHEN NULLIF(l.idProtocolo,0) IS NOT NULL THEN 1 ELSE 0 END AS propio, "
                + "DATE_ADD(m.fechaSiembra, INTERVAL da.dias_despues_siembra DAY) AS f, (COALESCE(c.costo_ha,0) * m.Superficie) AS imp, " + fcos + " AS fcosecha "
                + "FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = ? AND ep.idCultivo = l.idCultivo "
                + "JOIN cat_protocolos_nutricion p ON p.id_protocolo = " + PROTO_MELGA + " "
                + "JOIN det_protocolo_aplicaciones da ON da.id_protocolo = " + PROTO_MELGA + " "
                + COSTO_HA_SUB
                + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) AND " + fcos + " IS NOT NULL";
        try (PreparedStatement ps = conn.prepareStatement(sqlM)) {
            ps.setInt(1, idEscenario);
            acumularArea(ps, per, primerBucket, periodoCorte, corteReal, hasta, map, "Melga");
        }

        int ddtif = diasCosechaPostInduccion();
        String sqlS = "SELECT CONCAT('S', sp.idFlujoSiembra) AS k, "
                + "CONCAT('(', sp.idLote, ') ', COALESCE(l.NombreLote,''), ' / ', COALESCE(sp.identificacion,'')) AS etiq, "
                + "sp.superficie AS sup, p.nombre AS proto, "
                + "CASE WHEN NULLIF(sp.idProtocolo,0) IS NOT NULL THEN 1 ELSE 0 END AS propio, "
                + "DATE_ADD(sp.fecha_siembra, INTERVAL da.dias_despues_siembra DAY) AS f, (COALESCE(c.costo_ha,0) * sp.superficie) AS imp, "
                + ReglasLotes.sqlCosechaDeInduccion("sp.fecha_induccion", ddtif) + " AS fcosecha "
                + "FROM flujo_siembra_planeada sp "
                + "LEFT JOIN lotes l ON l.idLote = sp.idLote "
                + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = sp.idFlujoEscenario AND ep.idCultivo = sp.idCultivo "
                + "JOIN cat_protocolos_nutricion p ON p.id_protocolo = " + PROTO_SIEMBRA + " "
                + "JOIN det_protocolo_aplicaciones da ON da.id_protocolo = " + PROTO_SIEMBRA + " "
                + COSTO_HA_SUB
                + "WHERE sp.idFlujoEscenario = ? AND sp.Status = 1";
        try (PreparedStatement ps = conn.prepareStatement(sqlS)) {
            ps.setInt(1, idEscenario);
            acumularAreaSiembra(ps, per, primerBucket, periodoCorte, corteReal, hasta, map, "Siembra");
        }
        return new ArrayList<>(map.values());
    }

    private static void acumularArea(PreparedStatement ps, Periodicidad per, LocalDate primerBucket, LocalDate periodoCorte, LocalDate corteReal, LocalDate hasta,
            java.util.Map<String, DirectoArea> map, String ambito) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                java.sql.Date f = rs.getDate("f");
                if (f == null) continue;
                LocalDate fecha = f.toLocalDate();
                java.sql.Date fc = rs.getDate("fcosecha");
                if (fc != null && fecha.isAfter(fc.toLocalDate())) continue;  // no después de la cosecha
                String k = rs.getString("k");
                DirectoArea a = map.get(k);
                if (a == null) {
                    a = new DirectoArea(); a.ambito = ambito;
                    a.etiqueta = "(" + rs.getInt("idlote") + ") " + rs.getString("lote") + " / " + rs.getString("melga");
                    a.protocolo = rs.getString("proto"); a.protocoloPropio = rs.getInt("propio") == 1;
                    a.superficie = rs.getDouble("sup");
                    map.put(k, a);
                }
                double imp = rs.getDouble("imp");
                clasificar(a, imp, per, primerBucket, periodoCorte, corteReal, hasta, fecha);
            }
        }
    }

    /**
     * Clasifica el costo de UNA aplicación del protocolo según lo que el flujo hace con ella:
     * <ul>
     *   <li><b>dentro</b> ({@code costo}): el periodo es el del corte y la fecha cae DESPUÉS del corte, o el
     *       periodo es posterior. Es la parte proyectada que el flujo suma.</li>
     *   <li><b>antes del corte</b> ({@code costoAntesCorte}): ya transcurrió; su gasto real está en la cédula 3.</li>
     *   <li><b>después del fin</b> ({@code costoFueraDespues}): el periodo queda fuera del horizonte.</li>
     *   <li><b>entre corte e inicio</b> ({@code costoEntreCorteEInicio}): capturada después del corte pero en un
     *       periodo que la serie no contiene (el corte quedó antes del inicio del flujo).</li>
     * </ul>
     */
    private static void clasificar(DirectoArea a, double imp, Periodicidad per, LocalDate primerBucket,
            LocalDate periodoCorte, LocalDate corteReal, LocalDate hasta, LocalDate fecha) {
        if (fecha.isAfter(hasta)) { a.costoFueraDespues += imp; return; }
        LocalDate ini = per.inicio(fecha, primerBucket);
        boolean yaCapturada = corteReal != null && !fecha.isAfter(corteReal);
        if (ini.isBefore(periodoCorte)) {                      // periodo puramente real
            if (yaCapturada) a.costoAntesCorte += imp; else a.costoEntreCorteEInicio += imp;
            return;
        }
        if (ini.equals(periodoCorte) && yaCapturada) { a.costoAntesCorte += imp; return; } // parte real del mixto
        a.costo += imp;                                        // parte proyectada
    }

    /** ¿La aplicación (en {@code fecha}) cae en la parte PROYECTADA que el flujo suma? (misma regla que {@link #clasificar}). */
    private static boolean esProyectado(Periodicidad per, LocalDate primerBucket, LocalDate periodoCorte,
            LocalDate corteReal, LocalDate hasta, LocalDate fecha) {
        if (fecha.isAfter(hasta)) return false;
        LocalDate ini = per.inicio(fecha, primerBucket);
        boolean yaCapturada = corteReal != null && !fecha.isAfter(corteReal);
        if (ini.isBefore(periodoCorte)) return false;
        if (ini.equals(periodoCorte) && yaCapturada) return false;
        return true;
    }

    private static void acumularAreaSiembra(PreparedStatement ps, Periodicidad per, LocalDate primerBucket, LocalDate periodoCorte, LocalDate corteReal, LocalDate hasta,
            java.util.Map<String, DirectoArea> map, String ambito) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                java.sql.Date f = rs.getDate("f");
                if (f == null) continue;
                LocalDate fecha = f.toLocalDate();
                java.sql.Date fc = rs.getDate("fcosecha");
                if (fc != null && fecha.isAfter(fc.toLocalDate())) continue;
                String k = rs.getString("k");
                DirectoArea a = map.get(k);
                if (a == null) {
                    a = new DirectoArea(); a.ambito = ambito;
                    a.etiqueta = rs.getString("etiq"); a.protocolo = rs.getString("proto");
                    a.protocoloPropio = rs.getInt("propio") == 1; a.superficie = rs.getDouble("sup");
                    map.put(k, a);
                }
                double imp = rs.getDouble("imp");
                clasificar(a, imp, per, primerBucket, periodoCorte, corteReal, hasta, fecha);
            }
        }
    }

    /** Fila de la cédula "insumos a utilizar en el periodo": un insumo con su cantidad total y costo. */
    public static final class InsumoResumen {
        public int idInsumos;
        public String nombre, fabricante, categoria;
        public String unidad = "";   // abreviatura de la unidad de medida (cat_unidad_insumo); "" si no está especificada
        public double cantidad;   // Σ (dosis × superficie) de las aplicaciones que entran al flujo (proyectado)
        public double precio;     // último precio vigente
        public double importe() { return cantidad * precio; }
    }

    /**
     * Insumos que el protocolo consumirá en el periodo PROYECTADO del flujo (mismas aplicaciones que suman al
     * directo proyectado de la cédula 5), agregados por insumo: cantidad = Σ(dosis × superficie), último precio
     * e importe = cantidad × precio. La mano de obra aparece como un insumo más (categoría "MANO DE OBRA").
     */
    public static List<InsumoResumen> insumosDelPeriodo(Periodicidad per, LocalDate primerBucket,
            LocalDate corteReal, LocalDate hasta, int idEscenario, Connection conn) throws SQLException {
        java.util.LinkedHashMap<Integer, InsumoResumen> map = new java.util.LinkedHashMap<>();
        String fcos = fechaCosechaProyExpr();
        LocalDate periodoCorte = primerBucket == null ? null : per.inicio(corteReal, primerBucket);
        if (periodoCorte == null || (primerBucket != null && periodoCorte.isBefore(primerBucket))) periodoCorte = primerBucket;
        int ddtif = diasCosechaPostInduccion();
        String[] sql = sqlInsumosProyectados(ddtif, fcos);
        for (String q : sql) {
            try (PreparedStatement ps = conn.prepareStatement(q)) {
                ps.setInt(1, idEscenario);
                acumularInsumo(ps, per, primerBucket, periodoCorte, corteReal, hasta, map);
            }
        }
        return new ArrayList<>(map.values());
    }

    /**
     * Insumos a comprar por PERIODO del flujo: para cada periodo, el detalle por insumo (cantidad = Σ dosis ×
     * superficie de las aplicaciones del protocolo que caen en ese periodo). Responde "¿cuánto de cada insumo
     * necesito este periodo para atender todas las superficies según protocolo y la edad de cada melga?".
     * Misma base que {@link #insumosDelPeriodo} pero sin colapsar el periodo; Σ de todos los periodos = total
     * de {@code insumosDelPeriodo}. Para la cédula 9 (compras por periodo). Sólo trae datos en modo híbrido.
     */
    public static java.util.Map<LocalDate, List<InsumoResumen>> insumosPorPeriodo(Periodicidad per,
            LocalDate primerBucket, LocalDate corteReal, LocalDate hasta, int idEscenario, Connection conn)
            throws SQLException {
        // periodo (inicio) -> (idInsumo -> resumen); TreeMap para periodos en orden cronológico.
        java.util.TreeMap<LocalDate, java.util.LinkedHashMap<Integer, InsumoResumen>> porPeriodo = new java.util.TreeMap<>();
        String fcos = fechaCosechaProyExpr();
        LocalDate periodoCorte = primerBucket == null ? null : per.inicio(corteReal, primerBucket);
        if (periodoCorte == null || (primerBucket != null && periodoCorte.isBefore(primerBucket))) periodoCorte = primerBucket;
        int ddtif = diasCosechaPostInduccion();
        String[] sql = sqlInsumosProyectados(ddtif, fcos);
        for (String q : sql) {
            try (PreparedStatement ps = conn.prepareStatement(q)) {
                ps.setInt(1, idEscenario);
                acumularInsumoPorPeriodo(ps, per, primerBucket, periodoCorte, corteReal, hasta, porPeriodo);
            }
        }
        java.util.Map<LocalDate, List<InsumoResumen>> out = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<LocalDate, java.util.LinkedHashMap<Integer, InsumoResumen>> en : porPeriodo.entrySet())
            out.put(en.getKey(), new ArrayList<>(en.getValue().values()));
        return out;
    }

    /** Las dos consultas (melgas reales no cosechadas + siembras planificadas) que aportan insumos proyectados. */
    private static String[] sqlInsumosProyectados(int ddtif, String fcos) {
        String precioSub = "LEFT JOIN ( " + PrecioVigente.tabla() + " ) pv ON pv.idInsumos = di.idInsumos ";
        String cols = "SELECT i.idInsumos AS idi, i.Nombre AS nom, i.Fabricante AS fab, i.Categoria AS cat, "
                + "COALESCE(u.Abreviatura,'') AS uni, ";
        // El protocolo efectivo (propio del lote/siembra o heredado del escenario) se inyecta en el JOIN.
        java.util.function.Function<String, String> joinsInsumo = proto ->
                "JOIN det_protocolo_aplicaciones da ON da.id_protocolo = " + proto + " "
                + "JOIN det_protocolo_insumos di ON di.id_det_protocolo = da.id_det_protocolo "
                + "JOIN insumos i ON i.idInsumos = di.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida " + precioSub;
        // 1) Melgas reales no cosechadas (ep ligado por el idEscenario del parámetro).
        String sqlM = cols + "(di.dosis_sugerida * m.Superficie) AS cant, COALESCE(pv.precio,0) AS precio, "
                + "DATE_ADD(m.fechaSiembra, INTERVAL da.dias_despues_siembra DAY) AS f, " + fcos + " AS fcosecha "
                + "FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = ? AND ep.idCultivo = l.idCultivo "
                + joinsInsumo.apply(PROTO_MELGA)
                + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) AND " + fcos + " IS NOT NULL";
        // 2) Siembras planificadas (ep correlacionado con sp.idFlujoEscenario; un solo parámetro en el WHERE).
        String sqlS = cols + "(di.dosis_sugerida * sp.superficie) AS cant, COALESCE(pv.precio,0) AS precio, "
                + "DATE_ADD(sp.fecha_siembra, INTERVAL da.dias_despues_siembra DAY) AS f, "
                + ReglasLotes.sqlCosechaDeInduccion("sp.fecha_induccion", ddtif) + " AS fcosecha "
                + "FROM flujo_siembra_planeada sp "
                + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = sp.idFlujoEscenario AND ep.idCultivo = sp.idCultivo "
                + joinsInsumo.apply(PROTO_SIEMBRA)
                + "WHERE sp.idFlujoEscenario = ? AND sp.Status = 1";
        return new String[]{sqlM, sqlS};
    }

    private static void acumularInsumo(PreparedStatement ps, Periodicidad per, LocalDate primerBucket,
            LocalDate periodoCorte, LocalDate corteReal, LocalDate hasta, java.util.Map<Integer, InsumoResumen> map) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                java.sql.Date f = rs.getDate("f");
                if (f == null) continue;
                LocalDate fecha = f.toLocalDate();
                java.sql.Date fc = rs.getDate("fcosecha");
                if (fc != null && fecha.isAfter(fc.toLocalDate())) continue;         // no después de la cosecha
                if (!esProyectado(per, primerBucket, periodoCorte, corteReal, hasta, fecha)) continue; // solo lo del flujo
                int idi = rs.getInt("idi");
                InsumoResumen x = map.get(idi);
                if (x == null) { x = leerInsumo(rs, idi); map.put(idi, x); }
                x.cantidad += rs.getDouble("cant");
            }
        }
    }

    /** Variante que acumula por (periodo del flujo, insumo) para la cédula 9 (compras por periodo). */
    private static void acumularInsumoPorPeriodo(PreparedStatement ps, Periodicidad per, LocalDate primerBucket,
            LocalDate periodoCorte, LocalDate corteReal, LocalDate hasta,
            java.util.TreeMap<LocalDate, java.util.LinkedHashMap<Integer, InsumoResumen>> porPeriodo) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                java.sql.Date f = rs.getDate("f");
                if (f == null) continue;
                LocalDate fecha = f.toLocalDate();
                java.sql.Date fc = rs.getDate("fcosecha");
                if (fc != null && fecha.isAfter(fc.toLocalDate())) continue;
                if (!esProyectado(per, primerBucket, periodoCorte, corteReal, hasta, fecha)) continue;
                if (esManoObraOServicio(rs.getString("cat"))) continue;   // la cédula 9 es lista de COMPRA de material
                LocalDate bucket = per.inicio(fecha, primerBucket);   // periodo del flujo donde cae la aplicación
                int idi = rs.getInt("idi");
                java.util.LinkedHashMap<Integer, InsumoResumen> map = porPeriodo.computeIfAbsent(bucket, k -> new java.util.LinkedHashMap<>());
                InsumoResumen x = map.get(idi);
                if (x == null) { x = leerInsumo(rs, idi); map.put(idi, x); }
                x.cantidad += rs.getDouble("cant");
            }
        }
    }

    /** Categorías que NO son material de compra (mano de obra, servicios); se excluyen de la cédula 9. */
    private static boolean esManoObraOServicio(String categoria) {
        if (categoria == null) return false;
        String c = categoria.trim().toUpperCase();
        return c.contains("MANO DE OBRA") || c.startsWith("SERVICIO");
    }

    /** Crea un InsumoResumen con los datos de identidad/precio/unidad de la fila actual (sin cantidad). */
    private static InsumoResumen leerInsumo(ResultSet rs, int idi) throws SQLException {
        InsumoResumen x = new InsumoResumen();
        x.idInsumos = idi; x.nombre = rs.getString("nom");
        x.fabricante = rs.getString("fab"); x.categoria = rs.getString("cat");
        x.unidad = rs.getString("uni"); x.precio = rs.getDouble("precio");
        return x;
    }

    /**
     * Gasto DIRECTO del cultivo desglosado por {@code periodo → categoría → monto}, combinando el gasto REAL
     * capturado (mano de obra + insumos aplicados por categoría, ≤ corte) con el PROYECTADO del protocolo por
     * categoría ({@code incluirProyeccion}, sólo en modo híbrido). La suma de categorías de cada periodo es el
     * "Gasto directo" de ese periodo en el resumen. Para la cédula 8 (desglose del gasto por categoría).
     */
    public static java.util.Map<LocalDate, java.util.Map<String, Double>> gastoDirectoPorCategoriaYPeriodo(
            Periodicidad per, LocalDate primerBucket, LocalDate corte, LocalDate hasta, int idCultivo,
            int idEscenario, boolean incluirProyeccion, Connection conn) throws SQLException {
        java.util.TreeMap<LocalDate, java.util.Map<String, Double>> m = new java.util.TreeMap<>();
        if (primerBucket == null) return m;
        String filtroCult = idCultivo > 0 ? " AND l.idCultivo = ? " : "";

        // --- Real: mano de obra + insumos por categoría, hasta el corte ---
        if (corte != null && !corte.isBefore(primerBucket)) {
            java.sql.Date dDesde = java.sql.Date.valueOf(primerBucket), dHasta = java.sql.Date.valueOf(corte);
            String qMO = "SELECT am.FechaActividad AS f, SUM(moa.UnidadesRealizadas*pi.precio) AS imp "
                    + "FROM manoobraactividad moa JOIN actividadmelgas am ON moa.idActividadMelga = am.idActividadMelga "
                    + "JOIN melgas m ON am.idMelga = m.idMelga JOIN lotes l ON m.idLote = l.idLote "
                    + "JOIN precioinsumos pi ON moa.idPrecioInsumos = pi.idPrecioInsumos "
                    + "WHERE am.FechaActividad BETWEEN ? AND ? " + filtroCult + "GROUP BY am.FechaActividad";
            try (PreparedStatement ps = conn.prepareStatement(qMO)) {
                ps.setDate(1, dDesde); ps.setDate(2, dHasta); if (idCultivo > 0) ps.setInt(3, idCultivo);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        java.sql.Date f = rs.getDate("f"); if (f == null) continue;
                        addCat(m, per.inicio(f.toLocalDate(), primerBucket), "MANO DE OBRA", rs.getDouble("imp"));
                    }
                }
            }
            String qIns = "SELECT am.FechaActividad AS f, i.Categoria AS cat, SUM(ia.UnidadesAplicadas*ia.Cantidad*pi.precio) AS imp "
                    + "FROM insumosactividad ia JOIN actividadmelgas am ON ia.idActividadMelga = am.idActividadMelga "
                    + "JOIN melgas m ON am.idMelga = m.idMelga JOIN lotes l ON m.idLote = l.idLote "
                    + "JOIN precioinsumos pi ON ia.idPrecio = pi.idPrecioInsumos "
                    + "JOIN insumos i ON i.idInsumos = pi.idInsumos "
                    + "WHERE am.FechaActividad BETWEEN ? AND ? " + filtroCult + "GROUP BY am.FechaActividad, i.Categoria";
            try (PreparedStatement ps = conn.prepareStatement(qIns)) {
                ps.setDate(1, dDesde); ps.setDate(2, dHasta); if (idCultivo > 0) ps.setInt(3, idCultivo);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        java.sql.Date f = rs.getDate("f"); if (f == null) continue;
                        addCat(m, per.inicio(f.toLocalDate(), primerBucket), rs.getString("cat"), rs.getDouble("imp"));
                    }
                }
            }
        }

        // --- Proyectado: protocolo por categoría (sólo híbrido) ---
        if (incluirProyeccion) {
            String fcos = fechaCosechaProyExpr();
            int ddtif = diasCosechaPostInduccion();
            LocalDate periodoCorte = per.inicio(corte, primerBucket);
            if (periodoCorte == null || periodoCorte.isBefore(primerBucket)) periodoCorte = primerBucket;
            String precioSub = "LEFT JOIN ( " + PrecioVigente.tabla() + " ) pv ON pv.idInsumos = di.idInsumos ";
            java.util.function.Function<String, String> joinIns = proto ->
                    "JOIN det_protocolo_aplicaciones da ON da.id_protocolo = " + proto + " "
                    + "JOIN det_protocolo_insumos di ON di.id_det_protocolo = da.id_det_protocolo "
                    + "JOIN insumos i ON i.idInsumos = di.idInsumos " + precioSub;
            String selPM = "SELECT DATE_ADD(m.fechaSiembra, INTERVAL da.dias_despues_siembra DAY) AS f, i.Categoria AS cat, "
                    + "(di.dosis_sugerida * COALESCE(pv.precio,0) * m.Superficie) AS imp, " + fcos + " AS fcosecha "
                    + "FROM melgas m JOIN lotes l ON m.idLote = l.idLote "
                    + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = ? AND ep.idCultivo = l.idCultivo " + joinIns.apply(PROTO_MELGA)
                    + "WHERE m.distribuible = 0 AND l.StatusActivo = 1 AND m.cosechada = 0 AND m.fechaSiembra IS NOT NULL "
                    + "AND NOT EXISTS (SELECT 1 FROM cosechadetalle cd WHERE cd.idMelga = m.idMelga) AND " + fcos + " IS NOT NULL";
            try (PreparedStatement ps = conn.prepareStatement(selPM)) {
                ps.setInt(1, idEscenario);
                acumularCatProy(ps, per, primerBucket, periodoCorte, corte, hasta, m);
            }
            String selPS = "SELECT DATE_ADD(sp.fecha_siembra, INTERVAL da.dias_despues_siembra DAY) AS f, i.Categoria AS cat, "
                    + "(di.dosis_sugerida * COALESCE(pv.precio,0) * sp.superficie) AS imp, "
                    + ReglasLotes.sqlCosechaDeInduccion("sp.fecha_induccion", ddtif) + " AS fcosecha "
                    + "FROM flujo_siembra_planeada sp "
                    + "LEFT JOIN flujo_escenario_protocolo ep ON ep.idFlujoEscenario = sp.idFlujoEscenario AND ep.idCultivo = sp.idCultivo " + joinIns.apply(PROTO_SIEMBRA)
                    + "WHERE sp.idFlujoEscenario = ? AND sp.Status = 1";
            try (PreparedStatement ps = conn.prepareStatement(selPS)) {
                ps.setInt(1, idEscenario);
                acumularCatProy(ps, per, primerBucket, periodoCorte, corte, hasta, m);
            }
        }
        return m;
    }

    private static void acumularCatProy(PreparedStatement ps, Periodicidad per, LocalDate primerBucket,
            LocalDate periodoCorte, LocalDate corte, LocalDate hasta, java.util.Map<LocalDate, java.util.Map<String, Double>> m) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                java.sql.Date f = rs.getDate("f"); if (f == null) continue;
                LocalDate fecha = f.toLocalDate();
                java.sql.Date fc = rs.getDate("fcosecha");
                if (fc != null && fecha.isAfter(fc.toLocalDate())) continue;
                if (!esProyectado(per, primerBucket, periodoCorte, corte, hasta, fecha)) continue;
                addCat(m, per.inicio(fecha, primerBucket), rs.getString("cat"), rs.getDouble("imp"));
            }
        }
    }

    private static void addCat(java.util.Map<LocalDate, java.util.Map<String, Double>> m, LocalDate periodo, String cat, double v) {
        if (periodo == null || v == 0) return;
        String c = (cat == null || cat.trim().isEmpty()) ? "SIN CATEGORIA" : cat.trim().toUpperCase();
        m.computeIfAbsent(periodo, k -> new java.util.LinkedHashMap<>()).merge(c, v, Double::sum);
    }

    /**
     * ¿Una fecha (de gasto o de cosecha) cae en un periodo que la serie del flujo CONTIENE? El flujo siembra
     * un periodo por cada inicio desde {@code primerBucket} hasta {@code ultimoBucket}, así que lo que decide
     * no es la fecha sino el inicio de SU periodo: una cosecha del 2-oct-2027 con fin 30-sep-2027 cae en el
     * periodo del 27-sep y sí entra, mientras una del 15-oct-2027 cae en el del 11-oct y no entra.
     * Es el criterio que aplica {@code FlujoEfectivoLogica.armar} al ubicar cada movimiento en su bucket.
     */
    public static boolean periodoEnFlujo(Periodicidad per, LocalDate fecha, LocalDate primerBucket, LocalDate ultimoBucket) {
        if (fecha == null || primerBucket == null || ultimoBucket == null) return false;
        LocalDate ini = per.inicio(fecha, primerBucket);
        return !ini.isBefore(primerBucket) && !ini.isAfter(ultimoBucket);
    }

    /**
     * Acumula el costo del protocolo por periodo. El periodo que CONTIENE el corte es MIXTO: su parte hasta
     * el corte ya está capturada como gasto real, así que aquí sólo entra lo que cae DESPUÉS del corte; los
     * periodos anteriores al corte no entran y los posteriores entran completos. Así no queda hueco entre el
     * corte y el final de su periodo (que en un flujo mensual serían hasta 30 días sin gasto).
     *
     * @param periodoCorte inicio del periodo que contiene el corte ({@code per.inicio(corte, primerBucket)}).
     * @param corte        fecha de corte del gasto real.
     */
    private static void acumularProyeccion(PreparedStatement ps, Periodicidad per, LocalDate primerBucket,
            LocalDate periodoCorte, LocalDate corte, LocalDate hasta, java.util.Map<LocalDate, Double> mapa) throws SQLException {
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                java.sql.Date f = rs.getDate("f");
                if (f == null) continue;
                LocalDate fecha = f.toLocalDate();
                java.sql.Date fc = rs.getDate("fcosecha");
                if (fc != null && fecha.isAfter(fc.toLocalDate())) continue;  // no después de cosecha
                if (fecha.isAfter(hasta)) continue;
                LocalDate ini = per.inicio(fecha, primerBucket);
                if (ini.isBefore(primerBucket)) continue;                     // periodo fuera de la serie
                if (ini.isBefore(periodoCorte)) continue;                     // periodo puramente real
                if (ini.equals(periodoCorte) && !fecha.isAfter(corte)) continue; // esa parte ya está capturada
                mapa.merge(ini, rs.getDouble("imp"), Double::sum);
            }
        }
    }

    /* ================= Siembras planificadas (V189) ================= */

    public static List<SiembraPlaneada> listarSiembras(int idEscenario, Connection conn) throws SQLException {
        List<SiembraPlaneada> l = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT * FROM flujo_siembra_planeada WHERE idFlujoEscenario=? AND Status=1 ORDER BY fecha_siembra, identificacion")) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    SiembraPlaneada s = new SiembraPlaneada();
                    s.id = rs.getInt("idFlujoSiembra");
                    s.idEscenario = rs.getInt("idFlujoEscenario");
                    s.idCultivo = rs.getInt("idCultivo");
                    s.idLote = rs.getInt("idLote");
                    s.idProtocolo = rs.getInt("idProtocolo");
                    s.identificacion = rs.getString("identificacion");
                    s.superficie = rs.getDouble("superficie");
                    s.plantas = rs.getDouble("plantas");
                    java.sql.Date fs = rs.getDate("fecha_siembra"), fi = rs.getDate("fecha_induccion");
                    s.fechaSiembra = fs != null ? fs.toLocalDate() : null;
                    s.fechaInduccion = fi != null ? fi.toLocalDate() : null;
                    s.idUnidadCosecha = rs.getInt("idUnidadCosecha");
                    s.rendimientoPorPlanta = rs.getDouble("rendimiento_por_planta");
                    s.precioPorUnidad = rs.getDouble("precio_por_unidad");
                    s.mermaPct = rs.getDouble("merma_pct");
                    s.incluir = rs.getInt("incluir") == 1;
                    s.notas = rs.getString("notas");
                    l.add(s);
                }
            }
        }
        return l;
    }

    /** Nombre de lote por id, para las cédulas del reporte (las siembras guardan sólo el id). */
    public static java.util.Map<Integer, String> nombresLotes(Connection conn) throws SQLException {
        java.util.Map<Integer, String> m = new java.util.LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT idLote, NombreLote FROM lotes");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) m.put(rs.getInt(1), rs.getString(2));
        }
        return m;
    }

    /** Nombre de la unidad de venta por id, para las cédulas del reporte. */
    public static java.util.Map<Integer, String> nombresUnidadesCosecha(Connection conn) throws SQLException {
        java.util.Map<Integer, String> m = new java.util.LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT idUnidadCosecha, Nombre FROM cat_unidad_cosecha");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) m.put(rs.getInt(1), rs.getString(2));
        }
        return m;
    }

    public static int guardarSiembra(SiembraPlaneada s, Connection conn) throws SQLException {
        if (s.id > 0) {
            String sql = "UPDATE flujo_siembra_planeada SET idCultivo=?, identificacion=?, superficie=?, plantas=?, "
                    + "fecha_siembra=?, fecha_induccion=?, idUnidadCosecha=?, rendimiento_por_planta=?, precio_por_unidad=?, "
                    + "merma_pct=?, incluir=?, notas=?, idLote=?, idProtocolo=? WHERE idFlujoSiembra=?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bindSiembra(ps, s); ps.setInt(15, s.id); ps.executeUpdate();
            }
            return s.id;
        }
        String sql = "INSERT INTO flujo_siembra_planeada (idCultivo, identificacion, superficie, plantas, fecha_siembra, "
                + "fecha_induccion, idUnidadCosecha, rendimiento_por_planta, precio_por_unidad, merma_pct, incluir, notas, idLote, idProtocolo, idFlujoEscenario) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)) {
            bindSiembra(ps, s);
            ps.setInt(15, s.idEscenario);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) { if (k.next()) s.id = k.getInt(1); }
        }
        return s.id;
    }

    private static void bindSiembra(PreparedStatement ps, SiembraPlaneada s) throws SQLException {
        ps.setInt(1, s.idCultivo);
        ps.setString(2, s.identificacion);
        ps.setDouble(3, s.superficie);
        ps.setDouble(4, s.plantas);
        ps.setDate(5, s.fechaSiembra != null ? java.sql.Date.valueOf(s.fechaSiembra) : null);
        if (s.fechaInduccion != null) ps.setDate(6, java.sql.Date.valueOf(s.fechaInduccion)); else ps.setNull(6, java.sql.Types.DATE);
        ps.setInt(7, s.idUnidadCosecha);
        ps.setDouble(8, s.rendimientoPorPlanta);
        ps.setDouble(9, s.precioPorUnidad);
        ps.setDouble(10, s.mermaPct);
        ps.setInt(11, s.incluir ? 1 : 0);
        ps.setString(12, s.notas);
        ps.setInt(13, s.idLote);
        ps.setInt(14, s.idProtocolo);
    }

    public static void eliminarSiembra(int id, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("UPDATE flujo_siembra_planeada SET Status=0 WHERE idFlujoSiembra=?")) {
            ps.setInt(1, id); ps.executeUpdate();
        }
    }

    /** Siembras planificadas convertidas a cosecha estimada (ingreso): cosecha = inducción + DDTIF. */
    public static List<FlujoEfectivoLogica.CosechaEstimada> siembrasComoCosecha(int idEscenario, Connection conn) throws SQLException {
        List<FlujoEfectivoLogica.CosechaEstimada> l = new ArrayList<>();
        int ddtif = diasCosechaPostInduccion();
        for (SiembraPlaneada s : listarSiembras(idEscenario, conn)) {
            if (s.fechaInduccion == null) continue;              // sin inducción no hay fecha de cosecha
            FlujoEfectivoLogica.CosechaEstimada c = new FlujoEfectivoLogica.CosechaEstimada();
            c.idEscenario = idEscenario;
            c.idMelga = -s.id;                                   // marca (negativo) = planificada
            c.nombreMelga = s.identificacion;
            c.plantas = s.plantas;
            c.fechaCosecha = ReglasLotes.cosechaDeInduccion(s.fechaInduccion, ddtif);
            c.idUnidadCosecha = s.idUnidadCosecha;
            c.rendimientoPorPlanta = s.rendimientoPorPlanta;
            c.precioPorUnidad = s.precioPorUnidad;
            c.mermaPct = s.mermaPct;
            c.incluir = s.incluir;
            l.add(c);
        }
        return l;
    }

    /* ===================== Interpretación de IA (asesor financiero, V196) ===================== */

    /** Interpretación de IA del flujo de un escenario (para el Anexo 2 del PDF y el historial). */
    public static final class InterpretacionIA {
        public int id;
        public int idEscenario;
        public String interpretacion = "";
        public String modelo;
        public String verificacionEstado;
        public boolean seleccionada;
        public java.time.LocalDateTime fecha;
    }

    private static InterpretacionIA mapearInterpretacion(ResultSet rs) throws SQLException {
        InterpretacionIA it = new InterpretacionIA();
        it.id = rs.getInt("id");
        it.idEscenario = rs.getInt("idFlujoEscenario");
        it.interpretacion = rs.getString("interpretacion");
        it.modelo = rs.getString("modelo");
        it.verificacionEstado = rs.getString("verificacion_estado");
        it.seleccionada = rs.getInt("seleccionada") == 1;
        java.sql.Timestamp ts = rs.getTimestamp("fecha_generacion");
        it.fecha = ts != null ? ts.toLocalDateTime() : null;
        return it;
    }

    private static final String SQL_INTERP_COLS =
            "id, idFlujoEscenario, interpretacion, modelo, verificacion_estado, seleccionada, fecha_generacion";

    /** Todas las interpretaciones del escenario, de la más reciente a la más antigua (para el historial). */
    public static java.util.List<InterpretacionIA> listarInterpretacionesIA(int idEscenario, Connection conn) throws SQLException {
        java.util.List<InterpretacionIA> l = new ArrayList<>();
        String sql = "SELECT " + SQL_INTERP_COLS + " FROM flujo_interpretacion_ia WHERE idFlujoEscenario=? "
                + "ORDER BY fecha_generacion DESC, id DESC";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) l.add(mapearInterpretacion(rs));
            }
        }
        return l;
    }

    /** Una interpretación por id (para verla completa). */
    public static InterpretacionIA obtenerInterpretacionIA(int id, Connection conn) throws SQLException {
        String sql = "SELECT " + SQL_INTERP_COLS + " FROM flujo_interpretacion_ia WHERE id=?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapearInterpretacion(rs) : null;
            }
        }
    }

    /** La interpretación que debe ir al Anexo 2: la marcada (seleccionada=1); si ninguna, la más reciente. */
    public static InterpretacionIA obtenerInterpretacionParaReporte(int idEscenario, Connection conn) throws SQLException {
        String sql = "SELECT " + SQL_INTERP_COLS + " FROM flujo_interpretacion_ia WHERE idFlujoEscenario=? "
                + "ORDER BY seleccionada DESC, fecha_generacion DESC, id DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapearInterpretacion(rs) : null;
            }
        }
    }

    /** Marca UNA interpretación como la que va al reporte (desmarca las demás del mismo escenario). */
    public static void marcarInterpretacionSeleccionada(int id, int idEscenario, Connection conn) throws SQLException {
        try (PreparedStatement p1 = conn.prepareStatement(
                "UPDATE flujo_interpretacion_ia SET seleccionada=0 WHERE idFlujoEscenario=?")) {
            p1.setInt(1, idEscenario);
            p1.executeUpdate();
        }
        try (PreparedStatement p2 = conn.prepareStatement(
                "UPDATE flujo_interpretacion_ia SET seleccionada=1 WHERE id=?")) {
            p2.setInt(1, id);
            p2.executeUpdate();
        }
    }

    /** Borra una interpretación del historial. */
    public static void eliminarInterpretacionIA(int id, Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM flujo_interpretacion_ia WHERE id=?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    /** Guarda una interpretación de IA del flujo y devuelve su id generado. */
    public static int guardarInterpretacionIA(int idEscenario, String interpretacion, String contexto,
            String promptClave, Integer promptVersion, String modelo, String verifEstado, Connection conn) throws SQLException {
        String sql = "INSERT INTO flujo_interpretacion_ia (idFlujoEscenario, interpretacion, contexto, "
                + "prompt_clave, prompt_version, modelo, verificacion_estado, fecha_generacion) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, NOW())";
        try (PreparedStatement ps = conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idEscenario);
            ps.setString(2, interpretacion);
            ps.setString(3, contexto);
            ps.setString(4, promptClave);
            if (promptVersion == null) ps.setNull(5, java.sql.Types.INTEGER); else ps.setInt(5, promptVersion);
            ps.setString(6, modelo);
            ps.setString(7, verifEstado);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /** Última interpretación de IA guardada para el escenario, o {@code null} si no hay. */
    public static InterpretacionIA obtenerUltimaInterpretacionIA(int idEscenario, Connection conn) throws SQLException {
        String sql = "SELECT id, idFlujoEscenario, interpretacion, modelo, verificacion_estado, fecha_generacion "
                + "FROM flujo_interpretacion_ia WHERE idFlujoEscenario=? ORDER BY fecha_generacion DESC, id DESC LIMIT 1";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idEscenario);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                InterpretacionIA it = new InterpretacionIA();
                it.id = rs.getInt("id");
                it.idEscenario = rs.getInt("idFlujoEscenario");
                it.interpretacion = rs.getString("interpretacion");
                it.modelo = rs.getString("modelo");
                it.verificacionEstado = rs.getString("verificacion_estado");
                java.sql.Timestamp ts = rs.getTimestamp("fecha_generacion");
                it.fecha = ts != null ? ts.toLocalDateTime() : null;
                return it;
            }
        }
    }
}
