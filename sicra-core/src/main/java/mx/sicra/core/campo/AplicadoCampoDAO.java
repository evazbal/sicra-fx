package mx.sicra.core.campo;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.nutricion.CalculadoraAplicacion;
import mx.sicra.core.nutricion.Elementos;

/**
 * Lo aplicado en campo desde las vistas de la BD (V244): {@code v_aporte_insumo_actividad} (lote) y
 * {@code v_aporte_insumo_actividad_melga} (melga, con el reparto de la melga a distribuir). Misma regla del aporte y
 * mismo redondeo que los reportes Jasper que leen esas vistas.
 */
public class AplicadoCampoDAO implements AplicadoCampoRepositorio {

    private static final String COLUMNAS = "V.FechaActividad, V.N, V.P, V.K, V.Ca, V.Mg, V.S, V.Zn, V.B, V.Fe, V.Cu, "
            + "V.Mn, V.Mo, V.Co, V.Si, V.Humicos, V.Fulvicos, V.Costo";

    private final ProveedorConexion conexiones;

    public AplicadoCampoDAO() {
        this(ProveedorConexion.POOL);
    }

    public AplicadoCampoDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<CalculadoraAplicacion.AporteFechado> aportesFechadosLote(int idLote) throws SQLException {
        return fechados("SELECT " + COLUMNAS + " FROM v_aporte_insumo_actividad V WHERE V.idLote = ? "
                + "ORDER BY V.FechaActividad, V.idInsumosActividad", idLote);
    }

    @Override
    public List<CalculadoraAplicacion.AporteFechado> aportesFechadosMelga(int idMelga) throws SQLException {
        return fechados("SELECT " + COLUMNAS + " FROM v_aporte_insumo_actividad_melga V WHERE V.idMelga = ? "
                + "ORDER BY V.FechaActividad, V.idInsumosActividad", idMelga);
    }

    @Override
    public List<DosisFechada> dosisPorFechaLote(int idLote) throws SQLException {
        String sql = "SELECT V.FechaActividad, ROUND(SUM(V.Dosis), 6) FROM v_aporte_insumo_actividad V "
                + "WHERE V.idLote = ? AND (V.N IS NOT NULL OR V.Humicos IS NOT NULL) "
                + "GROUP BY V.FechaActividad ORDER BY V.FechaActividad";
        List<DosisFechada> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idLote);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new DosisFechada(r.getDate(1).toLocalDate(), r.getDouble(2)));
                }
            }
        }
        return l;
    }

    @Override
    public BaseCampo baseLote(int idLote) throws SQLException {
        return base("SELECT Plantas, Superficie FROM v_lote_plantas WHERE idLote = ?", idLote);
    }

    @Override
    public BaseCampo baseMelga(int idMelga) throws SQLException {
        return base("SELECT NoPlantas, Superficie FROM melgas WHERE idMelga = ?", idMelga);
    }

    private List<CalculadoraAplicacion.AporteFechado> fechados(String sql, int id) throws SQLException {
        List<CalculadoraAplicacion.AporteFechado> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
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

    private BaseCampo base(String sql, int id) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? new BaseCampo(r.getDouble(1), r.getDouble(2)) : new BaseCampo(0, 0);
            }
        }
    }
}
