package mx.sicra.core.insumos.precios;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.insumos.catalogo.InsumosCatalogoDAO;

/** Precios de insumos en MySQL ({@code precioinsumos}). */
public class PreciosDAO implements PreciosRepositorio {

    /** Cuántos registros usan el precio {@code p.idPrecioInsumos}. */
    static final String USOS = "((SELECT COUNT(*) FROM insumosactividad x WHERE x.idPrecio = p.idPrecioInsumos)"
            + " + (SELECT COUNT(*) FROM manoobraactividad x WHERE x.idPrecioInsumos = p.idPrecioInsumos)"
            + " + (SELECT COUNT(*) FROM manoobra_distribuible x WHERE x.idPrecioInsumos = p.idPrecioInsumos)"
            + " + (SELECT COUNT(*) FROM movil_reporte_insumo x WHERE x.idPrecio = p.idPrecioInsumos)"
            + " + (SELECT COUNT(*) FROM movil_reporte_personal x WHERE x.idPrecioInsumos = p.idPrecioInsumos))";

    private static final String REPETIDO = "(SELECT COUNT(*) FROM precioinsumos q WHERE q.idInsumos = p.idInsumos "
            + "AND q.fecha = p.fecha AND q.idPrecioInsumos <> p.idPrecioInsumos) > 0";

    private final ProveedorConexion conexiones;

    public PreciosDAO() {
        this(ProveedorConexion.POOL);
    }

    public PreciosDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<InsumoConPrecio> insumos() throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre, i.Fabricante, COALESCE(u.Clave, ''), COALESCE(i.es_mezcla, 0), "
                + "(SELECT p.precio FROM precioinsumos p WHERE p.idInsumos = i.idInsumos "
                + "  ORDER BY p.fecha DESC, p.idPrecioInsumos DESC LIMIT 1), "
                + "(SELECT MAX(p.fecha) FROM precioinsumos p WHERE p.idInsumos = i.idInsumos), "
                + "(SELECT COUNT(*) FROM (SELECT p.idInsumos FROM precioinsumos p GROUP BY p.idInsumos, p.fecha "
                + "  HAVING COUNT(*) > 1) r WHERE r.idInsumos = i.idInsumos) "
                + "FROM insumos i LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "WHERE i.Status = 1 ORDER BY i.Nombre";
        List<InsumoConPrecio> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); Statement s = c.createStatement(); ResultSet r = s.executeQuery(sql)) {
            while (r.next()) {
                float precio = r.getFloat(6);
                Double ultimo = r.wasNull() ? null : Double.parseDouble(Float.toString(precio));
                Date f = r.getDate(7);
                l.add(new InsumoConPrecio(r.getInt(1), texto(r.getString(2)), texto(r.getString(3)),
                        texto(r.getString(4)), r.getInt(5) == 1, ultimo, f == null ? null : f.toLocalDate(),
                        r.getInt(8)));
            }
        }
        return l;
    }

    @Override
    public List<PrecioRegistrado> precios(int idInsumo) throws SQLException {
        return consultar("p.idInsumos = ? ORDER BY p.fecha DESC, p.idPrecioInsumos DESC", idInsumo);
    }

    @Override
    public Optional<PrecioRegistrado> precio(int idPrecio) throws SQLException {
        return consultar("p.idPrecioInsumos = ?", idPrecio).stream().findFirst();
    }

    @Override
    public int insumoDelPrecio(int idPrecio) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idInsumos FROM precioinsumos WHERE idPrecioInsumos = ?")) {
            ps.setInt(1, idPrecio);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? r.getInt(1) : 0;
            }
        }
    }

    @Override
    public boolean esMezcla(int idInsumo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT COALESCE(es_mezcla, 0) FROM insumos WHERE idInsumos = ?")) {
            ps.setInt(1, idInsumo);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() && r.getInt(1) == 1;
            }
        }
    }

    @Override
    public Optional<PrecioRegistrado> precioEnFecha(int idInsumo, LocalDate fecha, int excluirId) throws SQLException {
        return consultar("p.idInsumos = ? AND p.fecha = ? AND p.idPrecioInsumos <> ? ORDER BY p.idPrecioInsumos DESC",
                idInsumo, Date.valueOf(fecha), excluirId).stream().findFirst();
    }

    @Override
    public int alta(int idInsumo, LocalDate fecha, double precio) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO precioinsumos (idInsumos, fecha, precio) VALUES (?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idInsumo);
            ps.setDate(2, Date.valueOf(fecha));
            ps.setFloat(3, (float) precio);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                return k.next() ? k.getInt(1) : 0;
            }
        }
    }

    @Override
    public void actualizar(int idPrecio, LocalDate fecha, double precio) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE precioinsumos SET fecha = ?, precio = ? WHERE idPrecioInsumos = ?")) {
            ps.setDate(1, Date.valueOf(fecha));
            ps.setFloat(2, (float) precio);
            ps.setInt(3, idPrecio);
            ps.executeUpdate();
        }
    }

    @Override
    public void borrar(int idPrecio) throws SQLException {
        // La condición de uso va en la propia sentencia: si algo lo usó entre la consulta y el borrado, no se borra.
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "DELETE p FROM precioinsumos p WHERE p.idPrecioInsumos = ? AND " + USOS + " = 0")) {
            ps.setInt(1, idPrecio);
            if (ps.executeUpdate() == 0) {
                throw new SQLException("El precio " + idPrecio + " no existe o ya está en uso");
            }
        }
    }

    @Override
    public int propagarAMezclas(int idInsumo) throws SQLException {
        return new InsumosCatalogoDAO(conexiones).propagarAMezclas(idInsumo);
    }

    private List<PrecioRegistrado> consultar(String donde, Object... params) throws SQLException {
        String sql = "SELECT p.idPrecioInsumos, p.fecha, p.precio, " + USOS + ", " + REPETIDO
                + " FROM precioinsumos p WHERE " + donde;
        List<PrecioRegistrado> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    // float → double sin arrastrar ruido binario (12.3f → 12.300000190734863)
                    double precio = Double.parseDouble(Float.toString(r.getFloat(3)));
                    l.add(new PrecioRegistrado(r.getInt(1), r.getDate(2).toLocalDate(), precio, r.getInt(4),
                            r.getInt(5) == 1));
                }
            }
        }
        return l;
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }
}
