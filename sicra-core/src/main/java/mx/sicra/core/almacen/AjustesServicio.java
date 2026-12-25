package mx.sicra.core.almacen;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Ajuste de inventario por conteo físico (tablas {@code ajuste_almacen} + {@code detalle_ajuste}, V139): el usuario
 * captura la existencia REAL por insumo y el ajuste deja esa existencia. La diferencia se calcula contra la existencia
 * AL PROCESAR (dentro de la transacción, con el renglón bloqueado), no contra la que se leyó al abrir la hoja: si entre
 * el conteo y el proceso hubo una entrada o salida, el resultado sigue siendo lo contado. Queda como movimiento AJUSTE
 * en el Kardex. Un ajuste no se cancela: un error se corrige con otro ajuste.
 */
public class AjustesServicio {

    /** Motivos que se ofrecen (la columna admite 40 caracteres). */
    public static final List<String> MOTIVOS = List.of(
            "Conteo físico", "Merma", "Caducidad", "Mal estado", "Error de captura", "Otro");
    public static final int MAX_MOTIVO = 40;
    public static final int MAX_OBSERVACIONES = 500;

    /** Un insumo de la hoja de conteo con su existencia en el almacén. */
    public record LineaConteo(int idInsumo, String insumo, String fabricante, String categoria, double existencia) {
    }

    /** Lo contado: la existencia que se vio en la hoja y la real. */
    public record Conteo(int idInsumo, double existenciaVista, double existenciaReal) {
    }

    /**
     * Lo que hará (o hizo) el ajuste con un insumo: {@code anterior} es la existencia al momento de calcular;
     * {@code cambioDesdeConteo} = la existencia ya no es la que se vio en la hoja.
     */
    public record Diferencia(int idInsumo, String insumo, double anterior, double real, boolean cambioDesdeConteo) {

        public double diferencia() {
            return real - anterior;
        }
    }

    /** Resultado de procesar: el folio (0 = no había diferencias) y lo aplicado. */
    public record Resultado(int idAjuste, List<Diferencia> aplicadas) {
    }

    /** Un ajuste hecho, para el historial. */
    public record AjusteHecho(int id, LocalDate fecha, LocalDateTime registrado, String motivo, String observaciones,
            String usuario, int insumos, double entra, double sale) {
    }

    /** Un renglón del detalle de un ajuste. */
    public record DetalleAjuste(int idInsumo, String insumo, double anterior, double cantidad, int signo) {

        public double nueva() {
            return anterior + signo * cantidad;
        }
    }

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public AjustesServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public AjustesServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ============================================================================================ hoja de conteo

