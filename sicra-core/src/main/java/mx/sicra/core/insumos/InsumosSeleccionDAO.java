package mx.sicra.core.insumos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * {@link InsumosSeleccionRepositorio} sobre MySQL: {@code insumos} (Status=1) con su unidad
 * ({@code cat_unidad_insumo}), su ÚLTIMO {@code precioinsumos} (fecha más reciente; empate → mayor id; LEFT JOIN:
 * los que no tienen precio también salen) y la existencia de {@code inventario_almacen} del almacén pedido, o
 * la suma de los almacenes activos de la empresa, o {@code insumos.Existencia}. Con parámetros.
 */
public class InsumosSeleccionDAO implements InsumosSeleccionRepositorio {

    private final ProveedorConexion conexiones;

    public InsumosSeleccionDAO() {
        this(ProveedorConexion.POOL);
    }

    public InsumosSeleccionDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<InsumoElegible> listar(ConsultaInsumos q) throws SQLException {
        List<Object> p = new ArrayList<>();
        String existencia;
        if (q.idAlmacen() > 0) {
            existencia = "COALESCE((SELECT ia.Existencia FROM inventario_almacen ia WHERE ia.idInsumos = i.idInsumos "
                    + "AND ia.idAlmacen = ?), 0)";
            p.add(q.idAlmacen());
        } else if (q.idEmpresa() > 0) {
            existencia = "COALESCE((SELECT SUM(ia.Existencia) FROM inventario_almacen ia JOIN almacenes al "
                    + "ON al.idAlmacen = ia.idAlmacen WHERE ia.idInsumos = i.idInsumos AND al.idEmpresa = ? "
                    + "AND al.Activo = 1), 0)";
            p.add(q.idEmpresa());
        } else {
            existencia = "COALESCE(i.Existencia, 0)";
        }
        StringBuilder sql = new StringBuilder("SELECT i.idInsumos, i.Nombre, COALESCE(i.Categoria, ''), "
                + "COALESCE(i.Fabricante, ''), " + existencia + ", COALESCE(u.Abreviatura, ''), "
                + "x.idPrecioInsumos, x.precio FROM insumos i "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "LEFT JOIN precioinsumos x ON x.idPrecioInsumos = (SELECT y.idPrecioInsumos FROM precioinsumos y "
                + "  WHERE y.idInsumos = i.idInsumos ORDER BY y.fecha DESC, y.idPrecioInsumos DESC LIMIT 1) "
                + "WHERE i.Status = 1 ");
        if (!q.categorias().isEmpty()) {
            sql.append("AND i.Categoria IN (").append("?,".repeat(q.categorias().size() - 1)).append("?) ");
            p.addAll(q.categorias());
        }
        sql.append("ORDER BY i.Nombre, i.idInsumos");
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql.toString())) {
            for (int k = 0; k < p.size(); k++) {
                ps.setObject(k + 1, p.get(k));
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<InsumoElegible> l = new ArrayList<>();
                while (rs.next()) {
                    int idPrecio = rs.getInt(7);
                    boolean sinPrecio = rs.wasNull();
                    double precio = rs.getDouble(8);
                    InsumoElegible ins = new InsumoElegible(rs.getInt(1), rs.getString(2), rs.getString(3),
                            rs.getString(4), rs.getDouble(5), rs.getString(6),
                            sinPrecio ? null : idPrecio, sinPrecio ? null : precio);
                    if (!q.soloConExistencia() || ins.existencia() > 0) {
                        l.add(ins);
                    }
                }
                return l;
            }
        }
    }

    @Override
    public List<Almacen> almacenes(int idEmpresa) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idAlmacen, Nombre FROM almacenes WHERE idEmpresa = ? AND Activo = 1 ORDER BY Nombre")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                List<Almacen> l = new ArrayList<>();
                while (rs.next()) {
                    l.add(new Almacen(rs.getInt(1), rs.getString(2)));
                }
                return l;
            }
        }
    }
}
