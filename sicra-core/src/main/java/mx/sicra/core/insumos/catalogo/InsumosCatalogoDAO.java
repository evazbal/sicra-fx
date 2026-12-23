package mx.sicra.core.insumos.catalogo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.servicio.ErrorNegocio;

/** {@link InsumosCatalogoRepositorio} sobre MySQL (mismas tablas y reglas que {@code Procesos.InsumosDAO}). */
public class InsumosCatalogoDAO implements InsumosCatalogoRepositorio {

    private static final String COLS_NUTRIENTES = "N, P, K, Ca, Mg, S, Zn, B, Fe, Cu, Mn, Mo, Co, Si, Humicos, "
            + "Fulvicos, n_no3, n_nh4, n_ureico, Cl, Na, HCO3";
    private static final String[] COLUMNAS_N = COLS_NUTRIENTES.split(", ");

    /** El último precio: por fecha y, si hay dos el mismo día, el último registrado. */
    private static final String ULTIMO_PRECIO = "(SELECT p.precio FROM precioinsumos p WHERE p.idInsumos = %s "
            + "ORDER BY p.fecha DESC, p.idPrecioInsumos DESC LIMIT 1)";

    private final ProveedorConexion conexiones;

    public InsumosCatalogoDAO() {
        this(ProveedorConexion.POOL);
    }

    public InsumosCatalogoDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    // ------------------------------------------------------------------ lectura

