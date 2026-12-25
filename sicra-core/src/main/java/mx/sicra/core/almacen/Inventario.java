package mx.sicra.core.almacen;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Puerta ÚNICA para mover existencias de almacén (ver {@code docs/diseno_movimientos_almacen.md}). El inventario es por
 * par (almacén, insumo) en {@code inventario_almacen}; la existencia global vieja {@code insumos.Existencia} se mantiene
 * en sincronía (= suma de los almacenes) porque aún la lee código legado.
 *
 * <p>Todo trabaja con la conexión (y la transacción) de quien llama: si algo falla lanza {@link SQLException} para que
 * se deshaga el documento completo. Toda salida pasa por el gate: nunca deja saldo negativo ni recorta a cero.</p>
 */
public final class Inventario {

    /** Tolerancia por redondeo de doubles al comparar existencias. */
    public static final double TOLERANCIA = 1e-9;

    private Inventario() {
    }

    /** Un insumo que no alcanza: lo requerido supera lo disponible en el almacén. */
    public record Faltante(int idInsumo, String insumo, double requerido, double disponible) {
    }

    // ============================================================================================ consulta

    /** Existencia actual del par (almacén, insumo); 0 si no hay renglón. */
    public static double existencia(Connection con, int idAlmacen, int idInsumo) throws SQLException {
        try (PreparedStatement p = con.prepareStatement(
                "SELECT IFNULL(Existencia,0) FROM inventario_almacen WHERE idAlmacen=? AND idInsumos=?")) {
            p.setInt(1, idAlmacen);
            p.setInt(2, idInsumo);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0.0;
            }
        }
    }

    /**
     * Gate TODO-O-NADA: los insumos de {@code requeridos} (idInsumo → cantidad) que no alcanzan en el almacén. Vacía =
     * hay para todos.
     */
    public static List<Faltante> faltantes(Connection con, int idAlmacen, Map<Integer, Double> requeridos)
            throws SQLException {
        List<Faltante> l = new ArrayList<>();
        for (Map.Entry<Integer, Double> e : requeridos.entrySet()) {
            double disponible = existencia(con, idAlmacen, e.getKey());
            if (disponible + TOLERANCIA < e.getValue()) {
                l.add(new Faltante(e.getKey(), nombreInsumo(con, e.getKey()), e.getValue(), disponible));
            }
        }
        return l;
    }

    /** Texto para el usuario al negar una cancelación por faltantes; {@code alternativa} = qué hacer en su lugar. */
    public static String mensajeCancelacion(List<Faltante> faltantes, String alternativa) {
        StringBuilder sb = new StringBuilder(
                "No se puede cancelar el documento: no hay existencia suficiente para devolver la mercancía.\n\n");
        for (Faltante f : faltantes) {
            sb.append("• ").append(f.insumo()).append(":  se requieren ").append(fmt(f.requerido()))
                    .append(",  disponibles ").append(fmt(f.disponible())).append('\n');
        }
        if (alternativa != null && !alternativa.isEmpty()) {
            sb.append('\n').append(alternativa);
        }
        return sb.toString();
    }

    // ============================================================================================ movimientos

    /**
     * Entra mercancía al almacén (compra, sobrante, cancelar una salida o una devolución): suma al almacén y a la
     * existencia global. {@code idAlmacen} ≤ 0 = documento viejo sin almacén: solo la global.
     */
    public static void entrar(Connection con, int idAlmacen, int idInsumo, double cantidad) throws SQLException {
        if (cantidad <= 0) {
            return;
        }
        global(con, idInsumo, cantidad);
        if (idAlmacen > 0) {
            sumarAlmacen(con, idAlmacen, idInsumo, cantidad);
        }
    }

    /**
     * Sale mercancía del almacén (salida a campo, devolución a proveedor, cancelar una compra o un sobrante): resta de la
     * global y, con gate, del almacén. Si el almacén no la tiene, lanza y no se resta nada (la transacción se deshace).
     */
    public static void sacar(Connection con, int idAlmacen, int idInsumo, double cantidad) throws SQLException {
        if (cantidad <= 0) {
            return;
        }
        if (idAlmacen > 0) {
            restarAlmacen(con, idAlmacen, idInsumo, cantidad);   // primero el gate: si no alcanza, nada cambia
        }
        global(con, idInsumo, -cantidad);
    }

    /** Traspaso: sale del origen (con gate) y entra al destino. La existencia global no cambia. */
    public static void trasladar(Connection con, int idOrigen, int idDestino, int idInsumo, double cantidad)
            throws SQLException {
        if (cantidad <= 0) {
            return;
        }
        restarAlmacen(con, idOrigen, idInsumo, cantidad);
        sumarAlmacen(con, idDestino, idInsumo, cantidad);
    }

    /**
     * Ajuste de inventario (conteo físico): {@code diferencia} &gt; 0 entra, &lt; 0 sale (con gate). Mueve almacén y
     * global como cualquier entrada o salida.
     */
    public static void ajustar(Connection con, int idAlmacen, int idInsumo, double diferencia) throws SQLException {
        if (diferencia > 0) {
            entrar(con, idAlmacen, idInsumo, diferencia);
        } else if (diferencia < 0) {
            sacar(con, idAlmacen, idInsumo, -diferencia);
        }
    }

    /** Solo el almacén (sin tocar la global): suma; crea el renglón si el par no existía. */
    public static void sumarAlmacen(Connection con, int idAlmacen, int idInsumo, double cantidad) throws SQLException {
        if (cantidad <= 0) {
            return;
        }
        try (PreparedStatement p = con.prepareStatement(
                "INSERT INTO inventario_almacen (idAlmacen, idInsumos, Existencia, UltimaActualizacion) "
                + "VALUES (?,?,?,NOW()) AS n ON DUPLICATE KEY UPDATE "
                + "Existencia = inventario_almacen.Existencia + n.Existencia, UltimaActualizacion = NOW()")) {
            p.setInt(1, idAlmacen);
            p.setInt(2, idInsumo);
            p.setDouble(3, cantidad);
            p.executeUpdate();
        }
    }

    /**
     * Solo el almacén (sin tocar la global): resta en UNA sentencia guardada ({@code WHERE Existencia >= cantidad}). Si no
     * alcanza lanza {@link SQLException}: nunca deja saldo negativo ni recorta a cero.
     */
    public static void restarAlmacen(Connection con, int idAlmacen, int idInsumo, double cantidad) throws SQLException {
        if (cantidad <= 0) {
            return;
        }
        try (PreparedStatement p = con.prepareStatement(
                "UPDATE inventario_almacen SET Existencia = Existencia - ?, UltimaActualizacion = NOW() "
                + "WHERE idAlmacen = ? AND idInsumos = ? AND Existencia >= ?")) {
            p.setDouble(1, cantidad);
            p.setInt(2, idAlmacen);
            p.setInt(3, idInsumo);
            p.setDouble(4, cantidad);
            if (p.executeUpdate() == 0) {
                throw new SQLException("Existencia insuficiente en el almacén (id " + idAlmacen + ", insumo "
                        + idInsumo + "; se requerían " + fmt(cantidad) + "). Operación cancelada.");
            }
        }
    }

    // ============================================================================================ internos

    private static void global(Connection con, int idInsumo, double delta) throws SQLException {
        try (PreparedStatement p = con.prepareStatement(
                "UPDATE insumos SET Existencia = Existencia + ? WHERE idInsumos = ?")) {
            p.setDouble(1, delta);
            p.setInt(2, idInsumo);
            if (p.executeUpdate() != 1) {
                throw new SQLException("Error al cambiar la Existencia del insumo " + idInsumo);
            }
        }
    }

    private static String nombreInsumo(Connection con, int idInsumo) throws SQLException {
        try (PreparedStatement p = con.prepareStatement("SELECT Nombre FROM insumos WHERE idInsumos=?")) {
            p.setInt(1, idInsumo);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? rs.getString(1) : ("#" + idInsumo);
            }
        }
    }

    private static String fmt(double d) {
        return String.format("%.2f", d);
    }
}
