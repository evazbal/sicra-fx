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
import java.util.Optional;
import java.util.Set;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Entradas de almacén (compras a proveedor): {@code movalmacen} (TipoMov 1) + {@code entradaalmacen} +
 * {@code detalleentradas}. Fuente única para la pestaña JavaFX y la Swing de respaldo. Guardar, modificar y cancelar
 * son todo o nada y mueven el inventario por {@link Inventario}. Al modificar, las diferencias se calculan contra lo
 * GUARDADO en la base (dentro de la transacción), no contra lo que tenía la pantalla; si lo que se quiere sacar ya se
 * consumió, se niega diciendo qué insumo. Cancelar no borra: deja la entrada en Estado 0.
 *
 * <p>Devoluciones (V251): una devolución a proveedor devuelve parte de UNA entrada. Por eso una entrada con
 * devoluciones activas no se cancela ni cambia de proveedor, y ningún insumo puede quedar por debajo de lo ya devuelto.
 */
public class EntradasServicio {

    public static final int MAX_DOCUMENTO = 20;
    public static final int MAX_OBSERVACIONES = 150;
    /** Documento que no identifica una factura: no cuenta como repetido. */
    public static final String SIN_NUMERO = "S/N";

    /** Una entrada para la lista. */
    public record Entrada(int id, int idMovAlmacen, int idAlmacen, LocalDate fecha, int idProveedor, String proveedor,
            String documento, String observaciones, int insumos, boolean activa, LocalDate fechaCancelado,
            LocalDateTime registrada) {
    }

    /** Un insumo de una entrada guardada. */
    public record Linea(int idDetalle, int idInsumo, String insumo, String fabricante, String categoria,
            double cantidad) {
    }

    /** Un renglón capturado. */
    public record Renglon(int idInsumo, double cantidad) {
    }

