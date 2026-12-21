package mx.sicra.core.programas;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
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
 * {@link ProgramasRepositorio} sobre MySQL: mismas consultas que {@code Procesos.ProgNutDAO} de Pineapple, y los
 * valores se leen como {@code float} igual que ahí, para que la pantalla JavaFX y la Swing calculen con los mismos
 * números.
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

    /** Un renglón del diseño; la composición solo para NUTRIENTE, como {@code ProgNutDAO.mapInsumoConNutrientes}. */
    private static RenglonDiseno renglon(Connection c, ResultSet r, float dosis) throws SQLException {
        String categoria = r.getString("Categoria");
        String estado = r.getString("estado_fisico");
        Composicion comp = null;
        if ("NUTRIENTE".equals(categoria)) {
            comp = new Composicion(r.getFloat("N"), r.getFloat("P"), r.getFloat("K"), r.getFloat("Ca"),
                    r.getFloat("Mg"), r.getFloat("S"), r.getFloat("Zn"), r.getFloat("B"), r.getFloat("Fe"),
                    r.getFloat("Cu"), r.getFloat("Mn"), r.getFloat("Mo"), r.getFloat("Co"), r.getFloat("Si"),
                    r.getFloat("Humicos"), r.getFloat("Fulvicos"), r.getFloat("n_no3"), r.getFloat("n_nh4"),
                    r.getFloat("n_ureico"), r.getFloat("cl"), r.getFloat("na"), r.getFloat("hco3"));
        }
        int id = r.getInt("idInsumos");
        float[] ia = aportesIngredientesActivos(c, id);
        return new RenglonDiseno(id, texto(r.getString("Nombre")), categoria,
                "SOLIDO".equals(estado) ? "kg" : "LIQUIDO".equals(estado) ? "L" : null, dosis, 0f, comp,
                r.getInt("grado_proteccion"), r.getFloat("CE_1g_L"), r.getFloat("pH_1_Porciento"),
                r.getFloat("SolubilidadMax"), ia[0], ia[1], ia[2]);
    }

    /**
     * Húmicos, fúlvicos y silicio declarados como ingrediente activo, en fracción (misma regla que
     * {@code IngredienteActivoDAO.aportesOtrosPorInsumo}).
     */
    private static float[] aportesIngredientesActivos(Connection c, int idInsumo) throws SQLException {
        float hum = 0, ful = 0, si = 0;
        String sql = "SELECT iia.Concentracion, iia.Unidad, ca.aporta_a FROM insumo_ingrediente_activo iia "
                + "JOIN cat_ingrediente_activo ca ON ca.idIngredienteActivo = iia.idIngredienteActivo "
                + "WHERE iia.idInsumos = ? AND ca.aporta_a IS NOT NULL";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idInsumo);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    double conc = r.getBigDecimal(1) == null ? 0 : r.getBigDecimal(1).doubleValue();
                    String u = r.getString(2);
                    float frac = switch (u == null ? "" : u) {
                        case "porcentaje" -> (float) (conc / 100.0);
                        case "g_L" -> (float) (conc / 1000.0);
                        case "ppm" -> (float) (conc / 1_000_000.0);
                        default -> 0f;
                    };
                    switch (r.getString(3)) {
                        case "HUMICOS" -> hum += frac;
                        case "FULVICOS" -> ful += frac;
                        case "SILICIO" -> si += frac;
                        default -> {
                        }
                    }
                }
            }
        }
        return new float[]{hum, ful, si};
    }

    @Override
    public Map<Integer, Float> ultimosPrecios() throws SQLException {
        String sql = "SELECT i.idInsumos, i.precio FROM precioinsumos i "
                + "JOIN (SELECT idInsumos, MAX(fecha) AS ultima_fecha FROM precioinsumos GROUP BY idInsumos) ultimos "
                + "ON i.idInsumos = ultimos.idInsumos AND i.fecha = ultimos.ultima_fecha "
                + "JOIN insumos ins ON i.idInsumos = ins.idInsumos ORDER BY ins.idInsumos";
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
        String sql = "SELECT (nutrientes.N/100)*AP_D.Dosis, (nutrientes.P_elem/100)*AP_D.Dosis, "
                + "(nutrientes.K_elem/100)*AP_D.Dosis, (nutrientes.Ca_elem/100)*AP_D.Dosis, "
                + "(nutrientes.Mg_elem/100)*AP_D.Dosis, (nutrientes.S/100)*AP_D.Dosis, (nutrientes.Zn/100)*AP_D.Dosis, "
                + "(nutrientes.B/100)*AP_D.Dosis, (nutrientes.Fe/100)*AP_D.Dosis, (nutrientes.Cu/100)*AP_D.Dosis, "
                + "(nutrientes.Mn/100)*AP_D.Dosis, (nutrientes.Mo/100)*AP_D.Dosis, (nutrientes.Co/100)*AP_D.Dosis, "
                + "(nutrientes.Si/100)*AP_D.Dosis, (nutrientes.Humicos/100)*AP_D.Dosis, "
                + "(nutrientes.Fulvicos/100)*AP_D.Dosis, N1.UltimoPrecio*AP_D.Dosis "
                + "FROM aplicaciones "
                + "INNER JOIN aplicaciones_detalles AS AP_D ON AP_D.idAplicaciones=aplicaciones.idAplicaciones "
                + "INNER JOIN insumos ON AP_D.idInsumos=insumos.idInsumos "
                + "LEFT JOIN nutrientes ON nutrientes.idInsumos=insumos.idInsumos "
                + "INNER JOIN (SELECT CON2.idInsumos, CON2.Nombre, CON1.UltimaFecha, CON2.precio AS UltimoPrecio "
                + "FROM (SELECT PI.idInsumos, MAX(PI.fecha) AS UltimaFecha FROM precioinsumos PI GROUP BY PI.idInsumos) "
                + "AS CON1 INNER JOIN (SELECT I.idInsumos, I.Nombre, PI.fecha, PI.precio FROM insumos AS I "
                + "INNER JOIN precioinsumos AS PI ON I.idInsumos = PI.idInsumos) AS CON2 "
                + "WHERE CON1.idInsumos=CON2.idInsumos AND CON1.UltimaFecha=CON2.fecha) AS N1 "
                + "ON N1.idInsumos=AP_D.idInsumos "
                + "INNER JOIN (SELECT aplicaciones.idAplicaciones IDAP FROM balancenutrientes INNER JOIN aplicaciones "
                + "ON aplicaciones.idBalanceNutrientes=balancenutrientes.idBalanceNutrientes) AS BalNut "
                + "ON aplicaciones.idAplicaciones=BalNut.IDAP "
                + "WHERE aplicaciones.idPrograma=? ORDER BY aplicaciones.idAplicaciones, insumos.Nombre";
        List<CalculadoraAplicacion.AporteRenglon> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idPrograma);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new CalculadoraAplicacion.AporteRenglon(new Elementos(r.getFloat(1), r.getFloat(2),
                            r.getFloat(3), r.getFloat(4), r.getFloat(5), r.getFloat(6), r.getFloat(7), r.getFloat(8),
                            r.getFloat(9), r.getFloat(10), r.getFloat(11), r.getFloat(12), r.getFloat(13),
                            r.getFloat(14), r.getFloat(15), r.getFloat(16)), r.getFloat(17)));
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

    private static String texto(String s) {
        return s == null ? "" : s;
    }
}
