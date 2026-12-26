package mx.sicra.core.protocolos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Plantillas de protocolo de cultivo: protocolo → eventos → insumos ({@code cat_protocolos_nutricion},
 * {@code det_protocolo_aplicaciones}, {@code det_protocolo_insumos}). Fuente única del registro para la pantalla
 * JavaFX y la Swing de respaldo (incluye «Crear desde programa» y guardar «Asignar etapas»); los cálculos (semáforo,
 * demanda vs aporte, etapas) siguen en Pineapple. Reglas: nombre
 * único por cultivo, meses 1-12, densidad &gt; 0; DDS entre {@value #DDS_MIN} y {@value #DDS_MAX} (negativos = antes
 * de la siembra); una sola inducción por protocolo y solo en cultivos que la usan; sin insumos repetidos en un evento;
 * no se elimina un protocolo que usan lotes. Cada cambio se audita.
 */
public class ProtocolosServicio {

    public static final String TABLA = "cat_protocolos_nutricion", TABLA_EVENTOS = "det_protocolo_aplicaciones",
            TABLA_INSUMOS = "det_protocolo_insumos";

    public static final int MAX_NOMBRE = 100, MAX_DESCRIPCION = 255, MAX_FASE = 80, MAX_DESC_EVENTO = 150;
    public static final int DDS_MIN = -365, DDS_MAX = 3650;
    public static final double MAX_RENDIMIENTO = 99_999_999.99, MAX_DOSIS = 99_999;

    /** Clases de fertilidad del suelo del protocolo (aporte del suelo cuando no hay análisis ligado). */
    public static final List<String> FERTILIDADES = List.of("ALTA", "MEDIA ALTA", "MEDIA", "MEDIA BAJA", "BAJA");

    /** Un cultivo (para el filtro y la ficha), con si su grupo usa inducción floral. */
    public record Cultivo(int id, String nombre, boolean usaInduccion) {

        @Override
        public String toString() {
            return nombre;
        }
    }

    /** Ajustes de cálculo del protocolo (los usa el panel de demanda/semáforo). Null = sin definir. */
    public record Ajustes(Integer idBalanceIdeal, String fertilidad, Integer idAnalisisSuelo) {

        public static final Ajustes NINGUNO = new Ajustes(null, null, null);
    }

    /** Zona de balance (banda de relaciones nutrimentales) de un cultivo. */
    public record Zona(int id, int idCultivo, String region) {

        @Override
        public String toString() {
            return region;
        }
    }

    /** Un análisis de suelo para ligarlo al protocolo (lote vacío = análisis suelto). */
    public record AnalisisSuelo(int id, java.time.LocalDate fecha, String lote) {
    }

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public ProtocolosServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public ProtocolosServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ------------------------------------------------------------------ lecturas

