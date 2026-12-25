package mx.sicra.core.almacen;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Devoluciones a proveedor: {@code devolucionproveedor} + {@code detalledevolucionproveedor}. Fuente única para la
 * pestaña JavaFX y la Swing de respaldo.
 *
 * <p>Regla (diseño aprobado 25-dic-2026): una devolución siempre devuelve parte de UNA entrada (compra) del proveedor
 * ({@code devolucionproveedor.idEntradaAlmacen}, V251). Sale del almacén al que llegó esa entrada; solo insumos de la
 * entrada; cada uno hasta lo recibido menos lo ya devuelto de ella en otras devoluciones activas, y sin pasar de la
 * existencia del almacén. Guardar, modificar y cancelar son todo o nada. Proveedor, almacén y entrada no cambian una
 * vez guardada (una devolución anterior a V251, sin entrada, puede ligarse al corregirla). Cancelar no borra (Estado
 * 0) y regresa la mercancía al almacén.
 */
public class DevolucionesServicio {

    public static final int MAX_REFERENCIA = 25;
    public static final int MAX_OBSERVACIONES = 150;

    /** Una devolución para la lista; {@code idEntrada} 0 = anterior a V251, sin entrada ligada. */
    public record Devolucion(int id, LocalDate fecha, int idAlmacen, String almacen, int idProveedor, String proveedor,
            int idEntrada, String documentoEntrada, String referencia, String observaciones, int insumos,
            boolean activa, LocalDate fechaCancelado, LocalDateTime registrada) {
    }

    /** Un insumo de una devolución guardada. */
    public record Linea(int idDetalle, int idInsumo, String insumo, String categoria, double cantidad) {
    }

    /** Una entrada del proveedor de la que todavía se puede devolver algo. */
    public record EntradaDevolvible(int id, LocalDate fecha, int idAlmacen, String almacen, int idProveedor,
            String proveedor, String documento, int insumos) {

        /** Texto corto para combos y menús. */
        public String etiqueta() {
            return "E-" + id + " · " + fecha + (documento.isBlank() ? "" : " · " + documento);
        }
    }

    /**
     * Un insumo de la entrada con sus topes: {@code devuelto} = en otras devoluciones activas (sin contar la que se
     * corrige); {@code existencia} = en el almacén ahora.
     */
    public record InsumoEntrada(int idInsumo, String insumo, String categoria, double recibido, double devuelto,
            double existencia) {

        /** Lo que todavía se puede devolver de la entrada (sin ver la existencia). */
        public double pendiente() {
            return Math.max(0, recibido - devuelto);
        }
    }

    /** Un renglón capturado. */
    public record Renglon(int idInsumo, double cantidad) {
    }

    /** Lo capturado en la ficha: la entrada fija el proveedor y el almacén. */
    public record Captura(int idEntrada, LocalDate fecha, String referencia, String observaciones,
            List<Renglon> renglones) {

        public Captura {
            renglones = List.copyOf(renglones);
        }
    }

    /** Qué cambió al modificar (todo en cero = no había nada que guardar). */
    public record Cambios(boolean datos, int agregados, int modificados, int quitados) {

        public boolean hubo() {
            return datos || agregados + modificados + quitados > 0;
        }
    }

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public DevolucionesServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public DevolucionesServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ============================================================================================ consultas

