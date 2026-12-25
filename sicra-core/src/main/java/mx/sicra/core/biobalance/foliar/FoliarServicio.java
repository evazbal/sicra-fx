package mx.sicra.core.biobalance.foliar;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Análisis foliar ({@code bio_analisis_foliar}) y lecturas de extracto de peciolo ({@code bio_ecp}). Fuente única para
 * la pantalla JavaFX y la Swing de respaldo. Reglas: lote y fecha obligatorios, fecha no futura, macros 0-100 %, micros
 * dentro de su columna, fuente de referencia obligatoria y del cultivo del lote (sin caer a la de Piña), ciclo = el
 * del lote; no se elimina un análisis con interpretaciones de IA guardadas. El ECP solo en cultivos del grupo
 * hortalizas/cucurbitáceas. Cada cambio se audita.
 */
public class FoliarServicio {

    public static final String TABLA = "bio_analisis_foliar", TABLA_ECP = "bio_ecp";

    /** Sugerencias del combo de etapa (se puede escribir otra). */
    public static final List<String> ETAPAS = List.of("Crecimiento Vegetativo", "Inducción Floral",
            "Floración / Antesis", "Desarrollo de Fruto", "Maduración / Cosecha");

    /** Patrón (sin acento, a prueba de codificación) del grupo de cultivos donde aplica el ECP. */
    static final String GRUPO_ECP_LIKE = "Hortalizas y cucurbit%";

    public static final int MAX_ETAPA = 100, MAX_IDENTIFICACION = 150, MAX_METODO = 40, MAX_OBS_ECP = 300;
    public static final double MAX_ECP = 99_999_999.99;

    /** Un renglón de la lista. */
    public record Resumen(int id, LocalDate fecha, int idLote, String lote, String ciclo, String cultivo,
            String identificacion, String etapa, double n, double p, double k) {
    }

    /** Un lote en su ciclo. */
    public record LoteCiclo(int idLote, int idCiclo, String lote, String ciclo, int idCultivo, String cultivo,
            boolean activo, boolean aplicaEcp) {

        public String etiqueta() {
            return lote + " (" + ciclo + ")" + (activo ? "" : " — inactivo");
        }

        @Override
        public String toString() {
            return etiqueta();
        }
    }

    /** Fuente de referencia foliar (DOP) de un cultivo. */
    public record Fuente(int id, String nombre) {

        @Override
        public String toString() {
            return nombre;
        }
    }

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public FoliarServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public FoliarServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ------------------------------------------------------------------ lecturas

