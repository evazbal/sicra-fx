package mx.sicra.core.melgas;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/** {@link MelgasSeleccionRepositorio} sobre MySQL: melgas con su lote, predio, ciclo y cultivo. Con parámetros. */
public class MelgasSeleccionDAO implements MelgasSeleccionRepositorio {

    private static final String SQL = "SELECT m.idMelga, COALESCE(m.Identificacion, ''), l.idLote, "
            + "COALESCE(l.NombreLote, ''), COALESCE(p.NombrePredio, ''), COALESCE(c.NombreCiclo, ''), "
            + "COALESCE(l.idCultivo, 0), COALESCE(cu.Nombre, ''), COALESCE(m.Superficie, 0), "
            + "COALESCE(m.NoPlantas, 0), m.fechaSiembra, COALESCE(m.cosechada, 0), COALESCE(m.distribuible, 0), "
            + "COALESCE(m.Implicita, 0), COALESCE(l.StatusActivo, 0) "
            + "FROM melgas m JOIN lotes l ON l.idLote = m.idLote "
            + "LEFT JOIN predios p ON p.idPredio = l.idPredio "
            + "LEFT JOIN ciclos c ON c.idCiclos = l.idCiclo "
            + "LEFT JOIN cat_cultivo cu ON cu.idCultivo = l.idCultivo ";

    private final ProveedorConexion conexiones;

    public MelgasSeleccionDAO() {
        this(ProveedorConexion.POOL);
    }

    public MelgasSeleccionDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<MelgaElegible> listar(int idLote, boolean incluirCerrados) throws SQLException {
        String sql = SQL + (idLote > 0 ? "WHERE m.Status = 1 AND l.idLote = ?"
                : incluirCerrados ? "WHERE m.Status = 1" : "WHERE m.Status = 1 AND l.StatusActivo = 1");
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (idLote > 0) {
                ps.setInt(1, idLote);
            }
            return leer(ps);
        }
    }

    @Override
    public Optional<MelgaElegible> buscar(int idMelga) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(SQL + "WHERE m.idMelga = ?")) {
            ps.setInt(1, idMelga);
            return leer(ps).stream().findFirst();
        }
    }

    private static List<MelgaElegible> leer(PreparedStatement ps) throws SQLException {
        List<MelgaElegible> l = new ArrayList<>();
        try (ResultSet r = ps.executeQuery()) {
            while (r.next()) {
                Date siembra = r.getDate(11);
                l.add(new MelgaElegible(r.getInt(1), r.getString(2), r.getInt(3), r.getString(4), r.getString(5),
                        r.getString(6), r.getInt(7), r.getString(8), r.getDouble(9), r.getInt(10),
                        siembra == null ? null : siembra.toLocalDate(), r.getInt(12) != 0, r.getInt(13) != 0,
                        r.getInt(14) != 0, r.getInt(15) == 0));
            }
        }
        return l;
    }
}
