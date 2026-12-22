package mx.sicra.core.programas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.nutricion.CalculadoraAplicacion;
import mx.sicra.core.nutricion.Composicion;
import mx.sicra.core.nutricion.Elementos;
import mx.sicra.core.nutricion.RangosBalance;

/**
 * {@link ProgramasRepositorio} sobre MySQL: mismas consultas que {@code Procesos.ProgNutDAO} de Pineapple; la
 * composición se lee en {@code float} (así son las columnas) y los aportes del programa salen de la vista
 * {@code v_aporte_insumo_aplicado}.
 */
public class ProgramasDAO implements ProgramasRepositorio {

    /** Columnas de insumo + composición que lee {@link #renglon}. */
    private static final String COLS_INSUMO = "insumos.idInsumos, insumos.Nombre, insumos.Categoria, "
            + "insumos.estado_fisico, insumos.CE_1g_L, insumos.SolubilidadMax, insumos.pH_1_Porciento, "
            + "insumos.grado_proteccion, nutrientes.N, nutrientes.P, nutrientes.K, nutrientes.Ca, nutrientes.Mg, "
            + "nutrientes.S, nutrientes.Zn, nutrientes.B, nutrientes.Fe, nutrientes.Cu, nutrientes.Mn, nutrientes.Mo, "
            + "nutrientes.Co, nutrientes.Si, nutrientes.Humicos, nutrientes.Fulvicos, nutrientes.n_no3, "
            + "nutrientes.n_nh4, nutrientes.n_ureico, nutrientes.cl, nutrientes.na, nutrientes.hco3";

    private final ProveedorConexion conexiones;

    public ProgramasDAO() {
        this(ProveedorConexion.POOL);
    }