    /** Los análisis de la empresa (0 = todos), del más reciente al más antiguo. */
    public List<Resumen> listar(int idEmpresa) throws SQLException {
        String sql = "SELECT f.id, f.fecha, f.id_lote, IFNULL(l.NombreLote,''), IFNULL(c.NombreCiclo,''), "
                + "IFNULL(cc.Nombre,''), IFNULL(f.identificacion_muestra,''), IFNULL(f.etapa_fenologica,''), "
                + "IFNULL(f.n_porc,0), IFNULL(f.p_porc,0), IFNULL(f.k_porc,0) "
                + "FROM bio_analisis_foliar f JOIN lotes l ON l.idLote = f.id_lote "
                + "JOIN predios p ON p.idPredio = l.idPredio LEFT JOIN ciclos c ON c.idCiclos = f.id_ciclo "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = l.idCultivo "
                + (idEmpresa > 0 ? "WHERE p.idEmpresa = ? " : "") + "ORDER BY f.fecha DESC, f.id DESC";
        List<Resumen> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql)) {
            if (idEmpresa > 0) {
                p.setInt(1, idEmpresa);
            }
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    Date f = rs.getDate(2);
                    l.add(new Resumen(rs.getInt(1), f == null ? null : f.toLocalDate(), rs.getInt(3), rs.getString(4),
                            rs.getString(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getDouble(9),
                            rs.getDouble(10), rs.getDouble(11)));
                }
            }
        }
        return l;
    }

    /** Lotes (con su ciclo) de la empresa, activos e inactivos, por lote y ciclo. */
    public List<LoteCiclo> lotes(int idEmpresa) throws SQLException {
        List<LoteCiclo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT l.idLote, l.idCiclo, l.NombreLote, c.NombreCiclo, IFNULL(l.idCultivo,0), IFNULL(cc.Nombre,''), "
                + "IFNULL(l.StatusActivo,0), IFNULL(g.Nombre LIKE ?, 0) FROM lotes l "
                + "JOIN predios p ON p.idPredio = l.idPredio JOIN ciclos c ON c.idCiclos = l.idCiclo "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = l.idCultivo "
                + "LEFT JOIN cat_grupo_cultivo g ON g.idGrupoCultivo = cc.idGrupoCultivo "
                + "WHERE p.idEmpresa = ? ORDER BY l.NombreLote, c.NombreCiclo")) {
            p.setString(1, GRUPO_ECP_LIKE);
            p.setInt(2, idEmpresa);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new LoteCiclo(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getInt(5),
                            rs.getString(6), rs.getInt(7) == 1, rs.getInt(8) == 1));
                }
            }
        }
        return l;
    }

    /** Fuentes de referencia foliar del cultivo, en su orden. */
    public List<Fuente> fuentes(int idCultivo) throws SQLException {
        List<Fuente> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT id, nombre FROM bio_referencia_foliar_fuente WHERE idCultivo = ? ORDER BY id")) {
            p.setInt(1, idCultivo);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new Fuente(rs.getInt(1), rs.getString(2)));
                }
            }
        }
        return l;
    }

    /** El análisis completo, o null si ya no existe. */
    public AnalisisFoliar leer(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
                PreparedStatement p = c.prepareStatement("SELECT * FROM bio_analisis_foliar WHERE id = ?")) {
            p.setInt(1, id);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Map<CampoFoliar, Double> v = new EnumMap<>(CampoFoliar.class);
                for (CampoFoliar cf : CampoFoliar.values()) {
                    v.put(cf, rs.getDouble(cf.columna()));
                }
                Date f = rs.getDate("fecha");
                return new AnalisisFoliar(rs.getInt("id"), rs.getInt("id_lote"), rs.getInt("id_ciclo"),
                        f == null ? null : f.toLocalDate(), rs.getString("etapa_fenologica"),
                        rs.getInt("id_fuente_referencia"), rs.getString("identificacion_muestra"),
                        rs.getString("observaciones"), v);
            }
        }
    }

    // ------------------------------------------------------------------ análisis

    /** Revisa el análisis sin tocar la base (la fuente contra el cultivo la revisa {@link #guardar}). */
    public static void validar(AnalisisFoliar a, LocalDate hoy) {
        if (a.idLote() <= 0) {
            throw new ErrorNegocio("Elija el lote al que corresponde el análisis.");
        }
        if (a.fecha() == null) {
            throw new ErrorNegocio("Capture la fecha del muestreo.");
        }
        if (a.fecha().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha del muestreo no puede ser futura.");
        }
        if (a.idFuente() <= 0) {
            throw new ErrorNegocio("Elija la fuente de referencia con la que se diagnostica el análisis.");
        }
        if (a.etapa().trim().length() > MAX_ETAPA) {
            throw new ErrorNegocio("La etapa fenológica admite hasta " + MAX_ETAPA + " caracteres.");
        }
        if (a.identificacion().trim().length() > MAX_IDENTIFICACION) {
            throw new ErrorNegocio("La identificación de la muestra admite hasta " + MAX_IDENTIFICACION
                    + " caracteres.");
        }
        for (CampoFoliar c : CampoFoliar.values()) {
            double v = a.valor(c);
            if (Double.isNaN(v) || Double.isInfinite(v) || v < 0) {
                throw new ErrorNegocio(c.etiqueta() + " no puede ser negativo.");
            }
            if (v > c.maximo() + 0.004) {
                throw new ErrorNegocio(c.etiqueta() + " (" + c.unidad() + ") admite hasta "
                        + String.format(Locale.US, "%,.2f", c.maximo()) + ".");
            }
        }
    }

    /**
     * Da de alta ({@code id} = 0) o actualiza el análisis, con el ciclo del lote.
     *
     * @return el análisis guardado (con id y ciclo)
     */
    public AnalisisFoliar guardar(AnalisisFoliar a) throws SQLException {
        validar(a, LocalDate.now());
        try (Connection c = conexiones.abrir()) {
            int ciclo, cultivo;
            try (PreparedStatement p = c.prepareStatement("SELECT idCiclo, IFNULL(idCultivo,0) FROM lotes "
                    + "WHERE idLote = ?")) {
                p.setInt(1, a.idLote());
                try (ResultSet rs = p.executeQuery()) {
                    if (!rs.next()) {
                        throw new ErrorNegocio("El lote del análisis ya no existe.");
                    }
                    ciclo = rs.getInt(1);
                    cultivo = rs.getInt(2);
                }
            }
            try (PreparedStatement p = c.prepareStatement("SELECT idCultivo FROM bio_referencia_foliar_fuente "
                    + "WHERE id = ?")) {
                p.setInt(1, a.idFuente());
                try (ResultSet rs = p.executeQuery()) {
                    if (!rs.next()) {
                        throw new ErrorNegocio("La fuente de referencia elegida ya no existe.");
                    }
                    if (rs.getInt(1) != cultivo) {
                        throw new ErrorNegocio("La fuente de referencia elegida es de otro cultivo; elija una del "
                                + "cultivo del lote (o configúrela en Referencias).");
                    }
                }
            }
            StringBuilder cols = new StringBuilder("fecha, id_lote, id_ciclo, etapa_fenologica, observaciones, "
                    + "id_fuente_referencia, identificacion_muestra");
            for (CampoFoliar cf : CampoFoliar.values()) {
                cols.append(", ").append(cf.columna());
            }
            int n = CampoFoliar.values().length + 7;
            String sql = a.id() <= 0
                    ? "INSERT INTO bio_analisis_foliar (" + cols + ") VALUES (" + "?,".repeat(n - 1) + "?)"
                    : "UPDATE bio_analisis_foliar SET " + cols.toString().replace(", ", "=?, ") + "=? WHERE id = ?";
            try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                int i = 1;
                p.setDate(i++, Date.valueOf(a.fecha()));
                p.setInt(i++, a.idLote());
                p.setInt(i++, ciclo);
                p.setString(i++, a.etapa().trim());
                p.setString(i++, a.observaciones().trim());
                p.setInt(i++, a.idFuente());
                p.setString(i++, a.identificacion().trim());
                for (CampoFoliar cf : CampoFoliar.values()) {
                    p.setDouble(i++, Math.round(a.valor(cf) * 100) / 100.0);
                }
                int id = a.id();
                if (id > 0) {
                    p.setInt(i, id);
                    if (p.executeUpdate() == 0) {
                        throw new ErrorNegocio("El análisis " + id + " ya no existe (¿lo eliminó otra persona?).");
                    }
                    cambios.registrar(TABLA, "UPDATE", id);
                } else {
                    p.executeUpdate();
                    try (ResultSet rs = p.getGeneratedKeys()) {
                        rs.next();
                        id = rs.getInt(1);
                    }
                    cambios.registrar(TABLA, "INSERT", id);
                }
                return a.conIds(id, ciclo);
            }
        }
    }

    /**
     * Elimina el análisis.
     *
     * @throws ErrorNegocio si tiene interpretaciones de IA guardadas
     */
    public void eliminar(int id) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            try (PreparedStatement p = c.prepareStatement("SELECT COUNT(*) FROM bio_interpretacion_ia "
                    + "WHERE id_analisis_foliar = ?")) {
                p.setInt(1, id);
                try (ResultSet rs = p.executeQuery()) {
                    int n = rs.next() ? rs.getInt(1) : 0;
                    if (n > 0) {
                        throw new ErrorNegocio("No se puede eliminar el análisis " + id + ": tiene " + n
                                + (n == 1 ? " interpretación de IA guardada." : " interpretaciones de IA guardadas."));
                    }
                }
            }
            try (PreparedStatement p = c.prepareStatement("DELETE FROM bio_analisis_foliar WHERE id = ?")) {
                p.setInt(1, id);
                if (p.executeUpdate() > 0) {
                    cambios.registrar(TABLA, "DELETE", id);
                }
            }
        }
    }

    // ------------------------------------------------------------------ ECP

    /** Las lecturas de ECP del lote en el ciclo, por fecha, con su edad en DDS. */
    public List<LecturaEcp> lecturasEcp(int idLote, int idCiclo) throws SQLException {
        List<LecturaEcp> l = new ArrayList<>();
        try (Connection c = conexiones.abrir()) {
            LocalDate siembra = siembra(c, idLote);
            try (PreparedStatement p = c.prepareStatement("SELECT id, fecha, no3_n, k, ca, p, na, metodo, "
                    + "observaciones FROM bio_ecp WHERE id_lote = ? AND id_ciclo = ? ORDER BY fecha, id")) {
                p.setInt(1, idLote);
                p.setInt(2, idCiclo);
                try (ResultSet rs = p.executeQuery()) {
                    while (rs.next()) {
                        Date f = rs.getDate(2);
                        LocalDate fecha = f == null ? null : f.toLocalDate();
                        l.add(new LecturaEcp(rs.getInt(1), idLote, idCiclo, fecha, dds(siembra, fecha),
                                num(rs, 3), num(rs, 4), num(rs, 5), num(rs, 6), num(rs, 7), rs.getString(8),
                                rs.getString(9)));
                    }
                }
            }
        }
        return l;
    }

    /** Días desde la siembra (null sin siembra o sin fecha). */
    public static Integer dds(LocalDate siembra, LocalDate fecha) {
        return siembra == null || fecha == null ? null : (int) ChronoUnit.DAYS.between(siembra, fecha);
    }

    /** Siembra más temprana de las melgas del lote, o null. */
    static LocalDate siembra(Connection c, int idLote) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT MIN(fechaSiembra) FROM melgas WHERE idLote = ?")) {
            p.setInt(1, idLote);
            try (ResultSet rs = p.executeQuery()) {
                Date d = rs.next() ? rs.getDate(1) : null;
                return d == null ? null : d.toLocalDate();
            }
        }
    }

    private static Double num(ResultSet rs, int col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }

    /** Revisa una lectura de ECP sin tocar la base. */
    public static void validarEcp(LecturaEcp e, LocalDate hoy) {
        if (e.idLote() <= 0) {
            throw new ErrorNegocio("Elija el lote de la lectura.");
        }
        if (e.fecha() == null) {
            throw new ErrorNegocio("Indique la fecha de la lectura.");
        }
        if (e.fecha().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha de la lectura no puede ser futura.");
        }
        Double[] vs = {e.no3n(), e.k(), e.ca(), e.p(), e.na()};
        String[] nom = {"N-NO₃", "K", "Ca", "P", "Na"};
        boolean alguno = false;
        for (int i = 0; i < vs.length; i++) {
            if (vs[i] == null) {
                continue;
            }
            alguno = true;
            if (vs[i] < 0 || vs[i].isNaN()) {
                throw new ErrorNegocio(nom[i] + " no puede ser negativo.");
            }
            if (vs[i] > MAX_ECP) {
                throw new ErrorNegocio(nom[i] + " fuera de rango.");
            }
        }
        if (!alguno) {
            throw new ErrorNegocio("Capture al menos un analito de la lectura (N-NO₃, K, Ca, P o Na).");
        }
        if (e.metodo().trim().length() > MAX_METODO) {
            throw new ErrorNegocio("El método admite hasta " + MAX_METODO + " caracteres.");
        }
        if (e.observaciones().trim().length() > MAX_OBS_ECP) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBS_ECP + " caracteres.");
        }
    }

    /**
     * Registra una lectura de ECP en el lote (con el ciclo del lote).
     *
     * @return el id de la lectura
     * @throws ErrorNegocio si no pasa {@link #validarEcp} o el cultivo del lote no es del grupo del ECP
     */
    public int agregarEcp(LecturaEcp e) throws SQLException {
        validarEcp(e, LocalDate.now());
        try (Connection c = conexiones.abrir()) {
            int ciclo;
            try (PreparedStatement p = c.prepareStatement("SELECT l.idCiclo, IFNULL(g.Nombre LIKE ?, 0) FROM lotes l "
                    + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = l.idCultivo "
                    + "LEFT JOIN cat_grupo_cultivo g ON g.idGrupoCultivo = cc.idGrupoCultivo WHERE l.idLote = ?")) {
                p.setString(1, GRUPO_ECP_LIKE);
                p.setInt(2, e.idLote());
                try (ResultSet rs = p.executeQuery()) {
                    if (!rs.next()) {
                        throw new ErrorNegocio("El lote ya no existe.");
                    }
                    if (rs.getInt(2) != 1) {
                        throw new ErrorNegocio("El extracto de peciolo aplica solo a hortalizas y cucurbitáceas.");
                    }
                    ciclo = rs.getInt(1);
                }
            }
            try (PreparedStatement p = c.prepareStatement("INSERT INTO bio_ecp (id_lote, id_ciclo, fecha, no3_n, k, "
                    + "ca, p, na, metodo, observaciones) VALUES (?,?,?,?,?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                p.setInt(1, e.idLote());
                p.setInt(2, ciclo);
                p.setDate(3, Date.valueOf(e.fecha()));
                Double[] vs = {e.no3n(), e.k(), e.ca(), e.p(), e.na()};
                for (int i = 0; i < vs.length; i++) {
                    if (vs[i] == null) {
                        p.setNull(4 + i, Types.DECIMAL);
                    } else {
                        p.setDouble(4 + i, Math.round(vs[i] * 100) / 100.0);
                    }
                }
                p.setString(9, e.metodo().trim());
                p.setString(10, e.observaciones().trim());
                p.executeUpdate();
                int id;
                try (ResultSet rs = p.getGeneratedKeys()) {
                    rs.next();
                    id = rs.getInt(1);
                }
                cambios.registrar(TABLA_ECP, "INSERT", id);
                return id;
            }
        }
    }

    /** Elimina una lectura de ECP. */
    public void eliminarEcp(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
                PreparedStatement p = c.prepareStatement("DELETE FROM bio_ecp WHERE id = ?")) {
            p.setInt(1, id);
            if (p.executeUpdate() > 0) {
                cambios.registrar(TABLA_ECP, "DELETE", id);
            }
        }
    }
}
