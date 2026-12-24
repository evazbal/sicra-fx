package mx.sicra.core.eventos;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.gastos.ConceptoGasto;

/** {@link EventosRepositorio} sobre MySQL. */
public class EventosDAO implements EventosRepositorio {

    /** Último precio de {@code d.idInsumos}: fecha más reciente; empate → registro más reciente (como el selector). */
    private static final String ULTIMO_PRECIO_ID = "(SELECT y.idPrecioInsumos FROM precioinsumos y "
            + "WHERE y.idInsumos = d.idInsumos ORDER BY y.fecha DESC, y.idPrecioInsumos DESC LIMIT 1)";

    private static final String SELECT = "SELECT am.idActividadMelga, am.idMelga, am.FechaActividad, am.idActividades, "
            + "a.NombreActividad, IFNULL(am.Boleta, 0), IFNULL(am.Observaciones, ''), am.Status "
            + "FROM actividadmelgas am JOIN actividades a ON a.idActividades = am.idActividades WHERE ";

    private final ProveedorConexion conexiones;

    public EventosDAO() {
        this(ProveedorConexion.POOL);
    }

    public EventosDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<ActividadMelga> actividades(int idMelga) throws SQLException {
        return leer("am.idMelga = ? ORDER BY am.FechaActividad, am.idActividadMelga", idMelga);
    }

    @Override
    public Optional<ActividadMelga> actividad(int id) throws SQLException {
        return leer("am.idActividadMelga = ?", id).stream().findFirst();
    }