    /** Los insumos que tienen renglón en el almacén, por nombre. */
    public List<LineaConteo> hojaDeConteo(int idAlmacen) throws SQLException {
        List<LineaConteo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT i.idInsumos, i.Nombre, i.Fabricante, i.Categoria, IFNULL(ia.Existencia,0) "
                + "FROM inventario_almacen ia JOIN insumos i ON i.idInsumos = ia.idInsumos "
                + "WHERE ia.idAlmacen = ? ORDER BY i.Nombre")) {
            p.setInt(1, idAlmacen);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(linea(rs));
                }
            }
        }
        return l;
    }

    /** Un insumo para agregarlo a la hoja (existencia 0 si nunca tuvo movimiento en el almacén); null si no existe. */
    public LineaConteo insumo(int idAlmacen, int idInsumo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT i.idInsumos, i.Nombre, i.Fabricante, i.Categoria, IFNULL(ia.Existencia,0) FROM insumos i "
                + "LEFT JOIN inventario_almacen ia ON ia.idInsumos = i.idInsumos AND ia.idAlmacen = ? "
                + "WHERE i.idInsumos = ?")) {
            p.setInt(1, idAlmacen);
            p.setInt(2, idInsumo);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? linea(rs) : null;
            }
        }
    }

    // ============================================================================================ procesar

    /** Lo que haría el ajuste HOY (sin guardar): solo los insumos que cambian, contra la existencia actual. */
    public List<Diferencia> previsualizar(int idAlmacen, List<Conteo> conteos) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return diferencias(c, idAlmacen, conteos, false);
        }
    }

    /**
     * Guarda el ajuste y mueve el inventario (almacén y global), todo o nada.
     *
     * @return folio 0 si ningún insumo cambia
     * @throws ErrorNegocio sin motivo u observaciones, textos largos o existencia real negativa
     */
    public Resultado procesar(int idEmpresa, int idAlmacen, LocalDate fecha, String motivo, String observaciones,
            int idUsuario, List<Conteo> conteos) throws SQLException {
        String m = motivo == null ? "" : motivo.trim();
        String o = observaciones == null ? "" : observaciones.trim();
        if (idAlmacen <= 0) {
            throw new ErrorNegocio("Elija el almacén.");
        }
        if (m.isEmpty()) {
            throw new ErrorNegocio("Elija el motivo del ajuste.");
        }
        if (m.length() > MAX_MOTIVO) {
            throw new ErrorNegocio("El motivo admite hasta " + MAX_MOTIVO + " caracteres.");
        }
        if (o.isEmpty()) {
            throw new ErrorNegocio("Las observaciones son obligatorias: indique por qué se hace el ajuste.");
        }
        if (o.length() > MAX_OBSERVACIONES) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBSERVACIONES + " caracteres.");
        }
        for (Conteo k : conteos) {
            if (k.existenciaReal() < 0) {
                throw new ErrorNegocio("La existencia real no puede ser negativa (insumo " + k.idInsumo() + ").");
            }
        }
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                List<Diferencia> dif = diferencias(c, idAlmacen, conteos, true);
                if (dif.isEmpty()) {
                    c.rollback();
                    return new Resultado(0, List.of());
                }
                int id;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO ajuste_almacen (idEmpresa, idAlmacen, "
                        + "FechaMov, Motivo, Observaciones, idUsuario, Estado) VALUES (?,?,?,?,?,?,1)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    p.setInt(1, idEmpresa);
                    p.setInt(2, idAlmacen);
                    p.setDate(3, Date.valueOf(fecha == null ? LocalDate.now() : fecha));
                    p.setString(4, m);
                    p.setString(5, o);
                    if (idUsuario > 0) {
                        p.setInt(6, idUsuario);
                    } else {
                        p.setNull(6, Types.INTEGER);
                    }
                    p.executeUpdate();
                    try (ResultSet k = p.getGeneratedKeys()) {
                        k.next();
                        id = k.getInt(1);
                    }
                }
                try (PreparedStatement p = c.prepareStatement("INSERT INTO detalle_ajuste (idAjuste, idInsumos, "
                        + "ExistenciaAnterior, Cantidad, signo, Estado) VALUES (?,?,?,?,?,1)")) {
                    for (Diferencia d : dif) {
                        p.setInt(1, id);
                        p.setInt(2, d.idInsumo());
                        p.setDouble(3, d.anterior());
                        p.setDouble(4, Math.abs(d.diferencia()));
                        p.setInt(5, d.diferencia() > 0 ? 1 : -1);
                        p.executeUpdate();
                        Inventario.ajustar(c, idAlmacen, d.idInsumo(), d.diferencia());
                    }
                }
                c.commit();
                cambios.registrar("ajuste_almacen", "INSERT", id);
                return new Resultado(id, dif);
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /** Diferencias contra la existencia actual; {@code bloquear} = FOR UPDATE (dentro de la transacción). */
    private static List<Diferencia> diferencias(Connection c, int idAlmacen, List<Conteo> conteos, boolean bloquear)
            throws SQLException {
        List<Diferencia> l = new ArrayList<>();
        try (PreparedStatement pe = c.prepareStatement("SELECT Existencia FROM inventario_almacen "
                + "WHERE idAlmacen = ? AND idInsumos = ?" + (bloquear ? " FOR UPDATE" : ""));
                PreparedStatement pn = c.prepareStatement("SELECT Nombre FROM insumos WHERE idInsumos = ?")) {
            for (Conteo k : conteos) {
                pe.setInt(1, idAlmacen);
                pe.setInt(2, k.idInsumo());
                double actual = 0;
                try (ResultSet rs = pe.executeQuery()) {
                    if (rs.next()) {
                        actual = rs.getDouble(1);
                    }
                }
                if (Math.abs(k.existenciaReal() - actual) <= Inventario.TOLERANCIA) {
                    continue;
                }
                pn.setInt(1, k.idInsumo());
                String nombre = "#" + k.idInsumo();
                try (ResultSet rs = pn.executeQuery()) {
                    if (rs.next()) {
                        nombre = rs.getString(1);
                    }
                }
                l.add(new Diferencia(k.idInsumo(), nombre, actual, k.existenciaReal(),
                        Math.abs(actual - k.existenciaVista()) > Inventario.TOLERANCIA));
            }
        }
        return l;
    }

    // ============================================================================================ historial

    /** Los ajustes del almacén (más reciente primero); fechas opcionales (null = sin límite). */
    public List<AjusteHecho> historial(int idAlmacen, LocalDate desde, LocalDate hasta) throws SQLException {
        List<AjusteHecho> l = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT a.idAjuste, a.FechaMov, a.FechaRegistro, a.Motivo, a.Observaciones, "
                + "COALESCE(NULLIF(u.NombreUsuario,''), u.Usuario, '') AS usuario, COUNT(d.idDetalleAjuste), "
                + "COALESCE(SUM(CASE WHEN d.signo > 0 THEN d.Cantidad END),0), "
                + "COALESCE(SUM(CASE WHEN d.signo < 0 THEN d.Cantidad END),0) "
                + "FROM ajuste_almacen a LEFT JOIN usuarios u ON u.idUsuario = a.idUsuario "
                + "LEFT JOIN detalle_ajuste d ON d.idAjuste = a.idAjuste AND d.Estado = 1 "
                + "WHERE a.idAlmacen = ? AND a.Estado = 1");
        if (desde != null) {
            sql.append(" AND a.FechaMov >= ?");
        }
        if (hasta != null) {
            sql.append(" AND a.FechaMov <= ?");
        }
        sql.append(" GROUP BY a.idAjuste ORDER BY a.FechaMov DESC, a.idAjuste DESC");
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql.toString())) {
            int i = 1;
            p.setInt(i++, idAlmacen);
            if (desde != null) {
                p.setDate(i++, Date.valueOf(desde));
            }
            if (hasta != null) {
                p.setDate(i, Date.valueOf(hasta));
            }
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    Timestamp reg = rs.getTimestamp(3);
                    l.add(new AjusteHecho(rs.getInt(1), rs.getDate(2).toLocalDate(),
                            reg == null ? null : reg.toLocalDateTime(), rs.getString(4), rs.getString(5),
                            rs.getString(6), rs.getInt(7), rs.getDouble(8), rs.getDouble(9)));
                }
            }
        }
        return l;
    }

    /** Los insumos de un ajuste. */
    public List<DetalleAjuste> detalle(int idAjuste) throws SQLException {
        List<DetalleAjuste> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT d.idInsumos, i.Nombre, d.ExistenciaAnterior, d.Cantidad, d.signo FROM detalle_ajuste d "
                + "JOIN insumos i ON i.idInsumos = d.idInsumos WHERE d.idAjuste = ? AND d.Estado = 1 ORDER BY i.Nombre")) {
            p.setInt(1, idAjuste);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new DetalleAjuste(rs.getInt(1), rs.getString(2), rs.getDouble(3), rs.getDouble(4),
                            rs.getInt(5)));
                }
            }
        }
        return l;
    }

    private static LineaConteo linea(ResultSet rs) throws SQLException {
        return new LineaConteo(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getDouble(5));
    }
}
