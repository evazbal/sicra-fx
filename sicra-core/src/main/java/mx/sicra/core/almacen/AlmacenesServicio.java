package mx.sicra.core.almacen;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Catálogo de almacenes de la empresa (tabla {@code almacenes}). Fuente única para la pestaña JavaFX y la Swing de
 * respaldo. Reglas: nombre obligatorio y único en la empresa; no se desactiva un almacén que todavía tiene existencia
 * (la mercancía quedaría escondida: primero se traspasa o se ajusta a cero). Cada cambio se audita.
 */
public class AlmacenesServicio {

    public static final int MAX_NOMBRE = 80;
    public static final int MAX_UBICACION = 150;

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public AlmacenesServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public AlmacenesServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    /** Todos los almacenes de la empresa (activos e inactivos), por nombre. */
    public List<FichaAlmacen> listar(int idEmpresa) throws SQLException {
        List<FichaAlmacen> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT a.idAlmacen, a.Nombre, IFNULL(a.Ubicacion,'') AS Ubicacion, a.Activo, "
                + "(SELECT COUNT(*) FROM inventario_almacen ia WHERE ia.idAlmacen = a.idAlmacen "
                + "   AND ia.Existencia > " + Inventario.TOLERANCIA + ") AS conExistencia "
                + "FROM almacenes a WHERE a.idEmpresa = ? ORDER BY a.Nombre")) {
            p.setInt(1, idEmpresa);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new FichaAlmacen(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4) == 1,
                            rs.getInt(5)));
                }
            }
        }
        return l;
    }

    /** Solo los activos (para elegir dónde se mueve mercancía). */
    public List<FichaAlmacen> activos(int idEmpresa) throws SQLException {
        List<FichaAlmacen> l = new ArrayList<>();
        for (FichaAlmacen a : listar(idEmpresa)) {
            if (a.activo()) {
                l.add(a);
            }
        }
        return l;
    }

    /**
     * Da de alta ({@code idAlmacen} = 0) o actualiza un almacén. Devuelve su id.
     *
     * @throws ErrorNegocio nombre vacío, largo o repetido en la empresa, o desactivar con existencia
     */
    public int guardar(int idEmpresa, int idAlmacen, String nombre, String ubicacion, boolean activo)
            throws SQLException {
        String n = nombre == null ? "" : nombre.trim();
        String u = ubicacion == null ? "" : ubicacion.trim();
        if (n.isEmpty()) {
            throw new ErrorNegocio("El nombre del almacén es obligatorio.");
        }
        if (n.length() > MAX_NOMBRE) {
            throw new ErrorNegocio("El nombre admite hasta " + MAX_NOMBRE + " caracteres.");
        }
        if (u.length() > MAX_UBICACION) {
            throw new ErrorNegocio("La ubicación admite hasta " + MAX_UBICACION + " caracteres.");
        }
        try (Connection c = conexiones.abrir()) {
            try (PreparedStatement p = c.prepareStatement("SELECT Nombre FROM almacenes WHERE idEmpresa = ? "
                    + "AND UPPER(TRIM(Nombre)) = UPPER(?) AND idAlmacen <> ? LIMIT 1")) {
                p.setInt(1, idEmpresa);
                p.setString(2, n);
                p.setInt(3, idAlmacen);
                try (ResultSet rs = p.executeQuery()) {
                    if (rs.next()) {
                        throw new ErrorNegocio("Ya existe un almacén llamado «" + rs.getString(1) + "» en la empresa.");
                    }
                }
            }
            if (idAlmacen <= 0) {
                int id;
                try (PreparedStatement p = c.prepareStatement(
                        "INSERT INTO almacenes (Nombre, Ubicacion, idEmpresa, Activo) VALUES (?,?,?,?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    p.setString(1, n);
                    p.setString(2, u.isEmpty() ? null : u);
                    p.setInt(3, idEmpresa);
                    p.setInt(4, activo ? 1 : 0);
                    p.executeUpdate();
                    try (ResultSet k = p.getGeneratedKeys()) {
                        k.next();
                        id = k.getInt(1);
                    }
                }
                cambios.registrar("almacenes", "INSERT", id);
                return id;
            }
            if (!activo) {
                exigirSinExistencia(c, idAlmacen);
            }
            try (PreparedStatement p = c.prepareStatement(
                    "UPDATE almacenes SET Nombre = ?, Ubicacion = ?, Activo = ? WHERE idAlmacen = ? AND idEmpresa = ?")) {
                p.setString(1, n);
                p.setString(2, u.isEmpty() ? null : u);
                p.setInt(3, activo ? 1 : 0);
                p.setInt(4, idAlmacen);
                p.setInt(5, idEmpresa);
                if (p.executeUpdate() != 1) {
                    throw new ErrorNegocio("El almacén ya no existe en esta empresa.");
                }
            }
            cambios.registrar("almacenes", "UPDATE", idAlmacen);
            return idAlmacen;
        }
    }

    /** Activa o desactiva. No desactiva un almacén con existencia. */
    public void cambiarActivo(int idEmpresa, int idAlmacen, boolean activo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            if (!activo) {
                exigirSinExistencia(c, idAlmacen);
            }
            try (PreparedStatement p = c.prepareStatement(
                    "UPDATE almacenes SET Activo = ? WHERE idAlmacen = ? AND idEmpresa = ?")) {
                p.setInt(1, activo ? 1 : 0);
                p.setInt(2, idAlmacen);
                p.setInt(3, idEmpresa);
                if (p.executeUpdate() != 1) {
                    throw new ErrorNegocio("El almacén ya no existe en esta empresa.");
                }
            }
        }
        cambios.registrar("almacenes", "UPDATE", idAlmacen);
    }

    private static void exigirSinExistencia(Connection c, int idAlmacen) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT COUNT(*), COALESCE(SUM(Existencia),0) "
                + "FROM inventario_almacen WHERE idAlmacen = ? AND Existencia > " + Inventario.TOLERANCIA)) {
            p.setInt(1, idAlmacen);
            try (ResultSet rs = p.executeQuery()) {
                rs.next();
                int n = rs.getInt(1);
                if (n > 0) {
                    throw new ErrorNegocio("No se puede desactivar: el almacén todavía tiene existencia de " + n
                            + (n == 1 ? " insumo" : " insumos") + ". Primero tráspaselos a otro almacén o ajústelos a cero.");
                }
            }
        }
    }
}