    /** Cultivos activos (y los que ya tienen protocolos), por nombre. */
    public List<Cultivo> cultivos() throws SQLException {
        List<Cultivo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT cc.idCultivo, cc.Nombre, IFNULL(g.UsaInduccionFloral,0) FROM cat_cultivo cc "
                + "LEFT JOIN cat_grupo_cultivo g ON g.idGrupoCultivo = cc.idGrupoCultivo "
                + "WHERE cc.Activo = 1 OR cc.idCultivo IN (SELECT idCultivo FROM cat_protocolos_nutricion) "
                + "ORDER BY cc.Nombre"); ResultSet rs = p.executeQuery()) {
            while (rs.next()) {
                l.add(new Cultivo(rs.getInt(1), rs.getString(2), rs.getInt(3) == 1));
            }
        }
        return l;
    }

    /** Protocolos del cultivo (0 = todos), por nombre, con cuántos eventos tienen y si marcan la inducción. */
    public List<Protocolo> listar(int idCultivo) throws SQLException {
        String sql = "SELECT p.id_protocolo, p.nombre, IFNULL(p.descripcion,''), p.idCultivo, IFNULL(cc.Nombre,''), "
                + "p.mes_siembra_inicio, p.mes_siembra_fin, IFNULL(p.densidad_siembra,0), p.rendimiento_objetivo, "
                + "p.status, (SELECT COUNT(*) FROM det_protocolo_aplicaciones d WHERE d.id_protocolo = p.id_protocolo), "
                + "(SELECT COUNT(*) FROM det_protocolo_aplicaciones d WHERE d.id_protocolo = p.id_protocolo "
                + "AND d.es_induccion = 1) FROM cat_protocolos_nutricion p "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = p.idCultivo "
                + (idCultivo > 0 ? "WHERE p.idCultivo = ? " : "") + "ORDER BY p.nombre, p.id_protocolo";
        List<Protocolo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql)) {
            if (idCultivo > 0) {
                p.setInt(1, idCultivo);
            }
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(protocolo(rs));
                }
            }
        }
        return l;
    }

    private static Protocolo protocolo(ResultSet rs) throws SQLException {
        double r = rs.getDouble(9);
        Double rend = rs.wasNull() ? null : r;
        return new Protocolo(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4), rs.getString(5),
                rs.getInt(6), rs.getInt(7), rs.getInt(8), rend, rs.getInt(10) == 1, rs.getInt(11), rs.getInt(12) > 0);
    }

    /** El protocolo, o null si ya no existe. */
    public Protocolo leer(int id) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT p.id_protocolo, p.nombre, IFNULL(p.descripcion,''), p.idCultivo, IFNULL(cc.Nombre,''), "
                + "p.mes_siembra_inicio, p.mes_siembra_fin, IFNULL(p.densidad_siembra,0), p.rendimiento_objetivo, "
                + "p.status, (SELECT COUNT(*) FROM det_protocolo_aplicaciones d WHERE d.id_protocolo = p.id_protocolo), "
                + "(SELECT COUNT(*) FROM det_protocolo_aplicaciones d WHERE d.id_protocolo = p.id_protocolo "
                + "AND d.es_induccion = 1) FROM cat_protocolos_nutricion p "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = p.idCultivo WHERE p.id_protocolo = ?")) {
            p.setInt(1, id);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? protocolo(rs) : null;
            }
        }
    }

    /** Eventos del protocolo por DDS, con cuántos insumos llevan. */
    public List<EventoProtocolo> eventos(int idProtocolo) throws SQLException {
        List<EventoProtocolo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT d.id_det_protocolo, d.id_protocolo, d.dias_despues_siembra, d.fase_fenologica, "
                + "d.descripcion_aplicacion, IFNULL(d.volumen_agua_ha,0), d.es_induccion, "
                + "(SELECT COUNT(*) FROM det_protocolo_insumos i WHERE i.id_det_protocolo = d.id_det_protocolo) "
                + "FROM det_protocolo_aplicaciones d WHERE d.id_protocolo = ? "
                + "ORDER BY d.dias_despues_siembra, d.id_det_protocolo")) {
            p.setInt(1, idProtocolo);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new EventoProtocolo(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getString(4),
                            rs.getString(5), rs.getInt(6), rs.getInt(7) == 1, rs.getInt(8)));
                }
            }
        }
        return l;
    }

    /** Insumos del evento por nombre; marca los repetidos (mismo insumo dos veces en el evento). */
    public List<InsumoProtocolo> insumos(int idEvento) throws SQLException {
        List<InsumoProtocolo> l = new ArrayList<>();
        Map<Integer, Integer> veces = new HashMap<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT d.id_det_insumo, d.id_det_protocolo, d.idInsumos, IFNULL(i.Nombre,'(insumo borrado)'), "
                + "IFNULL(i.Fabricante,''), IFNULL(u.Abreviatura,''), d.dosis_sugerida FROM det_protocolo_insumos d "
                + "LEFT JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "WHERE d.id_det_protocolo = ? ORDER BY i.Nombre, d.id_det_insumo")) {
            p.setInt(1, idEvento);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    veces.merge(rs.getInt(3), 1, Integer::sum);
                    l.add(new InsumoProtocolo(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getString(4),
                            rs.getString(5), rs.getString(6), rs.getDouble(7), false));
                }
            }
        }
        List<InsumoProtocolo> r = new ArrayList<>(l.size());
        for (InsumoProtocolo i : l) {
            r.add(veces.get(i.idInsumo()) > 1 ? new InsumoProtocolo(i.id(), i.idEvento(), i.idInsumo(), i.insumo(),
                    i.fabricante(), i.unidad(), i.dosis(), true) : i);
        }
        return r;
    }

    /** Zona de balance, fertilidad y análisis de suelo del protocolo, o null si no existe. */
    public Ajustes ajustes(int idProtocolo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT id_balance_ideal, fertilidad_suelo, id_analisis_suelo FROM cat_protocolos_nutricion "
                + "WHERE id_protocolo = ?")) {
            p.setInt(1, idProtocolo);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                int b = rs.getInt(1);
                Integer bal = rs.wasNull() ? null : b;
                String f = rs.getString(2);
                int a = rs.getInt(3);
                return new Ajustes(bal, f, rs.wasNull() ? null : a);
            }
        }
    }

    /** Zonas de balance de todos los cultivos, por región. */
    public List<Zona> zonas() throws SQLException {
        List<Zona> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT idBalanceNutrientes, idCultivo, IFNULL(Region,'') FROM balancenutrientes ORDER BY Region");
                ResultSet rs = p.executeQuery()) {
            while (rs.next()) {
                l.add(new Zona(rs.getInt(1), rs.getInt(2), rs.getString(3)));
            }
        }
        return l;
    }

    /** Análisis de suelo (ligados a lote o sueltos), del más reciente al más antiguo. */
    public List<AnalisisSuelo> analisisSuelo() throws SQLException {
        List<AnalisisSuelo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT a.id, a.fecha, IFNULL(l.NombreLote,'') FROM bio_analisis_suelo a "
                + "LEFT JOIN lotes l ON l.idLote = a.idLote ORDER BY a.fecha DESC, a.id DESC");
                ResultSet rs = p.executeQuery()) {
            while (rs.next()) {
                java.sql.Date f = rs.getDate(2);
                l.add(new AnalisisSuelo(rs.getInt(1), f == null ? null : f.toLocalDate(), rs.getString(3)));
            }
        }
        return l;
    }

    // ------------------------------------------------------------------ protocolo

    /** Revisa el protocolo sin tocar la base (el nombre repetido lo revisa {@link #guardar}). */
    public static void validar(Protocolo x) {
        String n = x.nombre().trim();
        if (n.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del protocolo.");
        }
        if (n.length() > MAX_NOMBRE) {
            throw new ErrorNegocio("El nombre admite hasta " + MAX_NOMBRE + " caracteres.");
        }
        if (x.descripcion().trim().length() > MAX_DESCRIPCION) {
            throw new ErrorNegocio("La descripción admite hasta " + MAX_DESCRIPCION + " caracteres.");
        }
        if (x.idCultivo() <= 0) {
            throw new ErrorNegocio("Elija el cultivo del protocolo.");
        }
        if (x.mesInicio() < 1 || x.mesInicio() > 12) {
            throw new ErrorNegocio("El mes de inicio de siembra debe estar entre 1 (enero) y 12 (diciembre); "
                    + "está en " + x.mesInicio() + ".");
        }
        if (x.mesFin() < 1 || x.mesFin() > 12) {
            throw new ErrorNegocio("El mes de fin de siembra debe estar entre 1 (enero) y 12 (diciembre); está en "
                    + x.mesFin() + ". (El periodo puede cruzar el año: de noviembre a febrero es 11 → 2.)");
        }
        if (x.densidad() <= 0) {
            throw new ErrorNegocio("Capture la densidad de siembra (plantas por hectárea).");
        }
        if (x.rendimiento() != null && (x.rendimiento() < 0 || x.rendimiento() > MAX_RENDIMIENTO
                || x.rendimiento().isNaN())) {
            throw new ErrorNegocio("El rendimiento objetivo no es válido.");
        }
    }

    /**
     * Da de alta ({@code id} = 0) o actualiza el protocolo (datos generales; no toca eventos ni ajustes).
     *
     * @return el id
     */
    public int guardar(Protocolo x) throws SQLException {
        validar(x);
        try (Connection c = conexiones.abrir()) {
            revisarNombre(c, x);
            String sql = x.id() <= 0
                    ? "INSERT INTO cat_protocolos_nutricion (nombre, descripcion, idCultivo, mes_siembra_inicio, "
                    + "mes_siembra_fin, densidad_siembra, rendimiento_objetivo, status) VALUES (?,?,?,?,?,?,?,?)"
                    : "UPDATE cat_protocolos_nutricion SET nombre=?, descripcion=?, idCultivo=?, mes_siembra_inicio=?, "
                    + "mes_siembra_fin=?, densidad_siembra=?, rendimiento_objetivo=?, status=? WHERE id_protocolo=?";
            try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                p.setString(1, x.nombre().trim());
                p.setString(2, x.descripcion().isBlank() ? null : x.descripcion().trim());
                p.setInt(3, x.idCultivo());
                p.setInt(4, x.mesInicio());
                p.setInt(5, x.mesFin());
                p.setInt(6, x.densidad());
                if (x.rendimiento() == null) {
                    p.setNull(7, Types.DECIMAL);
                } else {
                    p.setDouble(7, Math.round(x.rendimiento() * 100) / 100.0);
                }
                p.setInt(8, x.activo() ? 1 : 0);
                if (x.id() > 0) {
                    p.setInt(9, x.id());
                    if (p.executeUpdate() == 0) {
                        throw new ErrorNegocio("El protocolo " + x.id() + " ya no existe.");
                    }
                    cambios.registrar(TABLA, "UPDATE", x.id());
                    return x.id();
                }
                p.executeUpdate();
                try (ResultSet rs = p.getGeneratedKeys()) {
                    rs.next();
                    int id = rs.getInt(1);
                    cambios.registrar(TABLA, "INSERT", id);
                    return id;
                }
            }
        }
    }

    /** Nombre repetido en el mismo cultivo (sin contar el propio protocolo). */
    private static void revisarNombre(Connection c, Protocolo x) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT id_protocolo FROM cat_protocolos_nutricion "
                + "WHERE idCultivo = ? AND LOWER(TRIM(nombre)) = LOWER(?) AND id_protocolo <> ? LIMIT 1")) {
            p.setInt(1, x.idCultivo());
            p.setString(2, x.nombre().trim());
            p.setInt(3, x.id());
            try (ResultSet rs = p.executeQuery()) {
                if (rs.next()) {
                    throw new ErrorNegocio("Ya hay un protocolo «" + x.nombre().trim() + "» para el cultivo (folio "
                            + rs.getInt(1) + ").");
                }
            }
        }
    }

    // ------------------------------------------------------------------ crear desde programa

    /** Programas de nutrición de la empresa (los más nuevos primero), con cuántas aplicaciones tienen y sus fechas. */
    public List<DesdePrograma.Programa> programas(int idEmpresa) throws SQLException {
        List<DesdePrograma.Programa> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT p.idProgNut, p.NombrePrograma, IFNULL(p.idCultivo,0), cc.Nombre, p.Ciclo, p.Variedad, "
                + "IFNULL(p.Densidad,0), COUNT(a.idAplicaciones), MIN(a.Fecha), MAX(a.Fecha) FROM prognut p "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = p.idCultivo "
                + "LEFT JOIN aplicaciones a ON a.idPrograma = p.idProgNut WHERE p.idEmpresa = ? "
                + "GROUP BY p.idProgNut, p.NombrePrograma, p.idCultivo, cc.Nombre, p.Ciclo, p.Variedad, p.Densidad "
                + "ORDER BY p.idProgNut DESC")) {
            p.setInt(1, idEmpresa);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    java.sql.Date f1 = rs.getDate(9), f2 = rs.getDate(10);
                    l.add(new DesdePrograma.Programa(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getString(4),
                            rs.getString(5), rs.getString(6), rs.getInt(7), rs.getInt(8),
                            f1 == null ? null : f1.toLocalDate(), f2 == null ? null : f2.toLocalDate()));
                }
            }
        }
        return l;
    }

    private static DesdePrograma.Programa programa(Connection c, int idPrograma) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT p.idProgNut, p.NombrePrograma, IFNULL(p.idCultivo,0), "
                + "cc.Nombre, p.Ciclo, p.Variedad, IFNULL(p.Densidad,0) FROM prognut p "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = p.idCultivo WHERE p.idProgNut = ?")) {
            p.setInt(1, idPrograma);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) {
                    throw new ErrorNegocio("El programa " + idPrograma + " ya no existe.");
                }
                return new DesdePrograma.Programa(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getInt(7), 0, null, null);
            }
        }
    }

    private static List<DesdePrograma.Aplicacion> aplicaciones(Connection c, int idPrograma) throws SQLException {
        Map<Integer, List<DesdePrograma.Insumo>> ins = new HashMap<>();
        try (PreparedStatement p = c.prepareStatement("SELECT d.idAplicaciones, d.idInsumos, IFNULL(d.Dosis,0) "
                + "FROM aplicaciones_detalles d JOIN aplicaciones a ON a.idAplicaciones = d.idAplicaciones "
                + "WHERE a.idPrograma = ? ORDER BY d.idAplicaciones, d.idAplicaciones_Detalles")) {
            p.setInt(1, idPrograma);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    ins.computeIfAbsent(rs.getInt(1), k -> new ArrayList<>())
                            .add(new DesdePrograma.Insumo(rs.getInt(2), rs.getDouble(3)));
                }
            }
        }
        List<DesdePrograma.Aplicacion> l = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement("SELECT idAplicaciones, Descripcion, Fecha, IFNULL(VolAgua,0) "
                + "FROM aplicaciones WHERE idPrograma = ? AND Fecha IS NOT NULL ORDER BY Fecha, idAplicaciones")) {
            p.setInt(1, idPrograma);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt(1);
                    l.add(new DesdePrograma.Aplicacion(id, rs.getString(2), rs.getDate(3).toLocalDate(), rs.getInt(4),
                            ins.getOrDefault(id, List.of())));
                }
            }
        }
        return l;
    }

    /** El plan sin escribir nada (para avisar antes de crear). */
    public DesdePrograma.Plan planDesdePrograma(int idPrograma, java.time.LocalDate siembra) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return DesdePrograma.plan(aplicaciones(c, idPrograma), siembra);
        }
    }

    /**
     * Crea la plantilla {@code nombre} desde el programa: cultivo y densidad del programa, siembra todo el año (se
     * ajusta después en la ficha), un evento por aplicación y sus insumos (ver {@link DesdePrograma#plan}). Todo en
     * una transacción; cada alta se audita.
     */
    public DesdePrograma.Resultado crearDesdePrograma(int idPrograma, String nombre, java.time.LocalDate siembra)
            throws SQLException {
        try (Connection c = conexiones.abrir()) {
            DesdePrograma.Programa prog = programa(c, idPrograma);
            if (prog.idCultivo() <= 0) {
                throw new ErrorNegocio("El programa «" + prog.nombre().trim() + "» no tiene cultivo; asígnelo en el "
                        + "programa antes de crear la plantilla.");
            }
            if (prog.densidad() <= 0) {
                throw new ErrorNegocio("El programa «" + prog.nombre().trim() + "» no tiene densidad de siembra; "
                        + "captúrela en el programa antes de crear la plantilla.");
            }
            DesdePrograma.Plan plan = DesdePrograma.plan(aplicaciones(c, idPrograma), siembra);
            Protocolo x = new Protocolo(0, nombre, DesdePrograma.descripcion(prog, siembra), prog.idCultivo(), "", 1,
                    12, prog.densidad(), null, true, 0, false);
            validar(x);
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            int idProt;
            List<Integer> eventos = new ArrayList<>(), insumos = new ArrayList<>();
            try {
                revisarNombre(c, x);
                try (PreparedStatement p = c.prepareStatement("INSERT INTO cat_protocolos_nutricion (nombre, "
                        + "descripcion, idCultivo, mes_siembra_inicio, mes_siembra_fin, densidad_siembra, status) "
                        + "VALUES (?,?,?,?,?,?,1)", Statement.RETURN_GENERATED_KEYS)) {
                    p.setString(1, x.nombre().trim());
                    p.setString(2, x.descripcion());
                    p.setInt(3, x.idCultivo());
                    p.setInt(4, x.mesInicio());
                    p.setInt(5, x.mesFin());
                    p.setInt(6, x.densidad());
                    p.executeUpdate();
                    try (ResultSet rs = p.getGeneratedKeys()) {
                        rs.next();
                        idProt = rs.getInt(1);
                    }
                }
                try (PreparedStatement pe = c.prepareStatement("INSERT INTO det_protocolo_aplicaciones (id_protocolo, "
                        + "dias_despues_siembra, fase_fenologica, descripcion_aplicacion, volumen_agua_ha, es_induccion) "
                        + "VALUES (?,?,'',?,?,0)", Statement.RETURN_GENERATED_KEYS);
                        PreparedStatement pi = c.prepareStatement("INSERT INTO det_protocolo_insumos "
                                + "(id_det_protocolo, idInsumos, dosis_sugerida) VALUES (?,?,?)",
                                Statement.RETURN_GENERATED_KEYS)) {
                    for (DesdePrograma.Evento e : plan.eventos()) {
                        pe.setInt(1, idProt);
                        pe.setInt(2, e.dds());
                        pe.setString(3, e.descripcion());
                        pe.setInt(4, e.agua());
                        pe.executeUpdate();
                        int idEv;
                        try (ResultSet rs = pe.getGeneratedKeys()) {
                            rs.next();
                            idEv = rs.getInt(1);
                        }
                        eventos.add(idEv);
                        for (var i : e.insumos().entrySet()) {
                            pi.setInt(1, idEv);
                            pi.setInt(2, i.getKey());
                            pi.setDouble(3, i.getValue());
                            pi.executeUpdate();
                            try (ResultSet rs = pi.getGeneratedKeys()) {
                                rs.next();
                                insumos.add(rs.getInt(1));
                            }
                        }
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
            cambios.registrar(TABLA, "INSERT", idProt);
            for (int id : eventos) {
                cambios.registrar(TABLA_EVENTOS, "INSERT", id);
            }
            for (int id : insumos) {
                cambios.registrar(TABLA_INSUMOS, "INSERT", id);
            }
            return new DesdePrograma.Resultado(idProt, plan.eventos().size(), plan.insumos(), plan.sumados(),
                    plan.preSiembra());
        }
    }

    /** Cuántos programas de nutrición tomaron el protocolo como base (quedan sin base si se elimina). */
    public int programasConBase(int idProtocolo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT COUNT(*) FROM prognut WHERE id_protocolo_base = ?")) {
            p.setInt(1, idProtocolo);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Elimina el protocolo con sus eventos e insumos (cascada).
     *
     * @throws ErrorNegocio si lo usan lotes como plantilla del flujo de efectivo
     */
    public void eliminar(int idProtocolo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            try (PreparedStatement p = c.prepareStatement("SELECT COUNT(*) FROM lotes WHERE idProtocolo = ?")) {
                p.setInt(1, idProtocolo);
                try (ResultSet rs = p.executeQuery()) {
                    int n = rs.next() ? rs.getInt(1) : 0;
                    if (n > 0) {
                        throw new ErrorNegocio("No se puede eliminar el protocolo: lo usan " + n
                                + (n == 1 ? " lote" : " lotes") + " como plantilla del flujo de efectivo. Si ya no se "
                                + "usa, desactívelo (casilla «Activo»).");
                    }
                }
            }
            try (PreparedStatement p = c.prepareStatement("DELETE FROM cat_protocolos_nutricion WHERE id_protocolo = ?")) {
                p.setInt(1, idProtocolo);
                if (p.executeUpdate() > 0) {
                    cambios.registrar(TABLA, "DELETE", idProtocolo);
                }
            }
        }
    }

    /**
     * Guarda juntos la zona de balance, la fertilidad y el análisis de suelo (null = sin definir). La zona debe ser
     * del cultivo del protocolo.
     */
    public void guardarAjustes(int idProtocolo, Ajustes a) throws SQLException {
        if (a.fertilidad() != null && !FERTILIDADES.contains(a.fertilidad())) {
            throw new ErrorNegocio("Clase de fertilidad no válida: " + a.fertilidad() + ".");
        }
        try (Connection c = conexiones.abrir()) {
            if (a.idBalanceIdeal() != null && a.idBalanceIdeal() > 0) {
                try (PreparedStatement p = c.prepareStatement("SELECT 1 FROM balancenutrientes b "
                        + "JOIN cat_protocolos_nutricion x ON x.idCultivo = b.idCultivo "
                        + "WHERE b.idBalanceNutrientes = ? AND x.id_protocolo = ?")) {
                    p.setInt(1, a.idBalanceIdeal());
                    p.setInt(2, idProtocolo);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("La zona de balance elegida no es del cultivo del protocolo.");
                        }
                    }
                }
            }
            try (PreparedStatement p = c.prepareStatement("UPDATE cat_protocolos_nutricion SET id_balance_ideal = ?, "
                    + "fertilidad_suelo = ?, id_analisis_suelo = ? WHERE id_protocolo = ?")) {
                entero(p, 1, a.idBalanceIdeal());
                p.setString(2, a.fertilidad());
                entero(p, 3, a.idAnalisisSuelo());
                p.setInt(4, idProtocolo);
                if (p.executeUpdate() > 0) {
                    cambios.registrar(TABLA, "UPDATE", idProtocolo);
                }
            }
        }
    }

    /** Zona de balance ideal del protocolo (null = sin zona). */
    public void cambiarZona(int idProtocolo, Integer idBalance) throws SQLException {
        ajuste(idProtocolo, "id_balance_ideal", p -> entero(p, 1, idBalance));
    }

    /** Clase de fertilidad del suelo (null = no definida); el análisis de suelo, si hay, tiene prioridad. */
    public void cambiarFertilidad(int idProtocolo, String clase) throws SQLException {
        if (clase != null && !FERTILIDADES.contains(clase)) {
            throw new ErrorNegocio("Clase de fertilidad no válida: " + clase + ".");
        }
        ajuste(idProtocolo, "fertilidad_suelo", p -> p.setString(1, clase));
    }

    /** Análisis de suelo con que se calcula el aporte del suelo (null = ninguno). */
    public void cambiarAnalisisSuelo(int idProtocolo, Integer idAnalisis) throws SQLException {
        ajuste(idProtocolo, "id_analisis_suelo", p -> entero(p, 1, idAnalisis));
    }

    private interface Parametro {
        void poner(PreparedStatement p) throws SQLException;
    }

    private void ajuste(int idProtocolo, String columna, Parametro valor) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "UPDATE cat_protocolos_nutricion SET " + columna + " = ? WHERE id_protocolo = ?")) {
            valor.poner(p);
            p.setInt(2, idProtocolo);
            if (p.executeUpdate() > 0) {
                cambios.registrar(TABLA, "UPDATE", idProtocolo);
            }
        }
    }

    private static void entero(PreparedStatement p, int i, Integer v) throws SQLException {
        if (v == null || v <= 0) {
            p.setNull(i, Types.INTEGER);
        } else {
            p.setInt(i, v);
        }
    }

    // ------------------------------------------------------------------ eventos

    /** Revisa el evento sin tocar la base (la inducción contra el cultivo la revisa {@link #guardarEvento}). */
    public static void validarEvento(EventoProtocolo e) {
        if (e.idProtocolo() <= 0) {
            throw new ErrorNegocio("Elija el protocolo del evento.");
        }
        if (e.dds() < DDS_MIN || e.dds() > DDS_MAX) {
            throw new ErrorNegocio("Los días después de la siembra deben estar entre " + DDS_MIN + " y "
                    + String.format(Locale.US, "%,d", DDS_MAX) + " (negativos = antes de la siembra).");
        }
        if (e.descripcion().trim().isEmpty()) {
            throw new ErrorNegocio("Describa el evento (p. ej. «Fertilización foliar», «Inducción floral»).");
        }
        if (e.descripcion().trim().length() > MAX_DESC_EVENTO) {
            throw new ErrorNegocio("La descripción admite hasta " + MAX_DESC_EVENTO + " caracteres.");
        }
        if (e.fase().trim().length() > MAX_FASE) {
            throw new ErrorNegocio("La fase fenológica admite hasta " + MAX_FASE + " caracteres.");
        }
        if (e.aguaHa() < 0) {
            throw new ErrorNegocio("El volumen de agua no puede ser negativo.");
        }
    }

    /** ¿El grupo del cultivo del protocolo usa inducción floral? */
    public boolean usaInduccion(int idProtocolo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return usaInduccion(c, idProtocolo);
        }
    }

    private static boolean usaInduccion(Connection c, int idProtocolo) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT IFNULL(g.UsaInduccionFloral,0) FROM "
                + "cat_protocolos_nutricion x JOIN cat_cultivo cc ON cc.idCultivo = x.idCultivo "
                + "LEFT JOIN cat_grupo_cultivo g ON g.idGrupoCultivo = cc.idGrupoCultivo WHERE x.id_protocolo = ?")) {
            p.setInt(1, idProtocolo);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() && rs.getInt(1) == 1;
            }
        }
    }

    /**
     * Da de alta o actualiza el evento. Marcarlo como inducción desmarca las demás del protocolo (una sola), en la
     * misma transacción.
     *
     * @return el id del evento
     */
    public int guardarEvento(EventoProtocolo e) throws SQLException {
        validarEvento(e);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                if (e.induccion() && !usaInduccion(c, e.idProtocolo())) {
                    throw new ErrorNegocio("El cultivo del protocolo no usa inducción floral; desmarque «Inducción».");
                }
                List<Integer> desmarcados = new ArrayList<>();
                if (e.induccion()) {
                    try (PreparedStatement p = c.prepareStatement("SELECT id_det_protocolo FROM "
                            + "det_protocolo_aplicaciones WHERE id_protocolo = ? AND es_induccion = 1 "
                            + "AND id_det_protocolo <> ?")) {
                        p.setInt(1, e.idProtocolo());
                        p.setInt(2, e.id());
                        try (ResultSet rs = p.executeQuery()) {
                            while (rs.next()) {
                                desmarcados.add(rs.getInt(1));
                            }
                        }
                    }
                    try (PreparedStatement p = c.prepareStatement("UPDATE det_protocolo_aplicaciones SET es_induccion = 0 "
                            + "WHERE id_protocolo = ? AND id_det_protocolo <> ?")) {
                        p.setInt(1, e.idProtocolo());
                        p.setInt(2, e.id());
                        p.executeUpdate();
                    }
                }
                String sql = e.id() <= 0
                        ? "INSERT INTO det_protocolo_aplicaciones (id_protocolo, dias_despues_siembra, fase_fenologica, "
                        + "descripcion_aplicacion, volumen_agua_ha, es_induccion) VALUES (?,?,?,?,?,?)"
                        : "UPDATE det_protocolo_aplicaciones SET id_protocolo=?, dias_despues_siembra=?, "
                        + "fase_fenologica=?, descripcion_aplicacion=?, volumen_agua_ha=?, es_induccion=? "
                        + "WHERE id_det_protocolo=?";
                int id;
                try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    p.setInt(1, e.idProtocolo());
                    p.setInt(2, e.dds());
                    p.setString(3, e.fase().trim());
                    p.setString(4, e.descripcion().trim());
                    p.setInt(5, e.aguaHa());
                    p.setInt(6, e.induccion() ? 1 : 0);
                    if (e.id() > 0) {
                        p.setInt(7, e.id());
                        if (p.executeUpdate() == 0) {
                            throw new ErrorNegocio("El evento " + e.id() + " ya no existe.");
                        }
                        id = e.id();
                    } else {
                        p.executeUpdate();
                        try (ResultSet rs = p.getGeneratedKeys()) {
                            rs.next();
                            id = rs.getInt(1);
                        }
                    }
                }
                c.commit();
                for (int d : desmarcados) {
                    cambios.registrar(TABLA_EVENTOS, "UPDATE", d);
                }
                cambios.registrar(TABLA_EVENTOS, e.id() > 0 ? "UPDATE" : "INSERT", id);
                return id;
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /** Cambia solo la fase fenológica de un evento («Asignar etapas»). */
    public void cambiarFase(int idEvento, String fase) throws SQLException {
        String f = fase == null ? "" : fase.trim();
        if (f.length() > MAX_FASE) {
            f = f.substring(0, MAX_FASE);
        }
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "UPDATE det_protocolo_aplicaciones SET fase_fenologica = ? WHERE id_det_protocolo = ?")) {
            p.setString(1, f);
            p.setInt(2, idEvento);
            if (p.executeUpdate() > 0) {
                cambios.registrar(TABLA_EVENTOS, "UPDATE", idEvento);
            }
        }
    }

    /**
     * «Asignar etapas»: cambia la fase de varios eventos en una transacción (id del evento → fase). Solo escribe y
     * audita los que cambian.
     *
     * @return cuántos eventos cambiaron
     */
    public int cambiarFases(Map<Integer, String> fasePorEvento) throws SQLException {
        List<Integer> cambiados = new ArrayList<>();
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try (PreparedStatement p = c.prepareStatement("UPDATE det_protocolo_aplicaciones SET fase_fenologica = ? "
                    + "WHERE id_det_protocolo = ? AND NOT (IFNULL(fase_fenologica,'') <=> ?)")) {
                for (var e : fasePorEvento.entrySet()) {
                    String f = e.getValue() == null ? "" : e.getValue().trim();
                    if (f.length() > MAX_FASE) {
                        f = f.substring(0, MAX_FASE);
                    }
                    p.setString(1, f);
                    p.setInt(2, e.getKey());
                    p.setString(3, f);
                    if (p.executeUpdate() > 0) {
                        cambiados.add(e.getKey());
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
        }
        for (int id : cambiados) {
            cambios.registrar(TABLA_EVENTOS, "UPDATE", id);
        }
        return cambiados.size();
    }

    /** Elimina el evento con sus insumos (cascada). */
    public void eliminarEvento(int idEvento) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "DELETE FROM det_protocolo_aplicaciones WHERE id_det_protocolo = ?")) {
            p.setInt(1, idEvento);
            if (p.executeUpdate() > 0) {
                cambios.registrar(TABLA_EVENTOS, "DELETE", idEvento);
            }
        }
    }

    // ------------------------------------------------------------------ insumos

    /**
     * Agrega los insumos al evento con dosis 0 (por definir), saltando los que ya están.
     *
     * @return cuántos se agregaron (los demás ya estaban)
     */
    public int agregarInsumos(int idEvento, List<Integer> idsInsumo) throws SQLException {
        int n = 0;
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            List<Integer> nuevos = new ArrayList<>();
            try {
                try (PreparedStatement e = c.prepareStatement("SELECT 1 FROM det_protocolo_aplicaciones "
                        + "WHERE id_det_protocolo = ?")) {
                    e.setInt(1, idEvento);
                    try (ResultSet rs = e.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("El evento ya no existe.");
                        }
                    }
                }
                try (PreparedStatement ya = c.prepareStatement("SELECT 1 FROM det_protocolo_insumos "
                        + "WHERE id_det_protocolo = ? AND idInsumos = ?");
                        PreparedStatement ins = c.prepareStatement("INSERT INTO det_protocolo_insumos "
                                + "(id_det_protocolo, idInsumos, dosis_sugerida) VALUES (?,?,0)",
                                Statement.RETURN_GENERATED_KEYS)) {
                    for (int idInsumo : idsInsumo) {
                        ya.setInt(1, idEvento);
                        ya.setInt(2, idInsumo);
                        try (ResultSet rs = ya.executeQuery()) {
                            if (rs.next()) {
                                continue;
                            }
                        }
                        ins.setInt(1, idEvento);
                        ins.setInt(2, idInsumo);
                        ins.executeUpdate();
                        try (ResultSet rs = ins.getGeneratedKeys()) {
                            rs.next();
                            nuevos.add(rs.getInt(1));
                        }
                        n++;
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
            for (int id : nuevos) {
                cambios.registrar(TABLA_INSUMOS, "INSERT", id);
            }
        }
        return n;
    }

    /** Cambia la dosis sugerida (por hectárea) de un insumo del evento. */
    public void cambiarDosis(int idDetInsumo, double dosis) throws SQLException {
        if (Double.isNaN(dosis) || dosis < 0) {
            throw new ErrorNegocio("La dosis no puede ser negativa.");
        }
        if (dosis > MAX_DOSIS) {
            throw new ErrorNegocio("La dosis admite hasta " + String.format(Locale.US, "%,.0f", MAX_DOSIS) + ".");
        }
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "UPDATE det_protocolo_insumos SET dosis_sugerida = ? WHERE id_det_insumo = ?")) {
            p.setDouble(1, Math.round(dosis * 10000) / 10000.0);
            p.setInt(2, idDetInsumo);
            if (p.executeUpdate() == 0) {
                throw new ErrorNegocio("El insumo ya no está en el evento.");
            }
            cambios.registrar(TABLA_INSUMOS, "UPDATE", idDetInsumo);
        }
    }

    /** Quita un insumo del evento. */
    public void quitarInsumo(int idDetInsumo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "DELETE FROM det_protocolo_insumos WHERE id_det_insumo = ?")) {
            p.setInt(1, idDetInsumo);
            if (p.executeUpdate() > 0) {
                cambios.registrar(TABLA_INSUMOS, "DELETE", idDetInsumo);
            }
        }
    }
}
