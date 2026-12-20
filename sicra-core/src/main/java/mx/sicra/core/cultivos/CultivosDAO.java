package mx.sicra.core.cultivos;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * {@link CultivosRepositorio} sobre MySQL. Los usos se buscan en TODAS las tablas con columna {@code idCultivo}
 * (information_schema): una tabla nueva que lo use queda cubierta sin tocar este código.
 */
public class CultivosDAO implements CultivosRepositorio {

    private static final String SELECT = "SELECT c.idCultivo, c.Nombre, c.NombreCientifico, c.idGrupoCultivo, "
            + "c.RequiereTipoPlanta, c.Activo, r.ce_foliar_optima_min, r.ce_foliar_optima_max, r.ce_foliar_maxima, "
            + "r.ce_optima_min, r.ce_optima_max, r.ce_maxima, r.mitigantes, r.notas, r.via_aplicacion, "
            + "r.concentracion_aplicacion "
            + "FROM cat_cultivo c LEFT JOIN cultivo_ce_referencia r ON r.idCultivo = c.idCultivo ";

    /** Tablas propias del cultivo: no cuentan como «uso». */
    private static final String PROPIAS = "'cat_cultivo','cultivo_ce_referencia'";
    private static final Pattern NOMBRE_SEGURO = Pattern.compile("[A-Za-z0-9_]+");

    /** Cómo se dice cada tabla al explicar por qué no se puede eliminar: {singular, plural}. */
    static final Map<String, String[]> DESCRIPCION = Map.ofEntries(
            Map.entry("lotes", new String[]{"lote", "lotes"}),
            Map.entry("variedades", new String[]{"variedad", "variedades"}),
            Map.entry("tipoplanta", new String[]{"tipo de planta", "tipos de planta"}),
            Map.entry("prognut", new String[]{"aplicación de programa nutricional", "aplicaciones de programas nutricionales"}),
            Map.entry("cat_protocolos_nutricion", new String[]{"protocolo nutricional", "protocolos nutricionales"}),
            Map.entry("balancenutrientes", new String[]{"balance nutrimental", "balances nutrimentales"}),
            Map.entry("bio_referencia_demanda_fuente", new String[]{"referencia de demanda", "referencias de demanda"}),
            Map.entry("bio_referencia_foliar_fuente", new String[]{"referencia foliar", "referencias foliares"}),
            Map.entry("bio_referencia_suelo_macro", new String[]{"referencia de suelo", "referencias de suelo"}),
            Map.entry("cultivo_unidad_cosecha", new String[]{"unidad de cosecha", "unidades de cosecha"}),
            Map.entry("fito_ficha", new String[]{"ficha fitosanitaria", "fichas fitosanitarias"}),
            Map.entry("flujo_escenario", new String[]{"escenario de flujo de efectivo", "escenarios de flujo de efectivo"}),
            Map.entry("flujo_escenario_protocolo", new String[]{"protocolo de escenario de flujo", "protocolos de escenarios de flujo"}),
            Map.entry("flujo_siembra_planeada", new String[]{"siembra planeada", "siembras planeadas"}));

    private final ProveedorConexion conexiones;

    public CultivosDAO() {
        this(ProveedorConexion.POOL);
    }

