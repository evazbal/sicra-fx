package mx.sicra.core.requisicion;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;

public class CalculoCompraDAO implements CalculoCompraRepositorio {

    private final ProveedorConexion conexiones;

    public CalculoCompraDAO() {
        this(ProveedorConexion.POOL);
    }

    public CalculoCompraDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    private static String marcas(int n) {
        return String.join(",", Collections.nCopies(n, "?"));
    }

    @Override
    public Map<Integer, Double> requerido(Map<Integer, Double> unidades) throws SQLException {
        Map<Integer, Double> directo = new LinkedHashMap<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT idAplicaciones, "
                + "idInsumos, Dosis FROM aplicaciones_detalles WHERE idAplicaciones IN (" + marcas(unidades.size())
                + ") ORDER BY idAplicaciones_Detalles")) {
            int k = 1;
            for (int id : unidades.keySet()) {
                ps.setInt(k++, id);
            }
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    directo.merge(r.getInt(2), r.getDouble(3) * unidades.getOrDefault(r.getInt(1), 0.0),
                            Double::sum);
                }
            }
        }
        return directo;
    }

    @Override
    public Map<Integer, InsumoCompra> insumos(Collection<Integer> ids, int idAlmacen) throws SQLException {
        Map<Integer, InsumoCompra> m = new HashMap<>();
        if (ids.isEmpty()) {
            return m;
        }
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT i.idInsumos, "
                + "COALESCE(i.Nombre, ''), COALESCE(i.Fabricante, ''), COALESCE(u.Clave, ''), COALESCE(i.Densidad, 0), "
                + "COALESCE(i.es_mezcla, 0), COALESCE((SELECT ia.Existencia FROM inventario_almacen ia "
                + "WHERE ia.idInsumos = i.idInsumos AND ia.idAlmacen = ? LIMIT 1), 0), "
                + "(SELECT p.precio FROM precioinsumos p WHERE p.idInsumos = i.idInsumos "
                + "ORDER BY p.fecha DESC, p.idPrecioInsumos DESC LIMIT 1) "
                + "FROM insumos i LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "WHERE i.idInsumos IN (" + marcas(ids.size()) + ")")) {
            int k = 1;
            ps.setInt(k++, idAlmacen);
            for (int id : ids) {
                ps.setInt(k++, id);
            }
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    double p = r.getDouble(8);
                    Double precio = r.wasNull() ? null : p;
                    m.put(r.getInt(1), new InsumoCompra(r.getInt(1), r.getString(2), r.getString(3), r.getString(4),
                            r.getDouble(5), r.getInt(6) == 1, r.getDouble(7), precio));
                }
            }
        }
        return m;
    }

    @Override
    public List<ComponenteReceta> receta(int idMezcla) throws SQLException {
        List<ComponenteReceta> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT "
                + "c.idInsumoComponente, COALESCE(i.Nombre, ''), c.cantidad, COALESCE(u.Clave, '') "
                + "FROM cat_mezcla_componente c JOIN insumos i ON i.idInsumos = c.idInsumoComponente "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = "
                + "CASE WHEN c.idUnidadMedida > 0 THEN c.idUnidadMedida ELSE i.idUnidadMedida END "
                + "WHERE c.idInsumoMezcla = ? ORDER BY c.orden, c.idMezclaComponente")) {
            ps.setInt(1, idMezcla);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new ComponenteReceta(r.getInt(1), r.getString(2), r.getDouble(3), r.getString(4)));
                }
            }
        }
        return l;
    }
}