    @Override
    public List<InsumoListado> listar(boolean incluirInactivos) throws SQLException {
        String sql = "SELECT idInsumos, Nombre, ficha_tecnica, Fabricante, Categoria, IActivo, estado_fisico, "
                + "es_mezcla, COALESCE(Status, 1) FROM insumos " + (incluirInactivos ? "" : "WHERE Status = 1 ")
                + "ORDER BY Nombre";
        List<InsumoListado> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                l.add(new InsumoListado(r.getInt(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5),
                        r.getString(6), r.getString(7), r.getInt(8) == 1, r.getInt(9) == 1));
            }
        }
        return l;
    }

    @Override
    public Optional<FichaInsumo> buscar(int id) throws SQLException {
        String sql = "SELECT i.Nombre, i.Fabricante, i.Categoria, i.OrdenMezcla, i.estado_fisico, i.idUnidadMedida, "
                + "i.IActivo, i.CE_1g_L, i.SolubilidadMax, i.pH_1_Porciento, i.Densidad, i.FamiliaQuimica, "
                + "i.grado_proteccion, i.es_mezcla, i.ficha_tecnica, COALESCE(i.Status, 1), "
                + prefijo("n.") + " FROM insumos i LEFT JOIN nutrientes n ON n.idInsumos = i.idInsumos "
                + "WHERE i.idInsumos = ?";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                if (!r.next()) {
                    return Optional.empty();
                }
                boolean mezcla = r.getInt(14) == 1;
                DatosInsumo d = new DatosInsumo(r.getString(1), r.getString(2), r.getString(3), r.getInt(4),
                        r.getString(5), r.getInt(6), r.getString(7), r.getFloat(8), r.getFloat(9), r.getFloat(10),
                        r.getFloat(11), r.getString(12) == null ? "" : r.getString(12), r.getInt(13),
                        nutrientes(r, 17), ingredientes(c, id), mezcla, mezcla ? receta(c, id) : List.of());
                return Optional.of(new FichaInsumo(id, d, r.getString(15), r.getInt(16) == 1, ultimoPrecio(c, id)));
            }
        }
    }

    private static String prefijo(String p) {
        StringBuilder b = new StringBuilder();
        for (String col : COLUMNAS_N) {
            b.append(b.isEmpty() ? "" : ", ").append(p).append(col);
        }
        return b.toString();
    }

    /** 22 valores desde la columna {@code desde}; FLOAT leído como float (igual que Pineapple); NULL = 0. */
    private static Nutrientes nutrientes(ResultSet r, int desde) throws SQLException {
        double[] v = new double[22];
        for (int i = 0; i < 22; i++) {
            v[i] = r.getFloat(desde + i);
        }
        return Nutrientes.de(v);
    }

    private static List<ContenidoIA> ingredientes(Connection c, int idInsumo) throws SQLException {
        String sql = "SELECT iia.idIngredienteActivo, ca.Nombre, iia.Concentracion, iia.Unidad "
                + "FROM insumo_ingrediente_activo iia "
                + "JOIN cat_ingrediente_activo ca ON ca.idIngredienteActivo = iia.idIngredienteActivo "
                + "WHERE iia.idInsumos = ? ORDER BY ca.Nombre";
        List<ContenidoIA> l = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idInsumo);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new ContenidoIA(r.getInt(1), r.getString(2), r.getBigDecimal(3), UnidadIA.deClave(r.getString(4))));
                }
            }
        }
        return l;
    }

    private static List<ComponenteMezcla> receta(Connection c, int idMezcla) throws SQLException {
        String sql = "SELECT c.idInsumoComponente, i.Nombre, c.cantidad, c.idUnidadMedida, u.Clave "
                + "FROM cat_mezcla_componente c JOIN insumos i ON i.idInsumos = c.idInsumoComponente "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = "
                + "CASE WHEN c.idUnidadMedida > 0 THEN c.idUnidadMedida ELSE i.idUnidadMedida END "
                + "WHERE c.idInsumoMezcla = ? ORDER BY c.orden, c.idMezclaComponente";
        List<ComponenteMezcla> l = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idMezcla);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new ComponenteMezcla(r.getInt(1), r.getString(2), r.getDouble(3), r.getInt(4), r.getString(5)));
                }
            }
        }
        return l;
    }

    private static PrecioInsumo ultimoPrecio(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT p.precio, p.fecha FROM precioinsumos p WHERE p.idInsumos = ? "
                + "ORDER BY " + mx.sicra.core.insumos.precios.PrecioVigente.orden("p") + " LIMIT 1")) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? new PrecioInsumo(r.getFloat(1), r.getDate(2) == null ? null : r.getDate(2).toLocalDate())
                        : null;
            }
        }
    }

    @Override
    public List<UnidadMedida> unidades() throws SQLException {
        List<UnidadMedida> l = new ArrayList<>();
        l.add(UnidadMedida.SIN_ESPECIFICAR);
        try (Connection c = conexiones.abrir(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(
                "SELECT idUnidadInsumo, Clave, Nombre, Abreviatura FROM cat_unidad_insumo WHERE Activo = 1 "
                + "ORDER BY idUnidadInsumo")) {
            while (r.next()) {
                l.add(new UnidadMedida(r.getInt(1), r.getString(2), r.getString(3), r.getString(4)));
            }
        }
        return l;
    }

    @Override
    public List<IngredienteActivo> ingredientesActivos() throws SQLException {
        List<IngredienteActivo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(
                "SELECT idIngredienteActivo, Nombre, Abreviatura, Grupo, Activo FROM cat_ingrediente_activo "
                + "WHERE Activo = 1 ORDER BY Nombre")) {
            while (r.next()) {
                l.add(new IngredienteActivo(r.getInt(1), r.getString(2), r.getString(3), r.getString(4), r.getInt(5) == 1));
            }
        }
        return l;
    }

    @Override
    public List<CandidatoComponente> candidatosComponente(int idExcluir) throws SQLException {
        List<CandidatoComponente> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT i.idInsumos, i.Nombre, i.idUnidadMedida, u.Clave FROM insumos i "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "WHERE i.es_mezcla = 0 AND i.Status = 1 AND i.idInsumos <> ? ORDER BY i.Nombre")) {
            ps.setInt(1, idExcluir);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new CandidatoComponente(r.getInt(1), r.getString(2), r.getInt(3), r.getString(4)));
                }
            }
        }
        return l;
    }

    @Override
    public List<CalculadoraMezcla.Componente> resolver(List<ComponenteMezcla> receta) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return resolver(c, receta);
        }
    }

    /**
     * Cada componente con su composición, densidad, clave de unidad (la de la receta o, si es 0, la del insumo) y
     * último precio. Rechaza un componente que sea mezcla.
     */
    private static List<CalculadoraMezcla.Componente> resolver(Connection c, List<ComponenteMezcla> receta)
            throws SQLException {
        String sql = "SELECT i.Nombre, i.Densidad, i.es_mezcla, u.Clave, " + ULTIMO_PRECIO.formatted("i.idInsumos")
                + ", " + prefijo("n.") + " FROM insumos i LEFT JOIN nutrientes n ON n.idInsumos = i.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = CASE WHEN ? > 0 THEN ? ELSE i.idUnidadMedida END "
                + "WHERE i.idInsumos = ?";
        List<CalculadoraMezcla.Componente> l = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (ComponenteMezcla rc : receta) {
                ps.setInt(1, rc.idUnidad());
                ps.setInt(2, rc.idUnidad());
                ps.setInt(3, rc.idInsumo());
                try (ResultSet r = ps.executeQuery()) {
                    if (!r.next()) {
                        continue;
                    }
                    if (r.getInt(3) == 1) {
                        throw new ErrorNegocio("El componente «" + r.getString(1) + "» es a su vez una mezcla: no se "
                                + "permiten mezclas dentro de mezclas.");
                    }
                    l.add(new CalculadoraMezcla.Componente(rc.idInsumo(), r.getString(1), rc.cantidad(), r.getString(4),
                            r.getFloat(2), nutrientes(r, 6), ingredientes(c, rc.idInsumo()), r.getFloat(5)));
                }
            }
        }
        return l;
    }

    // ------------------------------------------------------------------ escritura

    @Override
    public int insertar(DatosInsumo d, PrecioInsumo precioInicial) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                int id;
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO insumos (Nombre, Fabricante, Categoria, "
                        + "IActivo, OrdenMezcla, es_mezcla, CE_1g_L, SolubilidadMax, pH_1_Porciento, Densidad, "
                        + "FamiliaQuimica, grado_proteccion, Status, estado_fisico, idUnidadMedida) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                    int i = ponerInsumo(ps, d);
                    ps.setInt(i, d.idUnidad());
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        k.next();
                        id = k.getInt(1);
                    }
                }
                guardarContenido(c, id, d);
                if (!d.mezcla()) {
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO precioinsumos (idInsumos, fecha, precio) VALUES (?, ?, ?)")) {
                        ps.setInt(1, id);
                        ps.setDate(2, java.sql.Date.valueOf(precioInicial.fecha()));
                        ps.setFloat(3, (float) precioInicial.precio());
                        ps.executeUpdate();
                    }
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
    public void actualizar(int id, DatosInsumo d) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("UPDATE insumos SET Nombre=?, Fabricante=?, Categoria=?, "
                        + "IActivo=?, OrdenMezcla=?, es_mezcla=?, CE_1g_L=?, SolubilidadMax=?, pH_1_Porciento=?, "
                        + "Densidad=?, FamiliaQuimica=?, grado_proteccion=?, estado_fisico=?, idUnidadMedida=? "
                        + "WHERE idInsumos=?")) {
                    int i = ponerInsumo(ps, d);
                    ps.setInt(i++, d.idUnidad());
                    ps.setInt(i, id);
                    ps.executeUpdate();
                }
                guardarContenido(c, id, d);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /** Columnas comunes de INSERT/UPDATE (1..13); devuelve la siguiente posición. */
    private static int ponerInsumo(PreparedStatement ps, DatosInsumo d) throws SQLException {
        ps.setString(1, d.nombre());
        ps.setString(2, d.fabricante());
        ps.setString(3, d.categoria());
        ps.setString(4, d.ingredienteActivoTexto());
        ps.setInt(5, d.formulacion());
        ps.setInt(6, d.mezcla() ? 1 : 0);
        ps.setFloat(7, (float) d.ce());
        ps.setFloat(8, (float) d.solubilidad());
        ps.setFloat(9, (float) d.ph());
        ps.setFloat(10, (float) d.densidad());
        ps.setString(11, d.familia());
        ps.setInt(12, d.proteccion());
        if (d.estadoFisico() == null || d.estadoFisico().isBlank()) {
            ps.setNull(13, Types.VARCHAR);
        } else {
            ps.setString(13, d.estadoFisico());
        }
        return 14;
    }

    /** Insumo simple: composición (si la categoría la lleva) e ingredientes. Mezcla: receta y derivación. */
    private static void guardarContenido(Connection c, int id, DatosInsumo d) throws SQLException {
        if (d.mezcla()) {
            reemplazarReceta(c, id, d.componentes());
            rederivar(c, id);
        } else {
            if (CatalogoInsumos.llevaComposicion(d.categoria())) {
                escribirNutrientes(c, id, d.nutrientes());
            }
            reemplazarIngredientes(c, id, d.ingredientes());
        }
    }

    private static void reemplazarReceta(Connection c, int idMezcla, List<ComponenteMezcla> receta) throws SQLException {
        try (PreparedStatement del = c.prepareStatement("DELETE FROM cat_mezcla_componente WHERE idInsumoMezcla = ?")) {
            del.setInt(1, idMezcla);
            del.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO cat_mezcla_componente "
                + "(idInsumoMezcla, idInsumoComponente, cantidad, idUnidadMedida, orden) VALUES (?, ?, ?, ?, ?)")) {
            int orden = 0;
            for (ComponenteMezcla m : receta) {
                ps.setInt(1, idMezcla);
                ps.setInt(2, m.idInsumo());
                ps.setDouble(3, m.cantidad());
                ps.setInt(4, m.idUnidad());
                ps.setInt(5, orden++);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** Deriva la mezcla de su receta guardada y escribe composición, ingredientes y el precio de HOY (uno solo). */
    private static ResultadoMezcla rederivar(Connection c, int idMezcla) throws SQLException {
        ResultadoMezcla r = CalculadoraMezcla.derivar(resolver(c, receta(c, idMezcla)));
        escribirNutrientes(c, idMezcla, r.nutrientes());
        reemplazarIngredientes(c, idMezcla, r.ingredientes());
        try (PreparedStatement up = c.prepareStatement(
                "UPDATE precioinsumos SET precio = ? WHERE idInsumos = ? AND fecha = CURDATE()")) {
            up.setFloat(1, (float) r.precioPorKg());
            up.setInt(2, idMezcla);
            if (up.executeUpdate() > 0) {
                return r;
            }
        }
        try (PreparedStatement ins = c.prepareStatement(
                "INSERT INTO precioinsumos (idInsumos, fecha, precio) VALUES (?, CURDATE(), ?)")) {
            ins.setInt(1, idMezcla);
            ins.setFloat(2, (float) r.precioPorKg());
            ins.executeUpdate();
        }
        return r;
    }

    /** UPSERT de la fila de {@code nutrientes}. */
    private static void escribirNutrientes(Connection c, int id, Nutrientes n) throws SQLException {
        double[] v = n.valores();
        StringBuilder set = new StringBuilder();
        for (String col : COLUMNAS_N) {
            set.append(set.isEmpty() ? "" : ", ").append(col).append("=?");
        }
        try (PreparedStatement ps = c.prepareStatement("UPDATE nutrientes SET " + set + " WHERE idInsumos=?")) {
            for (int i = 0; i < 22; i++) {
                ps.setFloat(i + 1, (float) v[i]);
            }
            ps.setInt(23, id);
            if (ps.executeUpdate() > 0) {
                return;
            }
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO nutrientes (idInsumos, " + COLS_NUTRIENTES
                + ") VALUES (?" + ", ?".repeat(22) + ")")) {
            ps.setInt(1, id);
            for (int i = 0; i < 22; i++) {
                ps.setFloat(i + 2, (float) v[i]);
            }
            ps.executeUpdate();
        }
    }

    private static void reemplazarIngredientes(Connection c, int id, List<ContenidoIA> l) throws SQLException {
        try (PreparedStatement del = c.prepareStatement("DELETE FROM insumo_ingrediente_activo WHERE idInsumos = ?")) {
            del.setInt(1, id);
            del.executeUpdate();
        }
        if (l.isEmpty()) {
            return;
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO insumo_ingrediente_activo "
                + "(idInsumos, idIngredienteActivo, Concentracion, Unidad) VALUES (?, ?, ?, ?)")) {
            for (ContenidoIA ia : l) {
                ps.setInt(1, id);
                ps.setInt(2, ia.idIngrediente());
                ps.setBigDecimal(3, ia.concentracion());
                ps.setString(4, ia.unidad().clave());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    @Override
    public int propagarAMezclas(int idComponente) throws SQLException {
        int hechas = 0;
        try (Connection c = conexiones.abrir()) {
            List<Integer> mezclas = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT DISTINCT idInsumoMezcla FROM cat_mezcla_componente WHERE idInsumoComponente = ?")) {
                ps.setInt(1, idComponente);
                try (ResultSet r = ps.executeQuery()) {
                    while (r.next()) {
                        mezclas.add(r.getInt(1));
                    }
                }
            }
            for (int m : mezclas) {
                c.setAutoCommit(false);
                try {
                    rederivar(c, m);
                    c.commit();
                    hechas++;
                } catch (SQLException | RuntimeException e) {
                    c.rollback();   // una mezcla que no se puede derivar no detiene a las demás
                } finally {
                    c.setAutoCommit(true);
                }
            }
        }
        return hechas;
    }

    @Override
    public void cambiarActivo(int id, boolean activo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE insumos SET Status = ? WHERE idInsumos = ?")) {
            ps.setInt(1, activo ? 1 : 0);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    @Override
    public List<String> mezclasActivasQueUsan(int id) throws SQLException {
        List<String> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT m.Nombre FROM cat_mezcla_componente c JOIN insumos m ON m.idInsumos = c.idInsumoMezcla "
                + "WHERE c.idInsumoComponente = ? AND m.Status = 1 ORDER BY m.Nombre")) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(r.getString(1));
                }
            }
        }
        return l;
    }

    @Override
    public void guardarFichaTecnica(int id, String archivo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE insumos SET ficha_tecnica = ? WHERE idInsumos = ?")) {
            if (archivo == null || archivo.isBlank()) {
                ps.setNull(1, Types.VARCHAR);
            } else {
                ps.setString(1, archivo);
            }
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    @Override
    public int idUnidad(String clave) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idUnidadInsumo FROM cat_unidad_insumo WHERE Clave = ? AND Activo = 1 LIMIT 1")) {
            ps.setString(1, clave);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        }
    }

    @Override
    public List<InsumoIncompleto> incompletos() throws SQLException {
        List<InsumoIncompleto> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(
                "SELECT i.idInsumos, i.Nombre, i.CE_1g_L, i.pH_1_Porciento, i.SolubilidadMax, i.Densidad, "
                + "COALESCE(n.N, 0), COALESCE(n.n_no3, 0) + COALESCE(n.n_nh4, 0) + COALESCE(n.n_ureico, 0) "
                + "FROM insumos i LEFT JOIN nutrientes n ON n.idInsumos = i.idInsumos "
                + "WHERE i.Categoria = 'NUTRIENTE' AND i.Status = 1 ORDER BY i.Nombre")) {
            while (r.next()) {
                List<String> falta = new ArrayList<>();
                if (r.getFloat(3) <= 0) {
                    falta.add("CE");
                }
                if (r.getFloat(4) <= 0) {
                    falta.add("pH");
                }
                if (r.getFloat(5) <= 0) {
                    falta.add("solubilidad");
                }
                if (r.getFloat(6) <= 0) {
                    falta.add("densidad");
                }
                if (r.getFloat(7) > 0 && r.getFloat(8) <= 0) {
                    falta.add("forma de N");
                }
                if (!falta.isEmpty()) {
                    l.add(new InsumoIncompleto(r.getInt(1), r.getString(2), String.join(", ", falta)));
                }
            }
        }
        return l;
    }
}
