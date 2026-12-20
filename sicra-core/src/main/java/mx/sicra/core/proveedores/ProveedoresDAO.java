package mx.sicra.core.proveedores;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/** {@link ProveedoresRepositorio} sobre MySQL (tabla {@code proveedor}, V240: Activo, RFC, Notas). */
public class ProveedoresDAO implements ProveedoresRepositorio {

    private static final String SELECT = "SELECT p.idProveedor, p.RazonSocial, p.RFC, p.Direccion, p.TelOficina1, "
            + "p.TelOficina2, p.CorreoEmpresa, p.Contacto, p.TelContacto, p.CorreoContacto, p.Notas, p.Activo, "
            + "(SELECT COUNT(*) FROM entradaalmacen e WHERE e.idProveedor = p.idProveedor), "
            + "(SELECT COUNT(*) FROM devolucionproveedor d WHERE d.idProveedor = p.idProveedor), "
            + "(SELECT COUNT(*) FROM combustibles c WHERE c.IdProveedor = p.idProveedor), "
            + "GREATEST(COALESCE((SELECT MAX(m.FechaMov) FROM entradaalmacen e JOIN movalmacen m "
            + "  ON m.idMovAlmacen = e.idMovAlmacen WHERE e.idProveedor = p.idProveedor), '1000-01-01'), "
            + "  COALESCE((SELECT MAX(d.FechaMov) FROM devolucionproveedor d WHERE d.idProveedor = p.idProveedor), "
            + "  '1000-01-01')) "
            + "FROM proveedor p ";

    private final ProveedorConexion conexiones;

    public ProveedoresDAO() {
        this(ProveedorConexion.POOL);
    }

    public ProveedoresDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<FichaProveedor> listar() throws SQLException {
        return consultar(SELECT + "ORDER BY p.RazonSocial, p.idProveedor");
    }

    @Override
    public Optional<FichaProveedor> buscar(int id) throws SQLException {
        return consultar(SELECT + "WHERE p.idProveedor = ?", id).stream().findFirst();
    }

    @Override
    public Optional<FichaProveedor> buscarPorRazonSocial(String razonSocial) throws SQLException {
        return consultar(SELECT + "WHERE UPPER(TRIM(p.RazonSocial)) = UPPER(TRIM(?)) ORDER BY p.idProveedor",
                razonSocial).stream().findFirst();
    }

    @Override
    public Optional<FichaProveedor> buscarPorRfc(String rfc) throws SQLException {
        return consultar(SELECT + "WHERE UPPER(p.RFC) = UPPER(?) ORDER BY p.idProveedor", rfc).stream().findFirst();
    }

    @Override
    public int insertar(DatosProveedor d) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("INSERT INTO proveedor "
                + "(RazonSocial, RFC, Direccion, TelOficina1, TelOficina2, CorreoEmpresa, Contacto, TelContacto, "
                + "CorreoContacto, Notas, Activo) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)",
                Statement.RETURN_GENERATED_KEYS)) {
            poner(ps, d);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    @Override
    public void actualizar(int id, DatosProveedor d) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE proveedor SET "
                + "RazonSocial = ?, RFC = ?, Direccion = ?, TelOficina1 = ?, TelOficina2 = ?, CorreoEmpresa = ?, "
                + "Contacto = ?, TelContacto = ?, CorreoContacto = ?, Notas = ? WHERE idProveedor = ?")) {
            poner(ps, d);
            ps.setInt(11, id);
            ps.executeUpdate();
        }
    }

    @Override
    public void cambiarActivo(int id, boolean activo) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("UPDATE proveedor SET Activo = ? WHERE idProveedor = ?")) {
            ps.setInt(1, activo ? 1 : 0);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    @Override
    public void borrar(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("DELETE FROM proveedor WHERE idProveedor = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    /** Los opcionales de siempre van como '' (la pantalla Swing de respaldo falla con NULL). */
    private static void poner(PreparedStatement ps, DatosProveedor d) throws SQLException {
        ps.setString(1, d.razonSocial());
        ps.setString(2, d.rfc());
        ps.setString(3, vacio(d.direccion()));
        ps.setString(4, vacio(d.telOficina1()));
        ps.setString(5, vacio(d.telOficina2()));
        ps.setString(6, vacio(d.correoEmpresa()));
        ps.setString(7, vacio(d.contacto()));
        ps.setString(8, vacio(d.telContacto()));
        ps.setString(9, vacio(d.correoContacto()));
        ps.setString(10, d.notas());
    }

    private static String vacio(String s) {
        return s == null ? "" : s;
    }

    private List<FichaProveedor> consultar(String sql, Object... p) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < p.length; i++) {
                ps.setObject(i + 1, p[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<FichaProveedor> l = new ArrayList<>();
                while (rs.next()) {
                    DatosProveedor d = new DatosProveedor(rs.getString(2), rs.getString(3), t(rs, 4), t(rs, 5),
                            t(rs, 6), t(rs, 7), t(rs, 8), t(rs, 9), t(rs, 10), rs.getString(11));
                    Date f = rs.getDate(16);
                    l.add(new FichaProveedor(rs.getInt(1), d, rs.getInt(12) == 1, rs.getInt(13), rs.getInt(14),
                            rs.getInt(15), f == null || f.toLocalDate().getYear() < 1900 ? null : f.toLocalDate()));
                }
                return l;
            }
        }
    }

    private static String t(ResultSet rs, int i) throws SQLException {
        String s = rs.getString(i);
        return s == null ? "" : s;
    }
}