    public ProgramasDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<ProgramaListado> programas(int idEmpresa) throws SQLException {
        String sql = "SELECT p.idProgNut, p.NombrePrograma, COALESCE(p.idCultivo, 0), c.Nombre, p.Ciclo, "
                + "COALESCE(p.idBalanceNutrientes, 0), b.Region, p.Variedad, p.Destino, COALESCE(p.Densidad, 0) "
                + "FROM prognut p LEFT JOIN balancenutrientes b ON p.idBalanceNutrientes = b.idBalanceNutrientes "
                + "LEFT JOIN cat_cultivo c ON p.idCultivo = c.idCultivo "
                + "WHERE p.idEmpresa = ? ORDER BY c.Nombre, p.NombrePrograma, p.Ciclo";
        List<ProgramaListado> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new ProgramaListado(r.getInt(1), texto(r.getString(2)), r.getInt(3), texto(r.getString(4)),
                            texto(r.getString(5)), r.getInt(6), texto(r.getString(7)), texto(r.getString(8)),
                            texto(r.getString(9)), r.getInt(10)));
                }
            }
        }
        return l;
    }

    @Override
    public List<ZonaProduccion> zonas(int idCultivo) throws SQLException {
        String sql = "SELECT idBalanceNutrientes, Region, NitMin, NitMax, FosMin, FosMax, CalMin, CalMax, MagMin, "
                + "MagMax, AzuMin, AzuMax FROM balancenutrientes WHERE idCultivo = ? ORDER BY Region";
        List<ZonaProduccion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idCultivo);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new ZonaProduccion(r.getInt(1), texto(r.getString(2)), new RangosBalance(r.getFloat(3),
                            r.getFloat(4), r.getFloat(5), r.getFloat(6), r.getFloat(7), r.getFloat(8), r.getFloat(9),
                            r.getFloat(10), r.getFloat(11), r.getFloat(12))));
                }
            }
        }
        return l;
    }

    @Override
    public List<AplicacionListado> aplicaciones(int idPrograma) throws SQLException {
        String sql = "SELECT idAplicaciones, Descripcion, Fecha, COALESCE(idBalanceNutrientes, 0), "
                + "COALESCE(VolAgua, 0) FROM aplicaciones WHERE idPrograma = ? ORDER BY Fecha, idAplicaciones";
        List<AplicacionListado> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idPrograma);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Date f = r.getDate(3);
                    l.add(new AplicacionListado(r.getInt(1), texto(r.getString(2)), f == null ? null : f.toLocalDate(),
                            r.getInt(4), r.getInt(5)));
                }
            }
        }
        return l;
    }

    @Override
    public Optional<EncabezadoAplicacion> encabezado(int idAplicacion) throws SQLException {
        String sql = "SELECT idAplicaciones, COALESCE(idPrograma, 0), COALESCE(idBalanceNutrientes, 0), Descripcion, "
                + "Fecha, COALESCE(VolAgua, 0), COALESCE(Densidad, 0), objetivo_nutrimental, etapa_objetivo, "
                + "observaciones FROM aplicaciones WHERE idAplicaciones = ?";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idAplicacion);
            try (ResultSet r = ps.executeQuery()) {
                if (!r.next()) {
                    return Optional.empty();
                }
                Date f = r.getDate(5);
                return Optional.of(new EncabezadoAplicacion(r.getInt(1), r.getInt(2), r.getInt(3),
                        texto(r.getString(4)), f == null ? null : f.toLocalDate(), r.getInt(6), r.getInt(7),
                        r.getBoolean(8), r.getString(9), texto(r.getString(10))));
            }
        }
    }

    @Override
    public List<RenglonDiseno> diseno(int idAplicacion) throws SQLException {
        String sql = "SELECT " + COLS_INSUMO + ", aplicaciones_detalles.Dosis FROM insumos "
                + "INNER JOIN aplicaciones_detalles ON aplicaciones_detalles.idInsumos = insumos.idInsumos "
                + "LEFT JOIN nutrientes ON nutrientes.idInsumos = insumos.idInsumos "
                + "WHERE aplicaciones_detalles.idAplicaciones = ? ORDER BY insumos.OrdenMezcla, insumos.Nombre";
        List<RenglonDiseno> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idAplicacion);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(renglon(c, r, r.getFloat("Dosis")));
                }
            }
        }
        return l;
    }

    @Override
    public Optional<RenglonDiseno> insumoParaDiseno(int idInsumo) throws SQLException {
        String sql = "SELECT " + COLS_INSUMO + " FROM insumos "
                + "LEFT JOIN nutrientes ON nutrientes.idInsumos = insumos.idInsumos WHERE insumos.idInsumos = ?";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idInsumo);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? Optional.of(renglon(c, r, 0f)) : Optional.empty();
            }
        }
    }

    /** Un renglón del diseño, con la composición de cualquier categoría (aporta todo lo declarado). */
    private static RenglonDiseno renglon(Connection c, ResultSet r, float dosis) throws SQLException {
        String categoria = r.getString("Categoria");
        String estado = r.getString("estado_fisico");
        Composicion comp = new Composicion(r.getFloat("N"), r.getFloat("P"), r.getFloat("K"), r.getFloat("Ca"),
                r.getFloat("Mg"), r.getFloat("S"), r.getFloat("Zn"), r.getFloat("B"), r.getFloat("Fe"),
                r.getFloat("Cu"), r.getFloat("Mn"), r.getFloat("Mo"), r.getFloat("Co"), r.getFloat("Si"),
                r.getFloat("Humicos"), r.getFloat("Fulvicos"), r.getFloat("n_no3"), r.getFloat("n_nh4"),
                r.getFloat("n_ureico"), r.getFloat("cl"), r.getFloat("na"), r.getFloat("hco3"));
        int id = r.getInt("idInsumos");
        double[] ia = aportesIngredientesActivos(c, id);
        return new RenglonDiseno(id, texto(r.getString("Nombre")), categoria,
                "SOLIDO".equals(estado) ? "kg" : "LIQUIDO".equals(estado) ? "L" : null, dosis, 0f, comp,
                r.getInt("grado_proteccion"), r.getFloat("CE_1g_L"), r.getFloat("pH_1_Porciento"),
                r.getFloat("SolubilidadMax"), ia[0], ia[1], ia[2]);
    }

    /**
     * Húmicos, fúlvicos y silicio declarados como ingrediente activo, en fracción, con la misma aritmética DECIMAL que
     * la vista {@code v_aporte_insumo_aplicado}: concentración ÷ 100 (porcentaje), ÷ 1000 (g/L) o ÷ 1 000 000 (ppm) a 8
     * decimales, sumadas exactas y al final a double.
     */
    private static double[] aportesIngredientesActivos(Connection c, int idInsumo) throws SQLException {
        BigDecimal hum = BigDecimal.ZERO, ful = BigDecimal.ZERO, si = BigDecimal.ZERO;
        String sql = "SELECT iia.Concentracion, iia.Unidad, ca.aporta_a FROM insumo_ingrediente_activo iia "
                + "JOIN cat_ingrediente_activo ca ON ca.idIngredienteActivo = iia.idIngredienteActivo "
                + "WHERE iia.idInsumos = ? AND ca.aporta_a IS NOT NULL";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idInsumo);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    BigDecimal conc = r.getBigDecimal(1) == null ? BigDecimal.ZERO : r.getBigDecimal(1);
                    String u = r.getString(2);
                    long divisor = switch (u == null ? "" : u) {
                        case "porcentaje" -> 100;
                        case "g_L" -> 1000;
                        case "ppm" -> 1_000_000;
                        default -> 0;
                    };
                    BigDecimal frac = divisor == 0 ? BigDecimal.ZERO
                            : conc.divide(BigDecimal.valueOf(divisor), conc.scale() + 4, RoundingMode.HALF_UP);
                    switch (r.getString(3)) {
                        case "HUMICOS" -> hum = hum.add(frac);
                        case "FULVICOS" -> ful = ful.add(frac);
                        case "SILICIO" -> si = si.add(frac);
                        default -> {
                        }
                    }
                }
            }
        }
        return new double[]{hum.doubleValue(), ful.doubleValue(), si.doubleValue()};
    }

    @Override
    public Map<Integer, Float> ultimosPrecios() throws SQLException {
        // El último: por fecha y, si hay dos el mismo día, el último registrado (como la vista de V242).
        String sql = "SELECT idInsumos, precio FROM precioinsumos ORDER BY idInsumos, fecha DESC, "
                + "idPrecioInsumos DESC";
        Map<Integer, Float> m = new HashMap<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql);
                ResultSet r = ps.executeQuery()) {
            while (r.next()) {
                m.putIfAbsent(r.getInt(1), r.getFloat(2));
            }
        }
        return m;
    }

    @Override
    public List<CalculadoraAplicacion.AporteRenglon> aportesPrograma(int idPrograma) throws SQLException {
        // Vista única del aporte (V242): misma regla que el diseño de cada aplicación.
        String sql = "SELECT N, P, K, Ca, Mg, S, Zn, B, Fe, Cu, Mn, Mo, Co, Si, Humicos, Fulvicos, Costo "
                + "FROM v_aporte_insumo_aplicado WHERE idPrograma = ? ORDER BY idAplicaciones, Nombre";
        List<CalculadoraAplicacion.AporteRenglon> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idPrograma);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new CalculadoraAplicacion.AporteRenglon(new Elementos(r.getDouble(1), r.getDouble(2),
                            r.getDouble(3), r.getDouble(4), r.getDouble(5), r.getDouble(6), r.getDouble(7),
                            r.getDouble(8), r.getDouble(9), r.getDouble(10), r.getDouble(11), r.getDouble(12),
                            r.getDouble(13), r.getDouble(14), r.getDouble(15), r.getDouble(16)), r.getDouble(17)));
                }
            }
        }
        return l;
    }

    @Override
    public List<CalculadoraAplicacion.AporteFechado> aportesFechadosPrograma(int idPrograma) throws SQLException {
        String sql = "SELECT a.Fecha, V.N, V.P, V.K, V.Ca, V.Mg, V.S, V.Zn, V.B, V.Fe, V.Cu, V.Mn, V.Mo, V.Co, V.Si, "
                + "V.Humicos, V.Fulvicos, V.Costo FROM v_aporte_insumo_aplicado V "
                + "INNER JOIN aplicaciones a ON a.idAplicaciones = V.idAplicaciones "
                + "WHERE V.idPrograma = ? ORDER BY a.Fecha, V.idAplicaciones, V.Nombre";
        List<CalculadoraAplicacion.AporteFechado> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idPrograma);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new CalculadoraAplicacion.AporteFechado(r.getDate(1).toLocalDate(),
                            new CalculadoraAplicacion.AporteRenglon(new Elementos(r.getDouble(2), r.getDouble(3),
                                    r.getDouble(4), r.getDouble(5), r.getDouble(6), r.getDouble(7), r.getDouble(8),
                                    r.getDouble(9), r.getDouble(10), r.getDouble(11), r.getDouble(12),
                                    r.getDouble(13), r.getDouble(14), r.getDouble(15), r.getDouble(16),
                                    r.getDouble(17)), r.getDouble(18))));
                }
            }
        }
        return l;
    }

    @Override
    public LinkedHashMap<String, String> etapasObjetivo(int idCultivo) throws SQLException {
        String sql = "SELECT e.Clave, e.Titulo FROM cat_etapa_cultivo e "
                + "INNER JOIN cat_cultivo c ON c.idGrupoCultivo = e.idGrupoCultivo "
                + "WHERE c.idCultivo = ? AND e.idVariedad IS NULL ORDER BY e.Orden";
        LinkedHashMap<String, String> m = new LinkedHashMap<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idCultivo);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    m.put(r.getString(1), r.getString(2));
                }
            }
        }
        return m;
    }

    // ------------------------------------------------------------------ escritura del programa

    @Override
    public int crear(int idEmpresa, DatosPrograma d) throws SQLException {
        String sql = "INSERT INTO prognut (NombrePrograma, idBalanceNutrientes, idEmpresa, Variedad, Ciclo, Destino, "
                + "Densidad, idCultivo) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = conexiones.abrir();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, d.nombre());
            ps.setInt(2, d.idZona());
            ps.setInt(3, idEmpresa);
            ps.setString(4, d.variedad());
            ps.setString(5, d.ciclo());
            ps.setString(6, d.destino());
            ps.setInt(7, d.densidad());
            ps.setInt(8, d.idCultivo());
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("La base no devolvió el id del programa nuevo.");
                }
                return k.getInt(1);
            }
        }
    }

    @Override
    public int actualizar(int idPrograma, DatosPrograma d, boolean propagarZona, boolean propagarDensidad)
            throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("UPDATE prognut SET NombrePrograma = ?, "
                        + "idBalanceNutrientes = ?, Variedad = ?, Ciclo = ?, Destino = ?, Densidad = ?, idCultivo = ? "
                        + "WHERE idProgNut = ?")) {
                    ps.setString(1, d.nombre());
                    ps.setInt(2, d.idZona());
                    ps.setString(3, d.variedad());
                    ps.setString(4, d.ciclo());
                    ps.setString(5, d.destino());
                    ps.setInt(6, d.densidad());
                    ps.setInt(7, d.idCultivo());
                    ps.setInt(8, idPrograma);
                    if (ps.executeUpdate() == 0) {
                        throw new SQLException("El programa " + idPrograma + " ya no existe.");
                    }
                }
                int n = 0;
                if (propagarZona || propagarDensidad) {
                    String set = propagarZona && propagarDensidad ? "idBalanceNutrientes = ?, Densidad = ?"
                            : propagarZona ? "idBalanceNutrientes = ?" : "Densidad = ?";
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE aplicaciones SET " + set + " WHERE idPrograma = ?")) {
                        int i = 1;
                        if (propagarZona) {
                            ps.setInt(i++, d.idZona());
                        }
                        if (propagarDensidad) {
                            ps.setInt(i++, d.densidad());
                        }
                        ps.setInt(i, idPrograma);
                        n = ps.executeUpdate();
                    }
                }
                c.commit();
                return n;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    @Override
    public int clonar(int idPrograma) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                int nuevo;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO prognut (NombrePrograma, "
                        + "idBalanceNutrientes, idEmpresa, Variedad, Ciclo, Destino, Densidad, idCultivo, "
                        + "id_protocolo_base) SELECT LEFT(CONCAT('Clon_', NombrePrograma), 80), idBalanceNutrientes, "
                        + "idEmpresa, Variedad, Ciclo, Destino, Densidad, idCultivo, id_protocolo_base FROM prognut "
                        + "WHERE idProgNut = ?", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, idPrograma);
                    if (ps.executeUpdate() == 0) {
                        throw new SQLException("El programa " + idPrograma + " ya no existe.");
                    }
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        k.next();
                        nuevo = k.getInt(1);
                    }
                }
                List<Integer> originales = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT idAplicaciones FROM aplicaciones WHERE idPrograma = ? ORDER BY Fecha, idAplicaciones")) {
                    ps.setInt(1, idPrograma);
                    try (ResultSet r = ps.executeQuery()) {
                        while (r.next()) {
                            originales.add(r.getInt(1));
                        }
                    }
                }
                try (PreparedStatement app = c.prepareStatement("INSERT INTO aplicaciones (idBalanceNutrientes, "
                        + "idPrograma, idEmpresa, Descripcion, Fecha, VolAgua, Densidad, objetivo_nutrimental, "
                        + "etapa_objetivo, observaciones) SELECT idBalanceNutrientes, ?, idEmpresa, Descripcion, Fecha, "
                        + "VolAgua, Densidad, objetivo_nutrimental, etapa_objetivo, observaciones FROM aplicaciones "
                        + "WHERE idAplicaciones = ?", Statement.RETURN_GENERATED_KEYS);
                        PreparedStatement det = c.prepareStatement("INSERT INTO aplicaciones_detalles "
                                + "(idAplicaciones, idInsumos, Dosis) SELECT ?, idInsumos, Dosis FROM "
                                + "aplicaciones_detalles WHERE idAplicaciones = ? ORDER BY idAplicaciones_Detalles")) {
                    for (int idOriginal : originales) {
                        app.setInt(1, nuevo);
                        app.setInt(2, idOriginal);
                        app.executeUpdate();
                        int idApp;
                        try (ResultSet k = app.getGeneratedKeys()) {
                            k.next();
                            idApp = k.getInt(1);
                        }
                        det.setInt(1, idApp);
                        det.setInt(2, idOriginal);
                        det.executeUpdate();
                    }
                }
                c.commit();
                return nuevo;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    @Override
    public UsosPrograma usos(int idPrograma) throws SQLException {
        String apps = "(SELECT idAplicaciones FROM aplicaciones WHERE idPrograma = ?)";
        String sql = "SELECT (SELECT COUNT(*) FROM lotes WHERE idProgNut = ?), "
                + "(SELECT COUNT(*) FROM aplicacionesactividades WHERE idAplicaciones IN " + apps + "), "
                + "(SELECT COUNT(*) FROM detallerequisicion WHERE idAplicaciones IN " + apps + "), "
                + "(SELECT COUNT(*) FROM ordentecnica WHERE IdAplicacion IN " + apps + "), "
                + "(SELECT COUNT(*) FROM movil_reporte_aplicacion WHERE idAplicaciones IN " + apps + "), "
                + "(SELECT COUNT(*) FROM aplicaciones WHERE idPrograma = ?)";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 1; i <= 6; i++) {
                ps.setInt(i, idPrograma);
            }
            try (ResultSet r = ps.executeQuery()) {
                r.next();
                return new UsosPrograma(r.getInt(1), r.getInt(2), r.getInt(3), r.getInt(4), r.getInt(5), r.getInt(6));
            }
        }
    }

    @Override
    public void eliminar(int idPrograma) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                // El destino por melgas (aplicacion_destino_melga) se borra en cascada con la aplicación.
                for (String sql : new String[]{
                    "DELETE d FROM aplicaciones_detalles d INNER JOIN aplicaciones a ON a.idAplicaciones = "
                            + "d.idAplicaciones WHERE a.idPrograma = ?",
                    "DELETE FROM aplicaciones WHERE idPrograma = ?",
                    "DELETE FROM prognut WHERE idProgNut = ?"}) {
                    try (PreparedStatement ps = c.prepareStatement(sql)) {
                        ps.setInt(1, idPrograma);
                        ps.executeUpdate();
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    @Override
    public List<PlantillaProtocolo> plantillas(int idCultivo) throws SQLException {
        List<PlantillaProtocolo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT id_protocolo, nombre FROM cat_protocolos_nutricion WHERE idCultivo = ? ORDER BY nombre")) {
            ps.setInt(1, idCultivo);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new PlantillaProtocolo(r.getInt(1), texto(r.getString(2))));
                }
            }
        }
        return l;
    }

    // ------------------------------------------------------------------ escritura de aplicaciones

    @Override
    public int crearAplicacion(int idEmpresa, DatosAplicacion d, List<RenglonDiseno> insumos) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                int id;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO aplicaciones (idBalanceNutrientes, "
                        + "idPrograma, idEmpresa, Descripcion, Fecha, VolAgua, Densidad, objetivo_nutrimental, "
                        + "etapa_objetivo, observaciones) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, d.idZona());
                    ps.setInt(2, d.idPrograma());
                    ps.setInt(3, idEmpresa);
                    ponerEncabezado(ps, 4, d);
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        if (!k.next()) {
                            throw new SQLException("La base no devolvió el id de la aplicación nueva.");
                        }
                        id = k.getInt(1);
                    }
                }
                insertarInsumos(c, id, insumos);
                c.commit();
                return id;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /** Descripción, Fecha, VolAgua, Densidad, objetivo, etapa y observaciones desde el parámetro {@code i}. */
    private static void ponerEncabezado(PreparedStatement ps, int i, DatosAplicacion d) throws SQLException {
        ps.setString(i, d.descripcion());
        ps.setDate(i + 1, Date.valueOf(d.fecha()));
        ps.setInt(i + 2, d.volAgua());
        ps.setInt(i + 3, d.densidad());
        ps.setBoolean(i + 4, d.objetivoNutrimental());
        ps.setString(i + 5, d.etapaObjetivo());
        ps.setString(i + 6, d.observaciones());
    }

    private static void insertarInsumos(Connection c, int idAplicacion, List<RenglonDiseno> insumos)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO aplicaciones_detalles (idAplicaciones, idInsumos, Dosis) VALUES (?, ?, ?)")) {
            for (RenglonDiseno r : insumos) {
                ps.setInt(1, idAplicacion);
                ps.setInt(2, r.idInsumo());
                ps.setFloat(3, r.dosis());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    @Override
    public boolean actualizarAplicacion(int idAplicacion, DatosAplicacion d, List<RenglonDiseno> insumos)
            throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("UPDATE aplicaciones SET idBalanceNutrientes = ?, "
                        + "idPrograma = ?, Descripcion = ?, Fecha = ?, VolAgua = ?, Densidad = ?, "
                        + "objetivo_nutrimental = ?, etapa_objetivo = ?, observaciones = ? WHERE idAplicaciones = ?")) {
                    ps.setInt(1, d.idZona());
                    ps.setInt(2, d.idPrograma());
                    ponerEncabezado(ps, 3, d);
                    ps.setInt(10, idAplicacion);
                    if (ps.executeUpdate() == 0) {
                        throw new SQLException("La aplicación " + idAplicacion + " ya no existe.");
                    }
                }
                boolean conInsumos = actividades(c, idAplicacion) == 0;
                if (conInsumos) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "DELETE FROM aplicaciones_detalles WHERE idAplicaciones = ?")) {
                        ps.setInt(1, idAplicacion);
                        ps.executeUpdate();
                    }
                    insertarInsumos(c, idAplicacion, insumos);
                }
                c.commit();
                return conInsumos;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    private static int actividades(Connection c, int idAplicacion) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM aplicacionesactividades WHERE idAplicaciones = ?")) {
            ps.setInt(1, idAplicacion);
            try (ResultSet r = ps.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        }
    }

    @Override
    public int actividadesDeAplicacion(int idAplicacion) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return actividades(c, idAplicacion);
        }
    }

    @Override
    public int clonarAplicacion(int idAplicacion, int idEmpresa) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                int id;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO aplicaciones (idBalanceNutrientes, "
                        + "idPrograma, idEmpresa, Descripcion, Fecha, VolAgua, Densidad, objetivo_nutrimental, "
                        + "etapa_objetivo, observaciones, DestinoModo) SELECT idBalanceNutrientes, idPrograma, ?, "
                        + "LEFT(CONCAT('clon_', Descripcion), 100), Fecha, VolAgua, Densidad, objetivo_nutrimental, "
                        + "etapa_objetivo, observaciones, 'TODO_LOTE' FROM aplicaciones WHERE idAplicaciones = ?",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, idEmpresa);
                    ps.setInt(2, idAplicacion);
                    if (ps.executeUpdate() == 0) {
                        throw new SQLException("La aplicación " + idAplicacion + " ya no existe.");
                    }
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        k.next();
                        id = k.getInt(1);
                    }
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO aplicaciones_detalles (idAplicaciones, "
                        + "idInsumos, Dosis) SELECT ?, idInsumos, Dosis FROM aplicaciones_detalles "
                        + "WHERE idAplicaciones = ? ORDER BY idAplicaciones_Detalles")) {
                    ps.setInt(1, id);
                    ps.setInt(2, idAplicacion);
                    ps.executeUpdate();
                }
                c.commit();
                return id;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    @Override
    public int melgasAsignadas(int idAplicacion) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM "
                + "aplicacion_destino_melga d JOIN aplicaciones a ON a.idAplicaciones = d.idAplicaciones "
                + "WHERE d.idAplicaciones = ? AND a.DestinoModo = 'ALGUNAS_MELGAS'")) {
            ps.setInt(1, idAplicacion);
            try (ResultSet r = ps.executeQuery()) {
                r.next();
                return r.getInt(1);
            }
        }
    }

    @Override
    public boolean quitarAplicacionDelPrograma(int idAplicacion) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE aplicaciones a "
                + "SET a.idPrograma = 0 WHERE a.idAplicaciones = ?" + SIN_USO)) {
            ps.setInt(1, idAplicacion);
            return ps.executeUpdate() == 1;
        }
    }

    /** Condición para que una aplicación salga de su programa: ni usada en campo ni asignada a melgas. */
    private static final String SIN_USO = " AND NOT EXISTS (SELECT 1 FROM aplicacionesactividades x "
            + "WHERE x.idAplicaciones = a.idAplicaciones) AND NOT (a.DestinoModo = 'ALGUNAS_MELGAS' AND EXISTS "
            + "(SELECT 1 FROM aplicacion_destino_melga d WHERE d.idAplicaciones = a.idAplicaciones))";

    @Override
    public boolean moverAplicacion(int idAplicacion, int idPrograma, int idZona, int densidad) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE aplicaciones a "
                + "SET a.idPrograma = ?, a.idBalanceNutrientes = ?, a.Densidad = ? WHERE a.idAplicaciones = ?"
                + SIN_USO)) {
            ps.setInt(1, idPrograma);
            ps.setInt(2, idZona);
            ps.setInt(3, densidad);
            ps.setInt(4, idAplicacion);
            return ps.executeUpdate() == 1;
        }
    }

    @Override
    public Optional<LotePrograma> loteDelPrograma(int idPrograma) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT idLote, NombreLote, "
                + "Ciclo FROM lotes WHERE idProgNut = ? ORDER BY StatusActivo DESC, idLote DESC LIMIT 1")) {
            ps.setInt(1, idPrograma);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? Optional.of(new LotePrograma(r.getInt(1), texto(r.getString(2)),
                        texto(r.getString(3)))) : Optional.empty();
            }
        }
    }

    @Override
    public List<MelgaDestino> melgasDestino(int idLote, int idAplicacion) throws SQLException {
        String sql = "SELECT m.idMelga, m.Identificacion, COALESCE(m.Superficie, 0), COALESCE(m.NoPlantas, 0), "
                + "EXISTS(SELECT 1 FROM aplicacion_destino_melga d WHERE d.idAplicaciones = ? AND d.idMelga = m.idMelga) "
                + "FROM melgas m WHERE m.idLote = ? AND m.Status = 1 AND m.distribuible = 0 ORDER BY m.Identificacion";
        List<MelgaDestino> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idAplicacion);
            ps.setInt(2, idLote);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new MelgaDestino(r.getInt(1), texto(r.getString(2)), r.getDouble(3), r.getInt(4),
                            r.getBoolean(5)));
                }
            }
        }
        return l;
    }

    @Override
    public List<AplicacionParaReporte> aplicacionesParaReporte(int idEmpresa) throws SQLException {
        // Misma consulta que ProgNutDAO.listarTodasLasAplicaciones, más el lote del programa (el de loteDelPrograma).
        String sql = "SELECT a.idAplicaciones, a.Descripcion, a.Fecha, pn.idProgNut, pn.NombrePrograma, pn.Ciclo, "
                + "(SELECT l.NombreLote FROM lotes l WHERE l.idProgNut = pn.idProgNut "
                + "  ORDER BY l.StatusActivo DESC, l.idLote DESC LIMIT 1), "
                + "(SELECT COALESCE(SUM(aa.Costo), 0) FROM aplicacionesactividades aa "
                + "  WHERE aa.idAplicaciones = a.idAplicaciones) "
                + "FROM aplicaciones a JOIN prognut pn ON pn.idProgNut = a.idPrograma "
                + "WHERE a.idEmpresa = ? ORDER BY a.idAplicaciones DESC";
        List<AplicacionParaReporte> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Date f = r.getDate(3);
                    l.add(new AplicacionParaReporte(r.getInt(1), texto(r.getString(2)),
                            f == null ? null : f.toLocalDate(), r.getInt(4), texto(r.getString(5)),
                            texto(r.getString(6)), texto(r.getString(7)), r.getDouble(8)));
                }
            }
        }
        return l;
    }

    @Override
    public List<AreaAplicacion> areasDelPrograma(int idPrograma) throws SQLException {
        String sql = "SELECT a.idAplicaciones, a.Descripcion, a.Fecha, a.DestinoModo, (SELECT COUNT(*) FROM "
                + "aplicacion_destino_melga d WHERE d.idAplicaciones = a.idAplicaciones) FROM aplicaciones a "
                + "WHERE a.idPrograma = ? ORDER BY a.Fecha, a.idAplicaciones";
        List<AreaAplicacion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idPrograma);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Date f = r.getDate(3);
                    l.add(new AreaAplicacion(r.getInt(1), texto(r.getString(2)), f == null ? null : f.toLocalDate(),
                            modoDestino(r.getString(4)), r.getInt(5)));
                }
            }
        }
        return l;
    }

    /** Valor de aplicaciones.DestinoModo; uno desconocido o nulo cuenta como sin definir (como ProgNutDAO). */
    static DestinoAplicacion modoDestino(String valor) {
        try {
            return valor == null ? DestinoAplicacion.SIN_DEFINIR : DestinoAplicacion.valueOf(valor.trim());
        } catch (IllegalArgumentException e) {
            return DestinoAplicacion.SIN_DEFINIR;
        }
    }

    @Override
    public void guardarDestino(int idAplicacion, DestinoAplicacion modo, List<Integer> idsMelgas) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE aplicaciones SET DestinoModo = ? WHERE idAplicaciones = ?")) {
                    ps.setString(1, modo.name());
                    ps.setInt(2, idAplicacion);
                    ps.executeUpdate();
                }
                // Como ProgNutDAO.guardarDestino: las melgas solo se reescriben con ALGUNAS_MELGAS; en los otros
                // modos se conservan como memoria de la última selección.
                if (modo == DestinoAplicacion.ALGUNAS_MELGAS) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "DELETE FROM aplicacion_destino_melga WHERE idAplicaciones = ?")) {
                        ps.setInt(1, idAplicacion);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO aplicacion_destino_melga (idAplicaciones, idMelga) VALUES (?, ?)")) {
                        for (int idMelga : idsMelgas) {
                            ps.setInt(1, idAplicacion);
                            ps.setInt(2, idMelga);
                            ps.addBatch();
                        }
                        ps.executeBatch();
                    }
                }
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }
}