    /** Lo capturado en la ficha. */
    public record Captura(int idProveedor, LocalDate fecha, String documento, String observaciones,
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

    public EntradasServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public EntradasServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ============================================================================================ consultas

    /**
     * Entradas del almacén (más recientes primero). Fechas opcionales (null = sin límite); {@code conCanceladas}
     * incluye las canceladas.
     */
    public List<Entrada> listar(int idEmpresa, int idAlmacen, LocalDate desde, LocalDate hasta, boolean conCanceladas)
            throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT ea.idEntradaAlmacen, ma.idMovAlmacen, IFNULL(ma.idAlmacen,0), "
                + "ma.FechaMov, ea.idProveedor, p.RazonSocial, IFNULL(ea.Documento,''), IFNULL(ea.Observaciones,''), "
                + "(SELECT COUNT(*) FROM detalleentradas d WHERE d.idEntradaAlmacen = ea.idEntradaAlmacen "
                + "   AND (d.Estado = 1 OR (ea.Estado = 0 AND d.FechaCancelado <=> ea.FechaCancelado))), "
                + "ea.Estado, ea.FechaCancelado, ea.FechaRegistro "
                + "FROM entradaalmacen ea JOIN movalmacen ma ON ma.idMovAlmacen = ea.idMovAlmacen "
                + "JOIN proveedor p ON p.idProveedor = ea.idProveedor "
                + "WHERE ma.TipoMov = 1 AND (ea.idEmpresa = ? OR ea.idEmpresa IS NULL)");
        if (idAlmacen > 0) {
            sql.append(" AND ma.idAlmacen = ?");
        }
        if (!conCanceladas) {
            sql.append(" AND ea.Estado = 1");
        }
        if (desde != null) {
            sql.append(" AND ma.FechaMov >= ?");
        }
        if (hasta != null) {
            sql.append(" AND ma.FechaMov <= ?");
        }
        sql.append(" ORDER BY ma.FechaMov DESC, ea.idEntradaAlmacen DESC");
        List<Entrada> l = new ArrayList<>();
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
                    Date can = rs.getDate(11);
                    Timestamp reg = rs.getTimestamp(12);
                    l.add(new Entrada(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getDate(4).toLocalDate(),
                            rs.getInt(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getInt(9),
                            rs.getInt(10) == 1, can == null ? null : can.toLocalDate(),
                            reg == null ? null : reg.toLocalDateTime()));
                }
            }
        }
        return l;
    }

    /** Los insumos de una entrada (de una cancelada, los que tenía al cancelarse). */
    public List<Linea> detalle(int idEntrada) throws SQLException {
        List<Linea> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT d.idDetalleEntradas, d.idInsumos, i.Nombre, IFNULL(i.Fabricante,''), IFNULL(i.Categoria,''), "
                + "d.Cantidad FROM detalleentradas d JOIN entradaalmacen ea ON ea.idEntradaAlmacen = d.idEntradaAlmacen "
                + "JOIN insumos i ON i.idInsumos = d.idInsumos WHERE d.idEntradaAlmacen = ? "
                + "AND (d.Estado = 1 OR (ea.Estado = 0 AND d.FechaCancelado <=> ea.FechaCancelado)) ORDER BY i.Nombre")) {
            p.setInt(1, idEntrada);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getString(5),
                            rs.getDouble(6)));
                }
            }
        }
        return l;
    }

    /**
     * Folio de otra entrada activa del mismo proveedor con el mismo documento (posible doble captura). «S/N» y vacío
     * no cuentan. Solo avisa: el usuario decide si continúa.
     */
    public Optional<Integer> documentoRepetido(int idEmpresa, int idProveedor, String documento, int idEntradaExcluir)
            throws SQLException {
        String d = documento == null ? "" : documento.trim();
        if (d.isEmpty() || d.equalsIgnoreCase(SIN_NUMERO) || d.equalsIgnoreCase("SN")) {
            return Optional.empty();
        }
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT idEntradaAlmacen FROM entradaalmacen WHERE Estado = 1 AND idProveedor = ? "
                + "AND UPPER(TRIM(Documento)) = UPPER(?) AND idEntradaAlmacen <> ? "
                + "AND (idEmpresa = ? OR idEmpresa IS NULL) ORDER BY idEntradaAlmacen LIMIT 1")) {
            p.setInt(1, idProveedor);
            p.setString(2, d);
            p.setInt(3, idEntradaExcluir);
            p.setInt(4, idEmpresa);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? Optional.of(rs.getInt(1)) : Optional.empty();
            }
        }
    }

    // ============================================================================================ guardar

    /**
     * Da de alta la entrada en el almacén y sube la existencia. Devuelve el folio.
     *
     * @throws ErrorNegocio datos incompletos o inválidos
     */
    public int guardar(int idEmpresa, int idAlmacen, Captura k) throws SQLException {
        validar(k);
        if (idAlmacen <= 0) {
            throw new ErrorNegocio("Elija el almacén al que entra la mercancía.");
        }
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idMov;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO movalmacen (FechaMov, TipoMov, idEmpresa, "
                        + "idAlmacen) VALUES (?, 1, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                    p.setDate(1, Date.valueOf(k.fecha()));
                    p.setObject(2, idEmpresa > 0 ? idEmpresa : null);
                    p.setInt(3, idAlmacen);
                    p.executeUpdate();
                    idMov = llave(p);
                }
                int id;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO entradaalmacen (idMovAlmacen, idProveedor, "
                        + "Observaciones, Documento, Estado, idEmpresa) VALUES (?,?,?,?,1,?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    p.setInt(1, idMov);
                    p.setInt(2, k.idProveedor());
                    p.setString(3, texto(k.observaciones()));
                    p.setString(4, texto(k.documento()));
                    p.setObject(5, idEmpresa > 0 ? idEmpresa : null);
                    p.executeUpdate();
                    id = llave(p);
                }
                for (Renglon r : k.renglones()) {
                    insertarDetalle(c, id, r);
                    Inventario.entrar(c, idAlmacen, r.idInsumo(), r.cantidad());
                }
                c.commit();
                cambios.registrar("entradaalmacen", "INSERT", id);
                return id;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /**
     * Modifica una entrada guardada: datos, cantidades, insumos agregados y quitados. Lo que sube entra al almacén;
     * lo que baja o se quita sale, solo si el almacén todavía lo tiene.
     *
     * @throws ErrorNegocio datos inválidos, entrada cancelada, o mercancía ya consumida
     */
    public Cambios modificar(int idEntrada, Captura k) throws SQLException {
        validar(k);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idMov, idAlmacen, idProveedor;
                LocalDate fecha;
                String documento, observaciones;
                try (PreparedStatement p = c.prepareStatement("SELECT ea.idMovAlmacen, IFNULL(ma.idAlmacen,0), "
                        + "ma.FechaMov, ea.idProveedor, IFNULL(ea.Documento,''), IFNULL(ea.Observaciones,''), ea.Estado "
                        + "FROM entradaalmacen ea JOIN movalmacen ma ON ma.idMovAlmacen = ea.idMovAlmacen "
                        + "WHERE ea.idEntradaAlmacen = ? FOR UPDATE")) {
                    p.setInt(1, idEntrada);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("La entrada " + idEntrada + " ya no existe.");
                        }
                        if (rs.getInt(7) != 1) {
                            throw new ErrorNegocio("La entrada " + idEntrada + " está cancelada: no se puede modificar.");
                        }
                        idMov = rs.getInt(1);
                        idAlmacen = rs.getInt(2);
                        fecha = rs.getDate(3).toLocalDate();
                        idProveedor = rs.getInt(4);
                        documento = rs.getString(5);
                        observaciones = rs.getString(6);
                    }
                }
                Map<Integer, Linea> guardado = new LinkedHashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT d.idDetalleEntradas, d.idInsumos, i.Nombre, "
                        + "d.Cantidad FROM detalleentradas d JOIN insumos i ON i.idInsumos = d.idInsumos "
                        + "WHERE d.idEntradaAlmacen = ? AND d.Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idEntrada);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            guardado.put(rs.getInt(2), new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), "", "",
                                    rs.getDouble(4)));
                        }
                    }
                }
                // ---- devoluciones: proveedor fijo y ningún insumo por debajo de lo ya devuelto de esta entrada
                Map<Integer, Double> devuelto = DevolucionesServicio.devueltoPorInsumo(c, idEntrada, 0);
                if (!devuelto.isEmpty()) {
                    if (k.idProveedor() != idProveedor) {
                        throw new ErrorNegocio("La entrada " + idEntrada + " tiene devoluciones al proveedor: no se "
                                + "puede cambiar el proveedor. Cancele primero las devoluciones.");
                    }
                    Map<Integer, Double> capt = new HashMap<>();
                    k.renglones().forEach(r -> capt.put(r.idInsumo(), r.cantidad()));
                    StringBuilder choque = new StringBuilder();
                    for (Map.Entry<Integer, Double> d : devuelto.entrySet()) {
                        double nueva = capt.getOrDefault(d.getKey(), 0.0);
                        if (nueva < d.getValue() - Inventario.TOLERANCIA) {
                            Linea g = guardado.get(d.getKey());
                            choque.append("• ").append(g == null ? "Insumo " + d.getKey() : g.insumo())
                                    .append(": ya se devolvieron ").append(Inventario.fmt(d.getValue()))
                                    .append("; quedaría en ").append(Inventario.fmt(nueva)).append('\n');
                        }
                    }
                    if (choque.length() > 0) {
                        throw new ErrorNegocio("No se puede guardar: la cantidad no puede quedar por debajo de lo "
                                + "que ya se devolvió al proveedor.\n\n" + choque
                                + "\nSi la devolución estaba mal, corríjala primero.");
                    }
                }
                // ---- qué sale del almacén: revisar antes de mover nada, para avisar de todo junto
                Map<Integer, Double> sale = new LinkedHashMap<>();
                Set<Integer> capturados = new HashSet<>();
                for (Renglon r : k.renglones()) {
                    capturados.add(r.idInsumo());
                    Linea g = guardado.get(r.idInsumo());
                    if (g != null && r.cantidad() < g.cantidad() - Inventario.TOLERANCIA) {
                        sale.put(r.idInsumo(), g.cantidad() - r.cantidad());
                    }
                }
                for (Linea g : guardado.values()) {
                    if (!capturados.contains(g.idInsumo())) {
                        sale.put(g.idInsumo(), g.cantidad());
                    }
                }
                if (idAlmacen > 0 && !sale.isEmpty()) {
                    List<Inventario.Faltante> f = Inventario.faltantes(c, idAlmacen, sale);
                    if (!f.isEmpty()) {
                        StringBuilder sb = new StringBuilder("No se puede guardar: parte de lo que se quita o se "
                                + "reduce ya salió del almacén.\n\n");
                        for (Inventario.Faltante x : f) {
                            sb.append("• ").append(x.insumo()).append(": se quieren sacar ")
                                    .append(Inventario.fmt(x.requerido())).append(", hay ")
                                    .append(Inventario.fmt(x.disponible())).append('\n');
                        }
                        sb.append("\nSi la cantidad de la factura era otra, corrija la salida o haga un ajuste de "
                                + "inventario.");
                        throw new ErrorNegocio(sb.toString());
                    }
                }
                int agregados = 0, modificados = 0, quitados = 0;
                LocalDate hoy = LocalDate.now();
                for (Renglon r : k.renglones()) {
                    Linea g = guardado.get(r.idInsumo());
                    if (g == null) {
                        insertarDetalle(c, idEntrada, r);
                        Inventario.entrar(c, idAlmacen, r.idInsumo(), r.cantidad());
                        agregados++;
                    } else if (Math.abs(r.cantidad() - g.cantidad()) > Inventario.TOLERANCIA) {
                        try (PreparedStatement p = c.prepareStatement(
                                "UPDATE detalleentradas SET Cantidad = ? WHERE idDetalleEntradas = ?")) {
                            p.setDouble(1, r.cantidad());
                            p.setInt(2, g.idDetalle());
                            p.executeUpdate();
                        }
                        double dif = r.cantidad() - g.cantidad();
                        if (dif > 0) {
                            Inventario.entrar(c, idAlmacen, r.idInsumo(), dif);
                        } else {
                            Inventario.sacar(c, idAlmacen, r.idInsumo(), -dif);
                        }
                        try (PreparedStatement p = c.prepareStatement("INSERT INTO modificacioninsumosentrada "
                                + "(idInsumos, idEntradaAlmacen, CantidadAnterior, CantidadNueva, FechaModificacion) "
                                + "VALUES (?,?,?,?,?)")) {
                            p.setInt(1, r.idInsumo());
                            p.setInt(2, idEntrada);
                            p.setDouble(3, g.cantidad());
                            p.setDouble(4, r.cantidad());
                            p.setDate(5, Date.valueOf(hoy));
                            p.executeUpdate();
                        }
                        modificados++;
                    }
                }
                for (Linea g : guardado.values()) {
                    if (!capturados.contains(g.idInsumo())) {
                        cancelarDetalle(c, g.idDetalle(), hoy);
                        Inventario.sacar(c, idAlmacen, g.idInsumo(), g.cantidad());
                        quitados++;
                    }
                }
                boolean datos = k.idProveedor() != idProveedor || !texto(k.documento()).equals(documento)
                        || !texto(k.observaciones()).equals(observaciones);
                if (datos) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE entradaalmacen SET idProveedor = ?, "
                            + "Observaciones = ?, Documento = ? WHERE idEntradaAlmacen = ?")) {
                        p.setInt(1, k.idProveedor());
                        p.setString(2, texto(k.observaciones()));
                        p.setString(3, texto(k.documento()));
                        p.setInt(4, idEntrada);
                        p.executeUpdate();
                    }
                }
                if (!k.fecha().equals(fecha)) {
                    datos = true;
                    try (PreparedStatement p = c.prepareStatement(
                            "UPDATE movalmacen SET FechaMov = ? WHERE idMovAlmacen = ?")) {
                        p.setDate(1, Date.valueOf(k.fecha()));
                        p.setInt(2, idMov);
                        p.executeUpdate();
                    }
                }
                Cambios r = new Cambios(datos, agregados, modificados, quitados);
                if (!r.hubo()) {
                    c.rollback();
                    return r;
                }
                c.commit();
                cambios.registrar("entradaalmacen", "UPDATE", idEntrada);
                return r;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    /**
     * Cancela la entrada completa (Estado 0, no se borra) y saca del almacén lo que metió.
     *
     * @throws ErrorNegocio ya cancelada, o parte de la mercancía ya se consumió
     */
    public void cancelar(int idEntrada) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idAlmacen;
                try (PreparedStatement p = c.prepareStatement("SELECT IFNULL(ma.idAlmacen,0), ea.Estado "
                        + "FROM entradaalmacen ea JOIN movalmacen ma ON ma.idMovAlmacen = ea.idMovAlmacen "
                        + "WHERE ea.idEntradaAlmacen = ? FOR UPDATE")) {
                    p.setInt(1, idEntrada);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("La entrada " + idEntrada + " ya no existe.");
                        }
                        if (rs.getInt(2) != 1) {
                            throw new ErrorNegocio("La entrada " + idEntrada + " ya estaba cancelada.");
                        }
                        idAlmacen = rs.getInt(1);
                    }
                }
                int dev = DevolucionesServicio.contarDevoluciones(c, idEntrada);
                if (dev > 0) {
                    throw new ErrorNegocio("La entrada " + idEntrada + " tiene " + (dev == 1
                            ? "una devolución al proveedor" : dev + " devoluciones al proveedor") + ". Cancele primero "
                            + (dev == 1 ? "la devolución" : "las devoluciones") + ".");
                }
                Map<Integer, Double> sale = new LinkedHashMap<>();
                List<int[]> detalles = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("SELECT idDetalleEntradas, idInsumos, Cantidad "
                        + "FROM detalleentradas WHERE idEntradaAlmacen = ? AND Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idEntrada);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            detalles.add(new int[] {rs.getInt(1), rs.getInt(2)});
                            sale.merge(rs.getInt(2), rs.getDouble(3), Double::sum);
                        }
                    }
                }
                if (idAlmacen > 0) {
                    List<Inventario.Faltante> f = Inventario.faltantes(c, idAlmacen, sale);
                    if (!f.isEmpty()) {
                        throw new ErrorNegocio(Inventario.mensajeCancelacion(f, "Si la mercancía ya se usó, corrija "
                                + "la entrada con la cantidad que sí llegó, o haga un ajuste de inventario."));
                    }
                }
                LocalDate hoy = LocalDate.now();
                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE entradaalmacen SET Estado = 0, FechaCancelado = ? WHERE idEntradaAlmacen = ?")) {
                    p.setDate(1, Date.valueOf(hoy));
                    p.setInt(2, idEntrada);
                    p.executeUpdate();
                }
                for (int[] d : detalles) {
                    cancelarDetalle(c, d[0], hoy);
                }
                for (Map.Entry<Integer, Double> e : sale.entrySet()) {
                    Inventario.sacar(c, idAlmacen, e.getKey(), e.getValue());
                }
                c.commit();
                cambios.registrar("entradaalmacen", "DELETE", idEntrada);
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
    }

    // ============================================================================================ apoyo

    /** Reglas de captura (las mismas para alta y modificación). */
    public static void validar(Captura k) {
        if (k.idProveedor() <= 0) {
            throw new ErrorNegocio("Elija el proveedor.");
        }
        if (k.fecha() == null) {
            throw new ErrorNegocio("Indique la fecha de la entrada.");
        }
        if (k.fecha().isAfter(LocalDate.now())) {
            throw new ErrorNegocio("La fecha de la entrada no puede ser futura.");
        }
        String d = texto(k.documento());
        if (d.isEmpty()) {
            throw new ErrorNegocio("Indique el número del documento del proveedor (factura, remisión, nota…); "
                    + "si no tiene, escriba S/N.");
        }
        if (d.length() > MAX_DOCUMENTO) {
            throw new ErrorNegocio("El documento admite hasta " + MAX_DOCUMENTO + " caracteres.");
        }
        if (texto(k.observaciones()).length() > MAX_OBSERVACIONES) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBSERVACIONES + " caracteres.");
        }
        if (k.renglones().isEmpty()) {
            throw new ErrorNegocio("Agregue los insumos que entran.");
        }
        Set<Integer> vistos = new HashSet<>();
        for (Renglon r : k.renglones()) {
            if (!(r.cantidad() > 0)) {
                throw new ErrorNegocio("Hay insumos con cantidad cero: capture lo que entra o quítelos.");
            }
            if (!vistos.add(r.idInsumo())) {
                throw new ErrorNegocio("Un insumo está repetido en la entrada: sume las cantidades en un solo renglón.");
            }
        }
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    private static int llave(PreparedStatement p) throws SQLException {
        try (ResultSet k = p.getGeneratedKeys()) {
            k.next();
            return k.getInt(1);
        }
    }

    private static void insertarDetalle(Connection c, int idEntrada, Renglon r) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO detalleentradas (idEntradaAlmacen, idInsumos, "
                + "Cantidad, Estado) VALUES (?,?,?,1)")) {
            p.setInt(1, idEntrada);
            p.setInt(2, r.idInsumo());
            p.setDouble(3, r.cantidad());
            p.executeUpdate();
        }
    }

    private static void cancelarDetalle(Connection c, int idDetalle, LocalDate hoy) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "UPDATE detalleentradas SET Estado = 0, FechaCancelado = ? WHERE idDetalleEntradas = ?")) {
            p.setDate(1, Date.valueOf(hoy));
            p.setInt(2, idDetalle);
            p.executeUpdate();
        }
    }
}
