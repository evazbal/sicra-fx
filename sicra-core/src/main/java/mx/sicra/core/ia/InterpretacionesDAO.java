package mx.sicra.core.ia;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;

public class InterpretacionesDAO implements InterpretacionesRepositorio {

    private final ProveedorConexion conexiones;

    public InterpretacionesDAO() {
        this(ProveedorConexion.POOL);
    }

    public InterpretacionesDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<InterpretacionGuardada> historial(TipoInterpretacion tipo, int idAnalisis) throws SQLException {
        List<InterpretacionGuardada> l = new ArrayList<>();
        String sql = "SELECT id, fecha_generacion, modelo, informe_base, interpretacion, prompt_clave, prompt_version "
                + "FROM bio_interpretacion_analisis WHERE tipo = ? AND id_analisis = ? "
                + "ORDER BY fecha_generacion DESC, id DESC";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, tipo.clave());
            ps.setInt(2, idAnalisis);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    Timestamp f = r.getTimestamp(2);
                    int pv = r.getInt(7);
                    Integer version = r.wasNull() ? null : pv;
                    l.add(new InterpretacionGuardada(r.getInt(1), f == null ? null : f.toLocalDateTime(),
                            r.getString(3), r.getString(4), r.getString(5), r.getString(6), version));
                }
            }
        }
        return l;
    }

    @Override
    public int guardar(TipoInterpretacion tipo, int idAnalisis, InterpretacionGuardada n) throws SQLException {
        String sql = "INSERT INTO bio_interpretacion_analisis (tipo, id_analisis, modelo, informe_base, interpretacion, "
                + "prompt_clave, prompt_version, fecha_generacion) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection c = conexiones.abrir();
                PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, tipo.clave());
            ps.setInt(2, idAnalisis);
            ps.setString(3, n.modelo());
            ps.setString(4, n.informeBase());
            ps.setString(5, n.texto());
            ps.setString(6, n.promptClave());
            if (n.promptVersion() == null) {
                ps.setNull(7, Types.INTEGER);
            } else {
                ps.setInt(7, n.promptVersion());
            }
            ps.setTimestamp(8, Timestamp.valueOf(n.fecha()));
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                return k.next() ? k.getInt(1) : 0;
            }
        }
    }
}