    public CultivosDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<GrupoCultivo> grupos() throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return gruposCon(c);
        }
    }

    @Override
    public List<FichaCultivo> listar() throws SQLException {
        return consultar("ORDER BY c.Nombre, c.idCultivo");
    }

    @Override
    public Optional<FichaCultivo> buscar(int id) throws SQLException {
        return consultar("WHERE c.idCultivo = ?", id).stream().findFirst();
    }

    @Override
    public Optional<FichaCultivo> buscarPorNombre(String nombre) throws SQLException {
        return consultar("WHERE UPPER(TRIM(c.Nombre)) = UPPER(TRIM(?)) ORDER BY c.idCultivo", nombre).stream().findFirst();
    }

    private List<FichaCultivo> consultar(String resto, Object... params) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            Map<Integer, GrupoCultivo> grupos = new HashMap<>();
            for (GrupoCultivo g : gruposCon(c)) {
                grupos.put(g.id(), g);
            }
            Map<Integer, List<UsoCultivo>> usos = usos(c);
            List<FichaCultivo> l = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(SELECT + resto)) {
                for (int i = 0; i < params.length; i++) {
                    ps.setObject(i + 1, params[i]);
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ReferenciaCE ce = new ReferenciaCE(rs.getBigDecimal(7), rs.getBigDecimal(8),
                                rs.getBigDecimal(9), rs.getBigDecimal(10), rs.getBigDecimal(11), rs.getBigDecimal(12),
                                rs.getString(13), rs.getString(14), rs.getString(15), rs.getString(16));
                        int id = rs.getInt(1);
                        int idGrupo = rs.getInt(4);
                        DatosCultivo d = new DatosCultivo(rs.getString(2), rs.getString(3), idGrupo,
                                rs.getInt(5) == 1, ce.vacia() ? ReferenciaCE.VACIA : ce);
                        GrupoCultivo g = grupos.getOrDefault(idGrupo,
                                new GrupoCultivo(idGrupo, "?", "(grupo " + idGrupo + ")", false, false, true, true));
                        l.add(new FichaCultivo(id, d, g, rs.getInt(6) == 1, usos.getOrDefault(id, List.of())));
                    }
                }
            }
            return l;
        }
    }

    private List<GrupoCultivo> gruposCon(Connection c) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT idGrupoCultivo, Clave, Nombre, UsaInduccionFloral, "
                + "EsPerenne, SeSubdivideEnMelgas, Activo FROM cat_grupo_cultivo ORDER BY idGrupoCultivo");
             ResultSet rs = ps.executeQuery()) {
            List<GrupoCultivo> l = new ArrayList<>();
            while (rs.next()) {
                l.add(new GrupoCultivo(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4) == 1,
                        rs.getInt(5) == 1, rs.getInt(6) == 1, rs.getInt(7) == 1));
            }
            return l;
        }
    }

    /** idCultivo → usos, de todas las tablas base con columna idCultivo (salvo las propias). */
    private Map<Integer, List<UsoCultivo>> usos(Connection c) throws SQLException {
        List<String[]> tablas = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT col.TABLE_NAME, col.COLUMN_NAME "
                + "FROM information_schema.COLUMNS col JOIN information_schema.TABLES t "
                + "  ON t.TABLE_SCHEMA = col.TABLE_SCHEMA AND t.TABLE_NAME = col.TABLE_NAME "
                + "WHERE col.TABLE_SCHEMA = DATABASE() AND LOWER(col.COLUMN_NAME) = 'idcultivo' "
                + "  AND t.TABLE_TYPE = 'BASE TABLE' AND LOWER(col.TABLE_NAME) NOT IN (" + PROPIAS + ") "
                + "ORDER BY col.TABLE_NAME");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String t = rs.getString(1), col = rs.getString(2);
                if (NOMBRE_SEGURO.matcher(t).matches() && NOMBRE_SEGURO.matcher(col).matches()) {
                    tablas.add(new String[]{t, col});
                }
            }
        }
        Map<Integer, List<UsoCultivo>> usos = new HashMap<>();
        if (tablas.isEmpty()) {
            return usos;
        }
        StringBuilder sql = new StringBuilder();
        for (String[] t : tablas) {
            if (sql.length() > 0) {
                sql.append(" UNION ALL ");
            }
            sql.append("SELECT '").append(t[0]).append("', `").append(t[1]).append("`, COUNT(*) FROM `")
                    .append(t[0]).append("` WHERE `").append(t[1]).append("` IS NOT NULL GROUP BY `").append(t[1]).append('`');
        }
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql.toString())) {
            while (rs.next()) {
                String t = rs.getString(1);
                String[] d = DESCRIPCION.getOrDefault(t.toLowerCase(), new String[]{"registro de " + t, "registros de " + t});
                usos.computeIfAbsent(rs.getInt(2), k -> new ArrayList<>()).add(new UsoCultivo(t, d[0], d[1], rs.getInt(3)));
            }
        }
        // Primero lo que más pesa para el usuario (lotes, variedades…), luego el resto por nombre.
        List<String> prioridad = List.of("lotes", "variedades", "tipoplanta", "prognut", "cat_protocolos_nutricion");
        usos.values().forEach(l -> l.sort((a, b) -> {
            int pa = prioridad.indexOf(a.tabla()), pb = prioridad.indexOf(b.tabla());
            pa = pa < 0 ? 99 : pa;
            pb = pb < 0 ? 99 : pb;
            return pa != pb ? Integer.compare(pa, pb) : a.plural().compareTo(b.plural());
        }));
        return usos;
    }

    @Override
    public int insertar(DatosCultivo d) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int id;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO cat_cultivo (idGrupoCultivo, Nombre, "
                        + "NombreCientifico, RequiereTipoPlanta, Activo) VALUES (?, ?, ?, ?, 1)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, d.idGrupo());
                    ps.setString(2, d.nombre());
                    ps.setString(3, d.nombreCientifico());
                    ps.setInt(4, d.requiereTipoPlanta() ? 1 : 0);
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        k.next();
                        id = k.getInt(1);
                    }
                }
                guardarCE(c, id, d.ce());
                c.commit();
                return id;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    @Override
    public void actualizar(int id, DatosCultivo d) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("UPDATE cat_cultivo SET Nombre = ?, "
                        + "NombreCientifico = ?, RequiereTipoPlanta = ? WHERE idCultivo = ?")) {
                    ps.setString(1, d.nombre());
                    ps.setString(2, d.nombreCientifico());
                    ps.setInt(3, d.requiereTipoPlanta() ? 1 : 0);
                    ps.setInt(4, id);
                    ps.executeUpdate();
                }
                guardarCE(c, id, d.ce());
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /** Upsert de la referencia de CE; vacía = se borra la fila. */
    private static void guardarCE(Connection c, int id, ReferenciaCE ce) throws SQLException {
        if (ce == null || ce.vacia()) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM cultivo_ce_referencia WHERE idCultivo = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            return;
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO cultivo_ce_referencia (idCultivo, "
                + "ce_foliar_optima_min, ce_foliar_optima_max, ce_foliar_maxima, ce_optima_min, ce_optima_max, "
                + "ce_maxima, mitigantes, notas, via_aplicacion, concentracion_aplicacion) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) AS n "
                + "ON DUPLICATE KEY UPDATE ce_foliar_optima_min = n.ce_foliar_optima_min, "
                + "ce_foliar_optima_max = n.ce_foliar_optima_max, ce_foliar_maxima = n.ce_foliar_maxima, "
                + "ce_optima_min = n.ce_optima_min, ce_optima_max = n.ce_optima_max, ce_maxima = n.ce_maxima, "
                + "mitigantes = n.mitigantes, notas = n.notas, via_aplicacion = n.via_aplicacion, "
                + "concentracion_aplicacion = n.concentracion_aplicacion")) {
            ps.setInt(1, id);
            BigDecimal[] v = {ce.foliarMin(), ce.foliarMax(), ce.foliarMaxima(), ce.sueloMin(), ce.sueloMax(), ce.sueloMaxima()};
            for (int i = 0; i < v.length; i++) {
                if (v[i] == null) {
                    ps.setNull(i + 2, Types.DECIMAL);
                } else {
                    ps.setBigDecimal(i + 2, v[i]);
                }
            }
            ps.setString(8, ce.mitigantes());
            ps.setString(9, ce.notas());
            ps.setString(10, ce.via());
            ps.setString(11, ce.concentracion());
            ps.executeUpdate();
        }
    }

    @Override
    public void cambiarActivo(int id, boolean activo) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("UPDATE cat_cultivo SET Activo = ? WHERE idCultivo = ?")) {
            ps.setInt(1, activo ? 1 : 0);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    @Override
    public void borrar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("DELETE FROM cat_cultivo WHERE idCultivo = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }
}
