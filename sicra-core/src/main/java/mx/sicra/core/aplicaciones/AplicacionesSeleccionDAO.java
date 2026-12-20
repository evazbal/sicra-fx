package mx.sicra.core.aplicaciones;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * {@link AplicacionesSeleccionRepositorio} sobre MySQL. El costo es Σ dosis × ÚLTIMO precio de cada insumo, con UN
 * solo precio por insumo: fecha más reciente y, si hay empate, el registro más reciente. (El selector anterior unía
 * por la fecha máxima y, con dos precios en esa fecha, sumaba la dosis dos veces.)
 */
public class AplicacionesSeleccionDAO implements AplicacionesSeleccionRepositorio {

    /** Último precio de {@code d.idInsumos}. */
    static final String ULTIMO_PRECIO = "(SELECT y.precio FROM precioinsumos y WHERE y.idInsumos = d.idInsumos "
            + "ORDER BY y.fecha DESC, y.idPrecioInsumos DESC LIMIT 1)";

    private final ProveedorConexion conexiones;

    public AplicacionesSeleccionDAO() {
        this(ProveedorConexion.POOL);
    }

    public AplicacionesSeleccionDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<AplicacionElegible> listar(int idPrograma) throws SQLException {
        String sql = "SELECT a.idAplicaciones, COALESCE(a.Descripcion, ''), a.Fecha, COALESCE(a.etapa_objetivo, ''), "
                + "COUNT(x.idInsumos), COALESCE(SUM(x.precio IS NULL AND x.idInsumos IS NOT NULL), 0), "
                + "COALESCE(SUM(x.Dosis * x.precio), 0) "
                + "FROM aplicaciones a LEFT JOIN (SELECT d.idAplicaciones, d.idInsumos, d.Dosis, " + ULTIMO_PRECIO
                + " AS precio FROM aplicaciones_detalles d JOIN aplicaciones b ON b.idAplicaciones = d.idAplicaciones "
                + "WHERE b.idPrograma = ?) x ON x.idAplicaciones = a.idAplicaciones "
                + "WHERE a.idPrograma = ? GROUP BY a.idAplicaciones, a.Descripcion, a.Fecha, a.etapa_objetivo "
                + "ORDER BY a.Fecha, a.idAplicaciones";
        List<AplicacionElegible> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idPrograma);
            ps.setInt(2, idPrograma);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Date f = r.getDate(3);
                    l.add(new AplicacionElegible(r.getInt(1), r.getString(2), f == null ? null : f.toLocalDate(),
                            r.getString(4), r.getInt(5), r.getInt(6), r.getDouble(7)));
                }
            }
        }
        return l;
    }

    @Override
    public List<InsumoDeAplicacion> insumos(int idAplicacion) throws SQLException {
        String sql = "SELECT d.idInsumos, COALESCE(i.Nombre, ''), COALESCE(d.Dosis, 0), COALESCE(u.Abreviatura, ''), "
                + ULTIMO_PRECIO + " FROM aplicaciones_detalles d LEFT JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "WHERE d.idAplicaciones = ? ORDER BY d.idAplicaciones_Detalles";
        List<InsumoDeAplicacion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idAplicacion);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    double p = r.getDouble(5);
                    l.add(new InsumoDeAplicacion(r.getInt(1), r.getString(2), r.getDouble(3), r.getString(4),
                            r.wasNull() ? null : p));
                }
            }
        }
        return l;
    }
}
