package mx.sicra.core.personal;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * {@link PersonalRepositorio} sobre MySQL: {@code personal} (StatusActivo=1) con {@code grupotrabajo}, y
 * {@code insumos} (Categoria 'MANO DE OBRA', Status ≠ 0; NULL cuenta como activo) con su último
 * {@code precioinsumos} (fecha más reciente; empate → mayor idPrecioInsumos).
 */
public class PersonalDAO implements PersonalRepositorio {

    private final ProveedorConexion conexiones;

    public PersonalDAO() {
        this(ProveedorConexion.POOL);
    }

    public PersonalDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<Empleado> activos() throws SQLException {
        String sql = "SELECT p.idEmpleado, p.Nombre, p.IdGrupoTrabajo, COALESCE(g.Nombre, '') "
                + "FROM personal p LEFT JOIN grupotrabajo g ON g.IdGrupoTrabajo = p.IdGrupoTrabajo "
                + "WHERE p.StatusActivo = 1 ORDER BY p.Nombre, p.idEmpleado";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Empleado> l = new ArrayList<>();
            while (rs.next()) {
                l.add(new Empleado(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getString(4)));
            }
            return l;
        }
    }

    @Override
    public List<GrupoTrabajo> gruposConPersonal() throws SQLException {
        String sql = "SELECT g.IdGrupoTrabajo, g.Nombre FROM grupotrabajo g WHERE EXISTS (SELECT 1 FROM personal p "
                + "WHERE p.IdGrupoTrabajo = g.IdGrupoTrabajo AND p.StatusActivo = 1) ORDER BY g.Nombre";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<GrupoTrabajo> l = new ArrayList<>();
            while (rs.next()) {
                l.add(new GrupoTrabajo(rs.getInt(1), rs.getString(2)));
            }
            return l;
        }
    }

    @Override
    public List<Salario> salarios() throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre, x.idPrecioInsumos, x.precio, x.fecha FROM insumos i "
                + "JOIN precioinsumos x ON x.idPrecioInsumos = (SELECT y.idPrecioInsumos FROM precioinsumos y "
                + "  WHERE y.idInsumos = i.idInsumos ORDER BY y.fecha DESC, y.idPrecioInsumos DESC LIMIT 1) "
                + "WHERE i.Categoria = 'MANO DE OBRA' AND COALESCE(i.Status, 1) <> 0 ORDER BY i.Nombre";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<Salario> l = new ArrayList<>();
            while (rs.next()) {
                java.sql.Date f = rs.getDate(5);
                l.add(new Salario(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getDouble(4),
                        f == null ? null : f.toLocalDate()));
            }
            return l;
        }
    }
}