    private List<ActividadMelga> leer(String filtro, int p) throws SQLException {
        List<ActividadMelga> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(SELECT + filtro)) {
            ps.setInt(1, p);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Date f = r.getDate(3);
                    l.add(new ActividadMelga(r.getInt(1), r.getInt(2), f == null ? null : f.toLocalDate(), r.getInt(4),
                            r.getString(5), r.getInt(6), r.getString(7), r.getInt(8)));
                }
            }
        }
        return l;
    }

    @Override
    public CapturaActividad captura(int id) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return captura(c, id);
        }
    }

    static CapturaActividad captura(Connection c, int id) throws SQLException {
        List<RenglonPersona> personas = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT mo.idManoObraActividad, mo.idEmpleado, "
                + "IFNULL(p.Nombre, ''), mo.idInsumos, IFNULL(s.Nombre, ''), mo.idPrecioInsumos, IFNULL(pr.precio, 0), "
                + "IFNULL(mo.UnidadesRealizadas, 0), IFNULL(mo.EsXTarea, 0) FROM manoobraactividad mo "
                + "LEFT JOIN personal p ON p.idEmpleado = mo.idEmpleado "
                + "LEFT JOIN insumos s ON s.idInsumos = mo.idInsumos "
                + "LEFT JOIN precioinsumos pr ON pr.idPrecioInsumos = mo.idPrecioInsumos "
                + "WHERE mo.idActividadMelga = ? ORDER BY p.Nombre, mo.idManoObraActividad")) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    personas.add(new RenglonPersona(r.getInt(1), r.getInt(2), r.getString(3), r.getInt(4),
                            r.getString(5), r.getInt(6), r.getDouble(7), r.getDouble(8), r.getInt(9) == 1));
                }
            }
        }
        List<RenglonInsumoCampo> manuales = new ArrayList<>();
        Map<Integer, List<RenglonInsumoCampo>> porAplicacion = new LinkedHashMap<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT ia.idInsumosActividad, ia.idInsumos, "
                + "IFNULL(i.Nombre, ''), IFNULL(u.Abreviatura, ''), ia.idPrecio, IFNULL(pr.precio, 0), "
                + "IFNULL(ia.Cantidad, 0), IFNULL(ia.UnidadesAplicadas, 0), IFNULL(ia.IdAplicacion, 0) "
                + "FROM insumosactividad ia LEFT JOIN insumos i ON i.idInsumos = ia.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "LEFT JOIN precioinsumos pr ON pr.idPrecioInsumos = ia.idPrecio "
                + "WHERE ia.idActividadMelga = ? ORDER BY i.Nombre, ia.idInsumosActividad")) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    RenglonInsumoCampo x = new RenglonInsumoCampo(r.getInt(1), r.getInt(2), r.getString(3),
                            r.getString(4), r.getInt(5), r.getDouble(6), r.getDouble(7), r.getDouble(8), r.getInt(9));
                    if (x.deAplicacion()) {
                        porAplicacion.computeIfAbsent(x.idAplicacion(), k -> new ArrayList<>()).add(x);
                    } else {
                        manuales.add(x);
                    }
                }
            }
        }
        List<RenglonAplicacion> aplicaciones = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT aa.idAplicacionesActividades, aa.idAplicaciones, "
                + "IFNULL(ap.Descripcion, ''), IFNULL(aa.UnidadesAplicadas, 0), IFNULL(aa.Costo, 0) "
                + "FROM aplicacionesactividades aa LEFT JOIN aplicaciones ap ON ap.idAplicaciones = aa.idAplicaciones "
                + "WHERE aa.idActividadMelga = ? ORDER BY aa.idAplicacionesActividades")) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    aplicaciones.add(new RenglonAplicacion(r.getInt(1), r.getInt(2), r.getString(3), r.getDouble(4),
                            r.getDouble(5), porAplicacion.getOrDefault(r.getInt(2), List.of())));
                }
            }
        }
        return new CapturaActividad(personas, manuales, aplicaciones);
    }

    @Override
    public Optional<ConceptoGasto> concepto(int idActividad) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT a.idActividades, a.NombreActividad, a.StatusActivo = 1 AND k.StatusActivo = 1, k.Distribuible = 1 "
                + "FROM actividades a JOIN catinversion k ON k.idCatInversion = a.idCatInversion "
                + "WHERE a.idActividades = ?")) {
            ps.setInt(1, idActividad);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new ConceptoGasto(rs.getInt(1), rs.getString(2), rs.getBoolean(3),
                        rs.getBoolean(4))) : Optional.empty();
            }
        }
    }

    @Override
    public List<RenglonInsumoCampo> insumosDeAplicacion(int idAplicacion, double unidades) throws SQLException {
        String sql = "SELECT d.idInsumos, IFNULL(i.Nombre, ''), IFNULL(u.Abreviatura, ''), x.idPrecioInsumos, "
                + "x.precio, IFNULL(d.Dosis, 0) FROM aplicaciones_detalles d "
                + "LEFT JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "LEFT JOIN precioinsumos x ON x.idPrecioInsumos = " + ULTIMO_PRECIO_ID + " "
                + "WHERE d.idAplicaciones = ? ORDER BY i.Nombre, d.idAplicaciones_Detalles";
        List<RenglonInsumoCampo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idAplicacion);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    // Sin precio: idPrecio 0 (el servicio lo rechaza; el insumo necesita un precio para costearse).
                    l.add(new RenglonInsumoCampo(0, r.getInt(1), r.getString(2), r.getString(3), r.getInt(4),
                            r.getDouble(5), r.getDouble(6), unidades, idAplicacion));
                }
            }
        }
        return l;
    }

    @Override
    public int siguienteBoleta() throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return siguienteBoleta(c);
        }
    }

    private static int siguienteBoleta(Connection c) throws SQLException {
        try (Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(Boleta), 0) + 1 FROM actividadmelgas")) {
            return rs.next() ? rs.getInt(1) : 1;
        }
    }

    private static boolean boletaUsada(Connection c, int boleta) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM actividadmelgas WHERE Boleta = ? LIMIT 1")) {
            ps.setInt(1, boleta);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    @Override
    public int[] crear(int idMelga, CabeceraActividad cab, CapturaActividad captura, boolean boletaSugerida)
            throws SQLException {
        Altas a = crearVarias(List.of(idMelga), cab, List.of(captura), boletaSugerida);
        return new int[]{a.ids().get(0), a.boleta()};
    }

    @Override
    public Altas crearVarias(List<Integer> idMelgas, CabeceraActividad cab, List<CapturaActividad> capturas,
            boolean boletaSugerida) throws SQLException {
        if (idMelgas.size() != capturas.size() || idMelgas.isEmpty()) {
            throw new IllegalArgumentException("Una captura por melga");
        }
        List<Integer> ids = new ArrayList<>();
        int[] usada = new int[1];
        enTransaccion(c -> {
            ids.clear();
            int boleta = cab.boleta();
            if (boletaSugerida && boletaUsada(c, boleta)) {
                boleta = siguienteBoleta(c);
            }
            usada[0] = boleta;
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO actividadmelgas (FechaActividad, idMelga, "
                    + "idActividades, Boleta, Observaciones, Status) VALUES (?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                for (int i = 0; i < idMelgas.size(); i++) {
                    ps.setDate(1, Date.valueOf(cab.fecha()));
                    ps.setInt(2, idMelgas.get(i));
                    ps.setInt(3, cab.idActividad());
                    ps.setInt(4, boleta);
                    ps.setString(5, cab.observaciones());
                    ps.setInt(6, cab.status());
                    ps.executeUpdate();
                    int id;
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        if (!k.next()) {
                            throw new SQLException("No se obtuvo el id de la actividad.");
                        }
                        id = k.getInt(1);
                    }
                    ids.add(id);
                    escribir(c, id, CapturaActividad.VACIA, capturas.get(i));
                }
            }
        });
        return new Altas(ids, usada[0]);
    }

    @Override
    public void actualizar(int id, CabeceraActividad cab, CapturaActividad captura) throws SQLException {
        enTransaccion(c -> {
            try (PreparedStatement ps = c.prepareStatement("UPDATE actividadmelgas SET FechaActividad = ?, "
                    + "idActividades = ?, Boleta = ?, Observaciones = ?, Status = ? WHERE idActividadMelga = ?")) {
                ps.setDate(1, Date.valueOf(cab.fecha()));
                ps.setInt(2, cab.idActividad());
                ps.setInt(3, cab.boleta());
                ps.setString(4, cab.observaciones());
                ps.setInt(5, cab.status());
                ps.setInt(6, id);
                if (ps.executeUpdate() == 0) {
                    throw new SQLException("La actividad " + id + " ya no existe.");
                }
            }
            escribir(c, id, captura(c, id), captura);
        });
    }

    /** Lleva los renglones guardados ({@code antes}) a {@code nueva}: bajas, cambios y altas por id. */
    static void escribir(Connection c, int id, CapturaActividad antes, CapturaActividad nueva) throws SQLException {
        // --- mano de obra
        Set<Integer> siguen = new HashSet<>();
        for (RenglonPersona p : nueva.personas()) {
            if (p.id() > 0) {
                siguen.add(p.id());
            }
        }
        for (RenglonPersona p : antes.personas()) {
            if (!siguen.contains(p.id())) {
                borrar(c, "DELETE FROM manoobraactividad WHERE idManoObraActividad = ? AND idActividadMelga = ?",
                        p.id(), id);
            }
        }
        for (RenglonPersona p : nueva.personas()) {
            String sql = p.id() > 0
                    ? "UPDATE manoobraactividad SET idEmpleado = ?, idInsumos = ?, idPrecioInsumos = ?, "
                            + "UnidadesRealizadas = ?, EsXTarea = ? WHERE idManoObraActividad = ? AND idActividadMelga = ?"
                    : "INSERT INTO manoobraactividad (idEmpleado, idInsumos, idPrecioInsumos, UnidadesRealizadas, "
                            + "EsXTarea, idActividadMelga) VALUES (?,?,?,?,?,?)";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, p.idEmpleado());
                ps.setInt(2, p.idSalario());
                ps.setInt(3, p.idPrecio());
                ps.setDouble(4, p.unidades());
                ps.setInt(5, p.porTarea() ? 1 : 0);
                if (p.id() > 0) {
                    ps.setInt(6, p.id());
                    ps.setInt(7, id);
                } else {
                    ps.setInt(6, id);
                }
                ps.executeUpdate();
            }
        }
        // --- aplicaciones (y sus insumos)
        Set<Integer> aplSiguen = new HashSet<>();
        for (RenglonAplicacion a : nueva.aplicaciones()) {
            if (a.id() > 0) {
                aplSiguen.add(a.id());
            }
        }
        for (RenglonAplicacion a : antes.aplicaciones()) {
            if (!aplSiguen.contains(a.id())) {
                borrar(c, "DELETE FROM insumosactividad WHERE IdAplicacion = ? AND idActividadMelga = ?",
                        a.idAplicacion(), id);
                borrar(c, "DELETE FROM aplicacionesactividades WHERE idAplicacionesActividades = ? "
                        + "AND idActividadMelga = ?", a.id(), id);
            }
        }
        List<RenglonInsumoCampo> insumosNuevos = new ArrayList<>(nueva.insumos());
        for (RenglonAplicacion a : nueva.aplicaciones()) {
            if (a.id() > 0) {
                try (PreparedStatement ps = c.prepareStatement("UPDATE aplicacionesactividades SET UnidadesAplicadas = ? "
                        + "WHERE idAplicacionesActividades = ? AND idActividadMelga = ?")) {
                    ps.setDouble(1, a.unidades());
                    ps.setInt(2, a.id());
                    ps.setInt(3, id);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("UPDATE insumosactividad SET UnidadesAplicadas = ? "
                        + "WHERE IdAplicacion = ? AND idActividadMelga = ?")) {
                    ps.setDouble(1, a.unidades());
                    ps.setInt(2, a.idAplicacion());
                    ps.setInt(3, id);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO aplicacionesactividades "
                        + "(idActividadMelga, idAplicaciones, UnidadesAplicadas, Costo) VALUES (?,?,?,?)")) {
                    ps.setInt(1, id);
                    ps.setInt(2, a.idAplicacion());
                    ps.setDouble(3, a.unidades());
                    ps.setDouble(4, a.costo());
                    ps.executeUpdate();
                }
                insumosNuevos.addAll(a.insumos());
            }
        }
        // --- insumos a mano (los de aplicaciones guardadas se llevan arriba)
        Set<Integer> insSiguen = new HashSet<>();
        for (RenglonInsumoCampo i : nueva.insumos()) {
            if (i.id() > 0) {
                insSiguen.add(i.id());
            }
        }
        for (RenglonInsumoCampo i : antes.insumos()) {
            if (!insSiguen.contains(i.id())) {
                borrar(c, "DELETE FROM insumosactividad WHERE idInsumosActividad = ? AND idActividadMelga = ?",
                        i.id(), id);
            }
        }
        for (RenglonInsumoCampo i : insumosNuevos) {
            String sql = i.id() > 0
                    ? "UPDATE insumosactividad SET idInsumos = ?, idPrecio = ?, Cantidad = ?, UnidadesAplicadas = ?, "
                            + "IdAplicacion = ? WHERE idInsumosActividad = ? AND idActividadMelga = ?"
                    : "INSERT INTO insumosactividad (idInsumos, idPrecio, Cantidad, UnidadesAplicadas, IdAplicacion, "
                            + "idActividadMelga) VALUES (?,?,?,?,?,?)";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, i.idInsumo());
                ps.setInt(2, i.idPrecio());
                ps.setDouble(3, i.cantidad());
                ps.setDouble(4, i.fraccion());
                ps.setInt(5, i.idAplicacion());
                if (i.id() > 0) {
                    ps.setInt(6, i.id());
                    ps.setInt(7, id);
                } else {
                    ps.setInt(6, id);
                }
                ps.executeUpdate();
            }
        }
    }

    private static void borrar(Connection c, String sql, int a, int b) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, a);
            ps.setInt(2, b);
            ps.executeUpdate();
        }
    }

    @Override
    public void eliminar(int id) throws SQLException {
        enTransaccion(c -> {
            for (String t : new String[]{"insumosactividad", "manoobraactividad", "aplicacionesactividades",
                "actividadmelgas"}) {
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + t + " WHERE idActividadMelga = ?")) {
                    ps.setInt(1, id);
                    ps.executeUpdate();
                }
            }
        });
    }

    @Override
    public int eliminarPorBoleta(int boleta) throws SQLException {
        int[] n = new int[1];
        enTransaccion(c -> {
            for (String t : new String[]{"insumosactividad", "manoobraactividad", "aplicacionesactividades"}) {
                try (PreparedStatement ps = c.prepareStatement("DELETE x FROM " + t + " x JOIN actividadmelgas am "
                        + "ON am.idActividadMelga = x.idActividadMelga WHERE am.Boleta = ?")) {
                    ps.setInt(1, boleta);
                    ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM actividadmelgas WHERE Boleta = ?")) {
                ps.setInt(1, boleta);
                n[0] = ps.executeUpdate();
            }
        });
        return n[0];
    }

    @Override
    public int mover(List<Integer> ids, int idMelga) throws SQLException {
        if (ids.isEmpty()) {
            return 0;
        }
        String marcas = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE actividadmelgas SET idMelga = ? WHERE idActividadMelga IN (" + marcas + ")")) {
            ps.setInt(1, idMelga);
            for (int i = 0; i < ids.size(); i++) {
                ps.setInt(i + 2, ids.get(i));
            }
            return ps.executeUpdate();
        }
    }

    private interface Trabajo {
        void en(Connection c) throws SQLException;
    }

    private void enTransaccion(Trabajo t) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            if (!c.getAutoCommit()) {
                t.en(c);   // ya en la transacción de quien llama (p. ej. validar un reporte del móvil): él la cierra
                return;
            }
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                t.en(c);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }
}
