package mx.sicra.core.mapalotes;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * {@link MapaLotesRepositorio} sobre MySQL. La consulta es la de SiCRA Móvil ({@code MapaLotesController}) más
 * cultivo y predio, y sin exigir la ubicación (los no ubicados van al panel «Sin ubicación»). Ha y plantas
 * suman SOLO melgas activas, no cosechadas y no distribuibles (0 si no hay).
 */
public class MapaLotesDAO implements MapaLotesRepositorio {

    private static final String SQL_BASE =
            "SELECT l.idLote, p.idPredio, p.NombrePredio, l.NombreLote, c.NombreCiclo, l.idCultivo, cu.Nombre, "
            + "l.Latitud, l.Longitud, COALESCE(SUM(m.Superficie), 0) AS ha, COALESCE(SUM(m.NoPlantas), 0) AS pl, "
            + "EXISTS(SELECT 1 FROM croquis cq WHERE cq.idlote = l.idLote) AS croquis "
            + "FROM lotes l "
            + "INNER JOIN predios p ON l.idPredio = p.idPredio "
            + "INNER JOIN ciclos c ON l.idCiclo = c.idCiclos "
            + "LEFT JOIN cat_cultivo cu ON cu.idCultivo = l.idCultivo "
            + "LEFT JOIN melgas m ON m.idLote = l.idLote AND m.Status = 1 AND m.cosechada = 0 AND m.distribuible = 0 "
            + "WHERE l.StatusActivo = 1 ";
    private static final String SQL_AGRUPAR =
            "GROUP BY l.idLote, p.idPredio, p.NombrePredio, l.NombreLote, c.NombreCiclo, l.idCultivo, cu.Nombre, "
            + "l.Latitud, l.Longitud ";

    /** Fila de {@code mapa_proveedor_config} con la imagen satelital. */
    static final String PROVEEDOR = "ESRI_SATELITE";

    private final ProveedorConexion conexiones;

    public MapaLotesDAO() {
        this(ProveedorConexion.POOL);
    }

    public MapaLotesDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public List<LoteEnMapa> listar(int idEmpresa) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_BASE + "AND p.idEmpresa = ? " + SQL_AGRUPAR
                     + "ORDER BY p.NombrePredio, l.NombreLote, c.NombreCiclo")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                List<LoteEnMapa> l = new ArrayList<>();
                while (rs.next()) {
                    l.add(leer(rs));
                }
                return l;
            }
        }
    }

    @Override
    public Optional<LoteEnMapa> buscarActivo(int idLote) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(SQL_BASE + "AND l.idLote = ? " + SQL_AGRUPAR)) {
            ps.setInt(1, idLote);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(leer(rs)) : Optional.empty();
            }
        }
    }

    @Override
    public void fijarUbicacion(int idLote, double latitud, double longitud) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("UPDATE lotes SET Latitud = ?, Longitud = ? WHERE idLote = ?")) {
            ps.setBigDecimal(1, java.math.BigDecimal.valueOf(latitud));
            ps.setBigDecimal(2, java.math.BigDecimal.valueOf(longitud));
            ps.setInt(3, idLote);
            ps.executeUpdate();
        }
    }

    @Override
    public Optional<String[]> satelite() throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT base_url, api_key FROM mapa_proveedor_config WHERE proveedor = '" + PROVEEDOR + "'");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? Optional.of(new String[]{rs.getString(1), rs.getString(2)}) : Optional.empty();
        } catch (java.sql.SQLSyntaxErrorException sinTabla) {      // base sin la V238
            return Optional.empty();
        }
    }

    @Override
    public void guardarLlaveSatelite(String llaveCifrada) throws SQLException {
        try (Connection c = conexiones.abrir();
             PreparedStatement ps = c.prepareStatement("UPDATE mapa_proveedor_config SET api_key = ?, "
                     + "fecha_actualizacion = NOW() WHERE proveedor = '" + PROVEEDOR + "'")) {
            ps.setString(1, llaveCifrada);
            if (ps.executeUpdate() == 0) {
                throw new SQLException("Falta la configuración del mapa (migración V238).");
            }
        }
    }

    private static LoteEnMapa leer(ResultSet rs) throws SQLException {
        java.math.BigDecimal lat = rs.getBigDecimal(8), lon = rs.getBigDecimal(9);
        String cultivo = rs.getString(7);
        return new LoteEnMapa(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getString(5),
                rs.getInt(6), cultivo == null ? "" : cultivo,
                lat == null ? null : lat.doubleValue(), lon == null ? null : lon.doubleValue(),
                rs.getDouble(10), rs.getLong(11), rs.getBoolean(12));
    }
}
