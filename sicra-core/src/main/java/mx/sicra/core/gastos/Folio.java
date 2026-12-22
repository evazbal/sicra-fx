package mx.sicra.core.gastos;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Folio de boleta de las actividades distribuibles: consecutivo por empresa y origen ({@code D} Gastos Distribuibles,
 * {@code M} Maquinaria), mostrado como {@code D-231} / {@code M-14}.
 */
public final class Folio {

    public static final char DISTRIBUIBLES = 'D';
    public static final char MAQUINARIA = 'M';

    private Folio() {
    }

    /** "D-231" / "M-14"; vacío si aún no tiene número (0 = histórico sin boleta). */
    public static String formato(char origen, int boleta) {
        return boleta <= 0 ? "" : origen + "-" + boleta;
    }

    /**
     * Siguiente número, atómico, dentro de la transacción de quien llama ({@code LAST_INSERT_ID(expr)}: dos capturas a
     * la vez nunca obtienen el mismo folio).
     */
    public static int asignar(Connection c, int idEmpresa, char origen) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT IGNORE INTO folio_boleta (idempresa, Origen, Ultimo) VALUES (?, ?, 0)")) {
            ps.setInt(1, idEmpresa);
            ps.setString(2, String.valueOf(origen));
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE folio_boleta SET Ultimo = LAST_INSERT_ID(Ultimo + 1) WHERE idempresa = ? AND Origen = ?")) {
            ps.setInt(1, idEmpresa);
            ps.setString(2, String.valueOf(origen));
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("SELECT LAST_INSERT_ID()"); ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return rs.getInt(1);
            }
        }
        throw new SQLException("No se pudo asignar el folio de boleta.");
    }
}