    /** Devoluciones del almacén ({@code idAlmacen} 0 = todas las de la empresa), más recientes primero. */
    public List<Devolucion> listar(int idEmpresa, int idAlmacen, LocalDate desde, LocalDate hasta,
            boolean conCanceladas) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT d.idDevolucion, d.FechaMov, d.idAlmacen, a.Nombre, "
                + "d.idProveedor, p.RazonSocial, IFNULL(d.idEntradaAlmacen,0), IFNULL(e.Documento,''), "
                + "IFNULL(d.Documento,''), IFNULL(d.Observaciones,''), "
                + "(SELECT COUNT(*) FROM detalledevolucionproveedor x WHERE x.idDevolucion = d.idDevolucion "
                + "   AND (x.Estado = 1 OR (d.Estado = 0 AND x.FechaCancelado <=> d.FechaCancelado))), "
                + "d.Estado, d.FechaCancelado, d.FechaRegistro FROM devolucionproveedor d "
                + "JOIN almacenes a ON a.idAlmacen = d.idAlmacen JOIN proveedor p ON p.idProveedor = d.idProveedor "
                + "LEFT JOIN entradaalmacen e ON e.idEntradaAlmacen = d.idEntradaAlmacen WHERE d.idEmpresa = ?");
        if (idAlmacen > 0) {
            sql.append(" AND d.idAlmacen = ?");
        }
        if (!conCanceladas) {
            sql.append(" AND d.Estado = 1");
        }
        if (desde != null) {
            sql.append(" AND d.FechaMov >= ?");
        }
        if (hasta != null) {
            sql.append(" AND d.FechaMov <= ?");
        }
        sql.append(" ORDER BY d.FechaMov DESC, d.idDevolucion DESC");
        List<Devolucion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql.toString())) {
            int i = 1;
            p.setInt(i++, idEmpresa);
            if (idAlmacen > 0) {
                p.setInt(i++, idAlmacen);
            }
            if (desde != null) {
                p.setDate(i++, Date.valueOf(desde));
            }
            if (hasta != null) {
                p.setDate(i, Date.valueOf(hasta));
            }
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    Date can = rs.getDate(13);
                    Timestamp reg = rs.getTimestamp(14);
                    l.add(new Devolucion(rs.getInt(1), rs.getDate(2).toLocalDate(), rs.getInt(3), rs.getString(4),
                            rs.getInt(5), rs.getString(6), rs.getInt(7), rs.getString(8), rs.getString(9),
                            rs.getString(10), rs.getInt(11), rs.getInt(12) == 1,
                            can == null ? null : can.toLocalDate(), reg == null ? null : reg.toLocalDateTime()));
                }
            }
        }
        return l;
    }

    /** Los insumos de una devolución (de una cancelada, los que tenía al cancelarse). */
    public List<Linea> detalle(int idDevolucion) throws SQLException {
        List<Linea> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement("SELECT x.idDetalleDevolucion, "
                + "x.idInsumos, i.Nombre, IFNULL(i.Categoria,''), x.Cantidad FROM detalledevolucionproveedor x "
                + "JOIN devolucionproveedor d ON d.idDevolucion = x.idDevolucion "
                + "JOIN insumos i ON i.idInsumos = x.idInsumos WHERE x.idDevolucion = ? "
                + "AND (x.Estado = 1 OR (d.Estado = 0 AND x.FechaCancelado <=> d.FechaCancelado)) ORDER BY i.Nombre")) {
            p.setInt(1, idDevolucion);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getDouble(5)));
                }
            }
        }
        return l;
    }

    /**
     * Entradas activas del proveedor que llegaron al almacén y de las que todavía queda algo por devolver (lo recibido
     * menos lo devuelto), más recientes primero.
     */
    public List<EntradaDevolvible> entradasDevolvibles(int idEmpresa, int idAlmacen, int idProveedor)
            throws SQLException {
        List<EntradaDevolvible> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(SQL_ENTRADA
                + " WHERE ea.idEmpresa = ? AND ma.idAlmacen = ? AND ea.idProveedor = ? AND ea.Estado = 1 "
                + "ORDER BY ma.FechaMov DESC, ea.idEntradaAlmacen DESC LIMIT 200")) {
            p.setInt(1, idEmpresa);
            p.setInt(2, idAlmacen);
            p.setInt(3, idProveedor);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    EntradaDevolvible e = entradaDe(rs);
                    if (tienePendiente(c, e.id())) {
                        l.add(e);
                    }
                }
            }
        }
        return l;
    }

    /** Una entrada (para precargar la devolución desde la pestaña Entradas). */
    public EntradaDevolvible entrada(int idEntrada) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(SQL_ENTRADA
                + " WHERE ea.idEntradaAlmacen = ?")) {
            p.setInt(1, idEntrada);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) {
                    throw new ErrorNegocio("La entrada " + idEntrada + " ya no existe.");
                }
                return entradaDe(rs);
            }
        }
    }

    /**
     * Los insumos de la entrada con lo recibido, lo devuelto en otras devoluciones activas (sin contar
     * {@code idDevolucionExcluir}, la que se corrige; 0 = ninguna) y la existencia del almacén de la entrada.
     */
    public List<InsumoEntrada> insumosDeEntrada(int idEntrada, int idDevolucionExcluir) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return insumosDeEntrada(c, idEntrada, idDevolucionExcluir, almacenDe(c, idEntrada));
        }
    }

    // ============================================================================================ guardar

    /**
     * Da de alta la devolución de la entrada de la captura y saca la mercancía del almacén. Devuelve el folio.
     *
     * @throws ErrorNegocio datos inválidos, entrada inválida, insumo ajeno a la entrada, pasa de lo pendiente o de la
     *     existencia
     */
    public int guardar(int idEmpresa, Captura k) throws SQLException {
        validar(k);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                EntradaBloqueada e = bloquearEntrada(c, idEmpresa, k.idEntrada(), k.fecha());
                Map<Integer, Double> nuevo = new LinkedHashMap<>();
                k.renglones().forEach(r -> nuevo.put(r.idInsumo(), r.cantidad()));
                revisarTopes(c, e, 0, nuevo, Map.of());
                int id;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO devolucionproveedor (FechaMov, idAlmacen, "
                        + "idProveedor, idEntradaAlmacen, Documento, Observaciones, Estado, idEmpresa) "
                        + "VALUES (?,?,?,?,?,?,1,?)", Statement.RETURN_GENERATED_KEYS)) {
                    p.setDate(1, Date.valueOf(k.fecha()));
                    p.setInt(2, e.idAlmacen());
                    p.setInt(3, e.idProveedor());
                    p.setInt(4, k.idEntrada());
                    p.setString(5, nulo(k.referencia()));
                    p.setString(6, nulo(k.observaciones()));
                    p.setInt(7, idEmpresa);
                    p.executeUpdate();
                    try (ResultSet g = p.getGeneratedKeys()) {
                        g.next();
                        id = g.getInt(1);
                    }
                }
                for (Renglon r : k.renglones()) {
                    insertarDetalle(c, id, r);
                    Inventario.sacar(c, e.idAlmacen(), r.idInsumo(), r.cantidad());
                }
                c.commit();
                cambios.registrar("devolucionproveedor", "INSERT", id);
                return id;
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /**
     * Corrige una devolución guardada: fecha, referencia, observaciones, cantidades, insumos agregados y quitados. Lo
     * que sube sale del almacén (dentro de los topes de la entrada); lo que baja o se quita regresa al almacén. La
     * entrada no cambia (la de una devolución anterior a V251 se fija aquí).
     *
     * @throws ErrorNegocio datos inválidos, devolución cancelada, otra entrada, o pasa de los topes
     */
    public Cambios modificar(int idDevolucion, Captura k) throws SQLException {
        validar(k);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idEmpresa, idAlmacen, idProveedor, idEntrada;
                LocalDate fecha;
                String referencia, observaciones;
                try (PreparedStatement p = c.prepareStatement("SELECT idEmpresa, idAlmacen, idProveedor, "
                        + "IFNULL(idEntradaAlmacen,0), FechaMov, IFNULL(Documento,''), IFNULL(Observaciones,''), "
                        + "Estado FROM devolucionproveedor WHERE idDevolucion = ? FOR UPDATE")) {
                    p.setInt(1, idDevolucion);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("La devolución " + idDevolucion + " ya no existe.");
                        }
                        if (rs.getInt(8) != 1) {
                            throw new ErrorNegocio("La devolución " + idDevolucion + " está cancelada: no se puede "
                                    + "modificar.");
                        }
                        idEmpresa = rs.getInt(1);
                        idAlmacen = rs.getInt(2);
                        idProveedor = rs.getInt(3);
                        idEntrada = rs.getInt(4);
                        fecha = rs.getDate(5).toLocalDate();
                        referencia = rs.getString(6);
                        observaciones = rs.getString(7);
                    }
                }
                if (idEntrada > 0 && k.idEntrada() != idEntrada) {
                    throw new ErrorNegocio("La entrada de una devolución guardada no se cambia: cancélela y registre "
                            + "otra.");
                }
                EntradaBloqueada e = bloquearEntrada(c, idEmpresa, k.idEntrada(), k.fecha());
                boolean ligar = idEntrada == 0;
                if (ligar && (e.idProveedor() != idProveedor || e.idAlmacen() != idAlmacen)) {
                    throw new ErrorNegocio("La entrada " + k.idEntrada() + " es de otro proveedor o llegó a otro "
                            + "almacén que esta devolución.");
                }
                Map<Integer, Linea> guardado = new LinkedHashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT x.idDetalleDevolucion, x.idInsumos, i.Nombre, "
                        + "x.Cantidad FROM detalledevolucionproveedor x JOIN insumos i ON i.idInsumos = x.idInsumos "
                        + "WHERE x.idDevolucion = ? AND x.Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idDevolucion);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            guardado.put(rs.getInt(2), new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), "",
                                    rs.getDouble(4)));
                        }
                    }
                }
                Map<Integer, Double> nuevo = new LinkedHashMap<>(), antes = new HashMap<>();
                k.renglones().forEach(r -> nuevo.put(r.idInsumo(), r.cantidad()));
                guardado.values().forEach(g -> antes.put(g.idInsumo(), g.cantidad()));
                revisarTopes(c, e, idDevolucion, nuevo, antes);
                int agregados = 0, modificados = 0, quitados = 0;
                LocalDate hoy = LocalDate.now();
                for (Renglon r : k.renglones()) {
                    Linea g = guardado.get(r.idInsumo());
                    if (g == null) {
                        insertarDetalle(c, idDevolucion, r);
                        Inventario.sacar(c, idAlmacen, r.idInsumo(), r.cantidad());
                        agregados++;
                    } else if (Math.abs(r.cantidad() - g.cantidad()) > Inventario.TOLERANCIA) {
                        try (PreparedStatement p = c.prepareStatement("UPDATE detalledevolucionproveedor "
                                + "SET Cantidad = ? WHERE idDetalleDevolucion = ?")) {
                            p.setDouble(1, r.cantidad());
                            p.setInt(2, g.idDetalle());
                            p.executeUpdate();
                        }
                        double dif = r.cantidad() - g.cantidad();
                        if (dif > 0) {
                            Inventario.sacar(c, idAlmacen, r.idInsumo(), dif);
                        } else {
                            Inventario.entrar(c, idAlmacen, r.idInsumo(), -dif);
                        }
                        modificados++;
                    }
                }
                for (Linea g : guardado.values()) {
                    if (!nuevo.containsKey(g.idInsumo())) {
                        cancelarDetalle(c, g.idDetalle(), hoy);
                        Inventario.entrar(c, idAlmacen, g.idInsumo(), g.cantidad());
                        quitados++;
                    }
                }
                boolean datos = ligar || !k.fecha().equals(fecha) || !texto(k.referencia()).equals(referencia)
                        || !texto(k.observaciones()).equals(observaciones);
                if (datos) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE devolucionproveedor SET FechaMov = ?, "
                            + "Documento = ?, Observaciones = ?, idEntradaAlmacen = ? WHERE idDevolucion = ?")) {
                        p.setDate(1, Date.valueOf(k.fecha()));
                        p.setString(2, nulo(k.referencia()));
                        p.setString(3, nulo(k.observaciones()));
                        p.setInt(4, k.idEntrada());
                        p.setInt(5, idDevolucion);
                        p.executeUpdate();
                    }
                }
                Cambios r = new Cambios(datos, agregados, modificados, quitados);
                if (!r.hubo()) {
                    c.rollback();
                    return r;
                }
                c.commit();
                cambios.registrar("devolucionproveedor", "UPDATE", idDevolucion);
                return r;
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /**
     * Cancela la devolución (Estado 0, no se borra): la mercancía regresa al almacén.
     *
     * @throws ErrorNegocio ya cancelada
     */
    public void cancelar(int idDevolucion) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idAlmacen;
                try (PreparedStatement p = c.prepareStatement(
                        "SELECT idAlmacen, Estado FROM devolucionproveedor WHERE idDevolucion = ? FOR UPDATE")) {
                    p.setInt(1, idDevolucion);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("La devolución " + idDevolucion + " ya no existe.");
                        }
                        if (rs.getInt(2) != 1) {
                            throw new ErrorNegocio("La devolución " + idDevolucion + " ya estaba cancelada.");
                        }
                        idAlmacen = rs.getInt(1);
                    }
                }
                Map<Integer, Double> regresa = new LinkedHashMap<>();
                List<Integer> detalles = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("SELECT idDetalleDevolucion, idInsumos, Cantidad "
                        + "FROM detalledevolucionproveedor WHERE idDevolucion = ? AND Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idDevolucion);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            detalles.add(rs.getInt(1));
                            regresa.merge(rs.getInt(2), rs.getDouble(3), Double::sum);
                        }
                    }
                }
                LocalDate hoy = LocalDate.now();
                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE devolucionproveedor SET Estado = 0, FechaCancelado = ? WHERE idDevolucion = ?")) {
                    p.setDate(1, Date.valueOf(hoy));
                    p.setInt(2, idDevolucion);
                    p.executeUpdate();
                }
                for (int d : detalles) {
                    cancelarDetalle(c, d, hoy);
                }
                for (Map.Entry<Integer, Double> x : regresa.entrySet()) {
                    Inventario.entrar(c, idAlmacen, x.getKey(), x.getValue());
                }
                c.commit();
                cambios.registrar("devolucionproveedor", "DELETE", idDevolucion);
            } catch (SQLException | RuntimeException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    // ============================================================================================ reglas

    /** Reglas de captura (las mismas para alta y corrección). */
    public static void validar(Captura k) {
        if (k.idEntrada() <= 0) {
            throw new ErrorNegocio("Elija la entrada (compra) de la que se devuelve.");
        }
        if (k.fecha() == null) {
            throw new ErrorNegocio("Indique la fecha de la devolución.");
        }
        if (k.fecha().isAfter(LocalDate.now())) {
            throw new ErrorNegocio("La fecha de la devolución no puede ser futura.");
        }
        if (texto(k.referencia()).length() > MAX_REFERENCIA) {
            throw new ErrorNegocio("La referencia admite hasta " + MAX_REFERENCIA + " caracteres.");
        }
        if (texto(k.observaciones()).length() > MAX_OBSERVACIONES) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBSERVACIONES + " caracteres.");
        }
        if (k.renglones().isEmpty()) {
            throw new ErrorNegocio("Agregue los insumos que se devuelven.");
        }
        Set<Integer> vistos = new HashSet<>();
        for (Renglon r : k.renglones()) {
            if (!(r.cantidad() > 0)) {
                throw new ErrorNegocio("Hay insumos con cantidad cero: capture lo que se devuelve o quítelos.");
            }
            if (!vistos.add(r.idInsumo())) {
                throw new ErrorNegocio("Un insumo está repetido en la devolución: sume las cantidades en un solo "
                        + "renglón.");
            }
        }
    }

    /** Devoluciones activas ligadas a la entrada (para las reglas de Entradas). */
    static int contarDevoluciones(Connection c, int idEntrada) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "SELECT COUNT(*) FROM devolucionproveedor WHERE idEntradaAlmacen = ? AND Estado = 1")) {
            p.setInt(1, idEntrada);
            try (ResultSet rs = p.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Lo devuelto de la entrada por insumo en devoluciones activas (sin contar {@code idDevolucionExcluir}). */
    static Map<Integer, Double> devueltoPorInsumo(Connection c, int idEntrada, int idDevolucionExcluir)
            throws SQLException {
        Map<Integer, Double> m = new HashMap<>();
        try (PreparedStatement p = c.prepareStatement("SELECT x.idInsumos, SUM(x.Cantidad) "
                + "FROM detalledevolucionproveedor x JOIN devolucionproveedor d ON d.idDevolucion = x.idDevolucion "
                + "WHERE d.idEntradaAlmacen = ? AND d.Estado = 1 AND x.Estado = 1 AND d.idDevolucion <> ? "
                + "GROUP BY x.idInsumos")) {
            p.setInt(1, idEntrada);
            p.setInt(2, idDevolucionExcluir);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    m.put(rs.getInt(1), rs.getDouble(2));
                }
            }
        }
        return m;
    }

    private record EntradaBloqueada(int id, int idAlmacen, int idProveedor) {
    }

    /** Bloquea la entrada (serializa devoluciones simultáneas de la misma) y revisa que sirva para devolver. */
    private static EntradaBloqueada bloquearEntrada(Connection c, int idEmpresa, int idEntrada, LocalDate fecha)
            throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT ea.idEmpresa, ea.Estado, IFNULL(ma.idAlmacen,0), "
                + "ea.idProveedor, ma.FechaMov FROM entradaalmacen ea JOIN movalmacen ma ON ma.idMovAlmacen = "
                + "ea.idMovAlmacen WHERE ea.idEntradaAlmacen = ? FOR UPDATE")) {
            p.setInt(1, idEntrada);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next() || rs.getInt(1) != idEmpresa) {
                    throw new ErrorNegocio("La entrada " + idEntrada + " no es de la empresa.");
                }
                if (rs.getInt(2) != 1) {
                    throw new ErrorNegocio("La entrada " + idEntrada + " está cancelada: no hay nada que devolver.");
                }
                if (rs.getInt(3) <= 0) {
                    throw new ErrorNegocio("La entrada " + idEntrada + " no tiene almacén.");
                }
                LocalDate llegada = rs.getDate(5).toLocalDate();
                if (fecha.isBefore(llegada)) {
                    throw new ErrorNegocio("La devolución no puede ser anterior a la entrada (" + llegada + ").");
                }
                return new EntradaBloqueada(idEntrada, rs.getInt(3), rs.getInt(4));
            }
        }
    }

    /**
     * Cada insumo capturado debe ser de la entrada y no pasar de lo recibido menos lo devuelto en otras devoluciones;
     * lo que aumenta respecto a {@code antes} debe alcanzar en el almacén. Avisa de todo junto.
     */
    private static void revisarTopes(Connection c, EntradaBloqueada e, int idDevolucion, Map<Integer, Double> nuevo,
            Map<Integer, Double> antes) throws SQLException {
        Map<Integer, InsumoEntrada> ins = new HashMap<>();
        for (InsumoEntrada x : insumosDeEntrada(c, e.id(), idDevolucion, e.idAlmacen())) {
            ins.put(x.idInsumo(), x);
        }
        StringBuilder sb = new StringBuilder();
        Map<Integer, Double> sube = new LinkedHashMap<>();
        for (Map.Entry<Integer, Double> r : nuevo.entrySet()) {
            InsumoEntrada x = ins.get(r.getKey());
            if (x == null) {
                sb.append("• Insumo ").append(r.getKey()).append(": no viene en la entrada ").append(e.id())
                        .append('\n');
                continue;
            }
            if (r.getValue() > x.pendiente() + Inventario.TOLERANCIA) {
                sb.append("• ").append(x.insumo()).append(": se recibieron ").append(Inventario.fmt(x.recibido()));
                if (x.devuelto() > Inventario.TOLERANCIA) {
                    sb.append(" y ya se devolvieron ").append(Inventario.fmt(x.devuelto()));
                }
                sb.append("; puede devolver hasta ").append(Inventario.fmt(x.pendiente())).append('\n');
            }
            double dif = r.getValue() - antes.getOrDefault(r.getKey(), 0.0);
            if (dif > Inventario.TOLERANCIA) {
                sube.put(r.getKey(), dif);
            }
        }
        if (sb.length() > 0) {
            throw new ErrorNegocio("No se puede devolver más de lo que se compró en la entrada " + e.id() + ".\n\n"
                    + sb + "\nAjuste las cantidades.");
        }
        if (!sube.isEmpty()) {
            List<Inventario.Faltante> f = Inventario.faltantes(c, e.idAlmacen(), sube);
            if (!f.isEmpty()) {
                StringBuilder m = new StringBuilder("No alcanza la existencia del almacén.\n\n");
                for (Inventario.Faltante x : f) {
                    m.append("• ").append(x.insumo()).append(": se requieren ").append(Inventario.fmt(x.requerido()))
                            .append(", hay ").append(Inventario.fmt(x.disponible())).append('\n');
                }
                m.append("\nSi la mercancía está en otro almacén, regrésela antes con un traspaso.");
                throw new ErrorNegocio(m.toString());
            }
        }
    }

    private static List<InsumoEntrada> insumosDeEntrada(Connection c, int idEntrada, int idDevolucionExcluir,
            int idAlmacen) throws SQLException {
        Map<Integer, Double> dev = devueltoPorInsumo(c, idEntrada, idDevolucionExcluir);
        List<InsumoEntrada> l = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement("SELECT d.idInsumos, i.Nombre, IFNULL(i.Categoria,''), "
                + "SUM(d.Cantidad) FROM detalleentradas d JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "WHERE d.idEntradaAlmacen = ? AND d.Estado = 1 GROUP BY d.idInsumos, i.Nombre, i.Categoria "
                + "ORDER BY i.Nombre")) {
            p.setInt(1, idEntrada);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt(1);
                    l.add(new InsumoEntrada(id, rs.getString(2), rs.getString(3), rs.getDouble(4),
                            dev.getOrDefault(id, 0.0), idAlmacen > 0 ? Inventario.existencia(c, idAlmacen, id) : 0));
                }
            }
        }
        return l;
    }

    private static int almacenDe(Connection c, int idEntrada) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT IFNULL(ma.idAlmacen,0) FROM entradaalmacen ea "
                + "JOIN movalmacen ma ON ma.idMovAlmacen = ea.idMovAlmacen WHERE ea.idEntradaAlmacen = ?")) {
            p.setInt(1, idEntrada);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static boolean tienePendiente(Connection c, int idEntrada) throws SQLException {
        for (InsumoEntrada x : insumosDeEntrada(c, idEntrada, 0, 0)) {
            if (x.pendiente() > Inventario.TOLERANCIA) {
                return true;
            }
        }
        return false;
    }

    private static final String SQL_ENTRADA = "SELECT ea.idEntradaAlmacen, ma.FechaMov, IFNULL(ma.idAlmacen,0), "
            + "IFNULL(a.Nombre,''), ea.idProveedor, p.RazonSocial, IFNULL(ea.Documento,''), "
            + "(SELECT COUNT(*) FROM detalleentradas d WHERE d.idEntradaAlmacen = ea.idEntradaAlmacen AND d.Estado = 1) "
            + "FROM entradaalmacen ea JOIN movalmacen ma ON ma.idMovAlmacen = ea.idMovAlmacen "
            + "LEFT JOIN almacenes a ON a.idAlmacen = ma.idAlmacen JOIN proveedor p ON p.idProveedor = ea.idProveedor";

    private static EntradaDevolvible entradaDe(ResultSet rs) throws SQLException {
        return new EntradaDevolvible(rs.getInt(1), rs.getDate(2).toLocalDate(), rs.getInt(3), rs.getString(4),
                rs.getInt(5), rs.getString(6), rs.getString(7), rs.getInt(8));
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    private static String nulo(String s) {
        String t = texto(s);
        return t.isEmpty() ? null : t;
    }

    private static void insertarDetalle(Connection c, int idDevolucion, Renglon r) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO detalledevolucionproveedor (idDevolucion, "
                + "idInsumos, Cantidad, Estado) VALUES (?,?,?,1)")) {
            p.setInt(1, idDevolucion);
            p.setInt(2, r.idInsumo());
            p.setDouble(3, r.cantidad());
            p.executeUpdate();
        }
    }

    private static void cancelarDetalle(Connection c, int idDetalle, LocalDate hoy) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("UPDATE detalledevolucionproveedor SET Estado = 0, "
                + "FechaCancelado = ? WHERE idDetalleDevolucion = ?")) {
            p.setDate(1, Date.valueOf(hoy));
            p.setInt(2, idDetalle);
            p.executeUpdate();
        }
    }
}
