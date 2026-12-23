package mx.sicra.core.ordentecnica;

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

public class OrdenTecnicaDAO implements OrdenTecnicaRepositorio {

    private static final String SELECT = "SELECT o.idordentecnica, o.IdLote, o.IdAplicacion, "
            + "COALESCE(a.Descripcion, ''), o.FechaAplicacion, COALESCE(o.NoTanques, 0), COALESCE(o.Observaciones, ''), "
            + "COALESCE(o.Melgas, ''), COALESCE(o.NoPlantas, 0) FROM ordentecnica o "
            + "LEFT JOIN aplicaciones a ON a.idAplicaciones = o.IdAplicacion WHERE ";

    private final ProveedorConexion conexiones;

    public OrdenTecnicaDAO() {
        this(ProveedorConexion.POOL);
    }

    public OrdenTecnicaDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<OrdenTecnica> ordenes(int idLote) throws SQLException {
        return leer("o.IdLote = ? ORDER BY o.idordentecnica DESC", idLote);
    }

    @Override
    public Optional<OrdenTecnica> orden(int folio) throws SQLException {
        return leer("o.idordentecnica = ?", folio).stream().findFirst();
    }

    @Override
    public List<OrdenDeEmpresa> ordenesDeLaEmpresa(int idEmpresa) throws SQLException {
        List<OrdenDeEmpresa> l = new ArrayList<>();
        String sql = SELECT.replace("FROM ordentecnica o ", ", COALESCE(l.NombreLote, '') FROM ordentecnica o "
                + "LEFT JOIN lotes l ON l.idLote = o.IdLote ")
                + "a.idEmpresa = ? ORDER BY o.idordentecnica DESC";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new OrdenDeEmpresa(fila(r), r.getString(10)));
                }
            }
        }
        return l;
    }

    @Override
    public boolean eliminar(int folio, int idEmpresa) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("DELETE o FROM ordentecnica o "
                + "JOIN aplicaciones a ON a.idAplicaciones = o.IdAplicacion "
                + "WHERE o.idordentecnica = ? AND a.idEmpresa = ?")) {
            ps.setInt(1, folio);
            ps.setInt(2, idEmpresa);
            return ps.executeUpdate() > 0;
        }
    }

    private static OrdenTecnica fila(ResultSet r) throws SQLException {
        Date f = r.getDate(5);
        return new OrdenTecnica(r.getInt(1), r.getInt(2), r.getInt(3), r.getString(4),
                f == null ? null : f.toLocalDate(), r.getDouble(6), r.getString(7), r.getString(8), r.getInt(9));
    }

    private List<OrdenTecnica> leer(String donde, int valor) throws SQLException {
        List<OrdenTecnica> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(SELECT + donde)) {
            ps.setInt(1, valor);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(fila(r));
                }
            }
        }
        return l;
    }

    @Override
    public boolean aplicacionDelLote(int idAplicacion, int idLote) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT 1 FROM aplicaciones a "
                + "JOIN lotes l ON l.idProgNut = a.idPrograma WHERE a.idAplicaciones = ? AND l.idLote = ?")) {
            ps.setInt(1, idAplicacion);
            ps.setInt(2, idLote);
            try (ResultSet r = ps.executeQuery()) {
                return r.next();
            }
        }
    }

    @Override
    public int crear(OrdenTecnica o) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("INSERT INTO ordentecnica "
                + "(IdLote, IdAplicacion, FechaAplicacion, NoTanques, Observaciones, Melgas, NoPlantas) "
                + "VALUES (?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, o.idLote());
            ps.setInt(2, o.idAplicacion());
            ps.setDate(3, Date.valueOf(o.fecha()));
            ps.setDouble(4, o.tanques());
            ps.setString(5, o.observaciones());
            ps.setString(6, o.melgas());
            ps.setInt(7, o.plantas());
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("No se obtuvo el folio de la orden técnica.");
                }
                return k.getInt(1);
            }
        }
    }
}
