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
 * Traspasos entre almacenes de la empresa: {@code traspaso_almacen} + {@code detalle_traspaso}. Fuente única para la
 * pestaña JavaFX y la Swing de respaldo. Guardar, modificar y cancelar son todo o nada; lo que se mueve pasa por
 * {@link Inventario#trasladar} (la existencia global no cambia). Lo que sale del origen se revisa contra el origen; lo
 * que regresa (bajar, quitar, cancelar) se revisa contra el destino, porque pudo haberse usado ahí. Origen y destino no
 * cambian una vez guardado. Cancelar no borra: Estado 0.
 */
public class TraspasosServicio {

    public static final int MAX_REFERENCIA = 25;
    public static final int MAX_OBSERVACIONES = 150;

    /** Un traspaso para la lista. */
    public record Traspaso(int id, LocalDate fecha, int idOrigen, String origen, int idDestino, String destino,
            String referencia, String observaciones, int insumos, boolean activo, LocalDate fechaCancelado,
            LocalDateTime registrado) {

        /** ¿Sale del almacén dado? (si no, entra a él). */
        public boolean saleDe(int idAlmacen) {
            return idOrigen == idAlmacen;
        }
    }

    /** Un insumo de un traspaso guardado. */
    public record Linea(int idDetalle, int idInsumo, String insumo, String categoria, double cantidad) {
    }

    /** Un renglón capturado. */
    public record Renglon(int idInsumo, double cantidad) {
    }

    /** Lo capturado en la ficha (el origen es el almacén de la pantalla). */
    public record Captura(int idDestino, LocalDate fecha, String referencia, String observaciones,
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

    /** Propuesta de traspaso de regreso: del destino original al origen, con lo que todavía hay. */
    public record Regreso(int idOrigen, int idDestino, List<Renglon> renglones, String referencia) {
    }

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public TraspasosServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public TraspasosServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ============================================================================================ consultas

    /**
     * Traspasos en que el almacén es origen o destino (más recientes primero); {@code idAlmacen} 0 = todos los de la
     * empresa. Fechas opcionales (null = sin límite).
     */
    public List<Traspaso> listar(int idEmpresa, int idAlmacen, LocalDate desde, LocalDate hasta, boolean conCanceladas)
            throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT t.idTraspaso, t.FechaMov, t.idAlmacenOrigen, ao.Nombre, "
                + "t.idAlmacenDestino, ad.Nombre, IFNULL(t.OrdenTraspaso,''), IFNULL(t.Observaciones,''), "
                + "(SELECT COUNT(*) FROM detalle_traspaso d WHERE d.idTraspaso = t.idTraspaso "
                + "   AND (d.Estado = 1 OR (t.Estado = 0 AND d.FechaCancelado <=> t.FechaCancelado))), "
                + "t.Estado, t.FechaCancelado, t.FechaRegistro FROM traspaso_almacen t "
                + "JOIN almacenes ao ON ao.idAlmacen = t.idAlmacenOrigen "
                + "JOIN almacenes ad ON ad.idAlmacen = t.idAlmacenDestino WHERE t.idEmpresa = ?");
        if (idAlmacen > 0) {
            sql.append(" AND (t.idAlmacenOrigen = ? OR t.idAlmacenDestino = ?)");
        }
        if (!conCanceladas) {
            sql.append(" AND t.Estado = 1");
        }
        if (desde != null) {
            sql.append(" AND t.FechaMov >= ?");
        }
        if (hasta != null) {
            sql.append(" AND t.FechaMov <= ?");
        }
        sql.append(" ORDER BY t.FechaMov DESC, t.idTraspaso DESC");
        List<Traspaso> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql.toString())) {
            int i = 1;
            p.setInt(i++, idEmpresa);
            if (idAlmacen > 0) {
                p.setInt(i++, idAlmacen);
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
                    l.add(new Traspaso(rs.getInt(1), rs.getDate(2).toLocalDate(), rs.getInt(3), rs.getString(4),
                            rs.getInt(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getInt(9),
                            rs.getInt(10) == 1, can == null ? null : can.toLocalDate(),
                            reg == null ? null : reg.toLocalDateTime()));
                }
            }
        }
        return l;
    }

    /** Los insumos de un traspaso (de uno cancelado, los que tenía al cancelarse). */
    public List<Linea> detalle(int idTraspaso) throws SQLException {
        List<Linea> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement("SELECT d.idDetalleTraspaso, "
                + "d.idInsumos, i.Nombre, IFNULL(i.Categoria,''), d.Cantidad FROM detalle_traspaso d "
                + "JOIN traspaso_almacen t ON t.idTraspaso = d.idTraspaso JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "WHERE d.idTraspaso = ? AND (d.Estado = 1 OR (t.Estado = 0 AND d.FechaCancelado <=> t.FechaCancelado)) "
                + "ORDER BY i.Nombre")) {
            p.setInt(1, idTraspaso);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getDouble(5)));
                }
            }
        }
        return l;
    }

    /** Existencia actual en el almacén de cada insumo pedido. */
    public Map<Integer, Double> existencias(int idAlmacen, java.util.Collection<Integer> insumos) throws SQLException {
        Map<Integer, Double> m = new HashMap<>();
        try (Connection c = conexiones.abrir()) {
            for (int id : insumos) {
                m.put(id, Inventario.existencia(c, idAlmacen, id));
            }
        }
        return m;
    }

    /**
     * Propone el traspaso de regreso de uno activo: del destino al origen, cada insumo hasta lo traspasado y sin pasar
     * de lo que hay en el destino. No guarda nada.
     *
     * @throws ErrorNegocio cancelado, o ya no queda nada en el destino
     */
    public Regreso regreso(int idTraspaso) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            int origen, destino;
            boolean activo;
            try (PreparedStatement p = c.prepareStatement(
                    "SELECT idAlmacenOrigen, idAlmacenDestino, Estado FROM traspaso_almacen WHERE idTraspaso = ?")) {
                p.setInt(1, idTraspaso);
                try (ResultSet rs = p.executeQuery()) {
                    if (!rs.next()) {
                        throw new ErrorNegocio("El traspaso " + idTraspaso + " ya no existe.");
                    }
                    origen = rs.getInt(1);
                    destino = rs.getInt(2);
                    activo = rs.getInt(3) == 1;
                }
            }
            if (!activo) {
                throw new ErrorNegocio("El traspaso " + idTraspaso + " está cancelado: no hay nada que regresar.");
            }
            List<Renglon> r = new ArrayList<>();
            try (PreparedStatement p = c.prepareStatement("SELECT idInsumos, SUM(Cantidad) FROM detalle_traspaso "
                    + "WHERE idTraspaso = ? AND Estado = 1 GROUP BY idInsumos")) {
                p.setInt(1, idTraspaso);
                try (ResultSet rs = p.executeQuery()) {
                    while (rs.next()) {
                        double hay = Inventario.existencia(c, destino, rs.getInt(1));
                        double q = Math.min(rs.getDouble(2), hay);
                        if (q > Inventario.TOLERANCIA) {
                            r.add(new Renglon(rs.getInt(1), q));
                        }
                    }
                }
            }
            if (r.isEmpty()) {
                throw new ErrorNegocio("En el almacén destino ya no queda nada de lo que llegó con el traspaso "
                        + idTraspaso + ".");
            }
            return new Regreso(destino, origen, r, "Regreso T-" + idTraspaso);
        }
    }

    // ============================================================================================ guardar

    /**
     * Da de alta el traspaso del almacén {@code idOrigen} al destino de la captura y mueve la existencia. Devuelve el
     * folio.
     *
     * @throws ErrorNegocio datos inválidos, destino inválido, o no alcanza la existencia del origen
     */
    public int guardar(int idEmpresa, int idOrigen, Captura k) throws SQLException {
        validar(k);
        if (idOrigen <= 0) {
            throw new ErrorNegocio("Elija el almacén de origen.");
        }
        if (idOrigen == k.idDestino()) {
            throw new ErrorNegocio("El almacén de origen y el de destino no pueden ser el mismo.");
        }
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                revisarDestino(c, idEmpresa, k.idDestino());
                Map<Integer, Double> sale = new LinkedHashMap<>();
                k.renglones().forEach(r -> sale.put(r.idInsumo(), r.cantidad()));
                revisar(c, idOrigen, sale, "No alcanza la existencia del almacén de origen.",
                        "Ajuste las cantidades.");
                int id;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO traspaso_almacen (FechaMov, "
                        + "idAlmacenOrigen, idAlmacenDestino, Observaciones, OrdenTraspaso, Estado, idEmpresa) "
                        + "VALUES (?,?,?,?,?,1,?)", Statement.RETURN_GENERATED_KEYS)) {
                    p.setDate(1, Date.valueOf(k.fecha()));
                    p.setInt(2, idOrigen);
                    p.setInt(3, k.idDestino());
                    p.setString(4, nulo(k.observaciones()));
                    p.setString(5, nulo(k.referencia()));
                    p.setInt(6, idEmpresa);
                    p.executeUpdate();
                    try (ResultSet g = p.getGeneratedKeys()) {
                        g.next();
                        id = g.getInt(1);
                    }
                }
                for (Renglon r : k.renglones()) {
                    insertarDetalle(c, id, r);
                    Inventario.trasladar(c, idOrigen, k.idDestino(), r.idInsumo(), r.cantidad());
                }
                c.commit();
                cambios.registrar("traspaso_almacen", "INSERT", id);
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
     * Modifica un traspaso guardado: fecha, referencia, observaciones, cantidades, insumos agregados y quitados (el
     * destino no cambia). Lo que sube sale del origen; lo que baja o se quita regresa del destino, si todavía está.
     *
     * @throws ErrorNegocio datos inválidos, traspaso cancelado, cambio de destino, o no alcanza la existencia
     */
    public Cambios modificar(int idTraspaso, Captura k) throws SQLException {
        validar(k);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int origen, destino;
                LocalDate fecha;
                String referencia, observaciones;
                try (PreparedStatement p = c.prepareStatement("SELECT idAlmacenOrigen, idAlmacenDestino, FechaMov, "
                        + "IFNULL(OrdenTraspaso,''), IFNULL(Observaciones,''), Estado FROM traspaso_almacen "
                        + "WHERE idTraspaso = ? FOR UPDATE")) {
                    p.setInt(1, idTraspaso);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("El traspaso " + idTraspaso + " ya no existe.");
                        }
                        if (rs.getInt(6) != 1) {
                            throw new ErrorNegocio("El traspaso " + idTraspaso + " está cancelado: no se puede "
                                    + "modificar.");
                        }
                        origen = rs.getInt(1);
                        destino = rs.getInt(2);
                        fecha = rs.getDate(3).toLocalDate();
                        referencia = rs.getString(4);
                        observaciones = rs.getString(5);
                    }
                }
                if (k.idDestino() != destino) {
                    throw new ErrorNegocio("El destino de un traspaso guardado no se cambia: cancélelo (o haga el "
                            + "traspaso de regreso) y registre uno nuevo.");
                }
                Map<Integer, Linea> guardado = new LinkedHashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT d.idDetalleTraspaso, d.idInsumos, i.Nombre, "
                        + "d.Cantidad FROM detalle_traspaso d JOIN insumos i ON i.idInsumos = d.idInsumos "
                        + "WHERE d.idTraspaso = ? AND d.Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idTraspaso);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            guardado.put(rs.getInt(2), new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), "",
                                    rs.getDouble(4)));
                        }
                    }
                }
                Map<Integer, Double> capturado = new HashMap<>();
                k.renglones().forEach(r -> capturado.put(r.idInsumo(), r.cantidad()));
                Map<Integer, Double> saleOrigen = new LinkedHashMap<>(), regresaDestino = new LinkedHashMap<>();
                for (Renglon r : k.renglones()) {
                    Linea g = guardado.get(r.idInsumo());
                    double antes = g == null ? 0 : g.cantidad();
                    if (r.cantidad() > antes + Inventario.TOLERANCIA) {
                        saleOrigen.put(r.idInsumo(), r.cantidad() - antes);
                    } else if (r.cantidad() < antes - Inventario.TOLERANCIA) {
                        regresaDestino.put(r.idInsumo(), antes - r.cantidad());
                    }
                }
                for (Linea g : guardado.values()) {
                    if (!capturado.containsKey(g.idInsumo())) {
                        regresaDestino.put(g.idInsumo(), g.cantidad());
                    }
                }
                revisar(c, origen, saleOrigen, "No se puede guardar: no alcanza la existencia del almacén de origen "
                        + "para lo que se agrega o se aumenta.", "Ajuste las cantidades.");
                revisar(c, destino, regresaDestino, "No se puede guardar: parte de lo que se quita o se reduce ya se "
                        + "usó en el almacén destino.", "Deje la cantidad que sí está en el destino.");
                int agregados = 0, modificados = 0, quitados = 0;
                LocalDate hoy = LocalDate.now();
                for (Renglon r : k.renglones()) {
                    Linea g = guardado.get(r.idInsumo());
                    if (g == null) {
                        insertarDetalle(c, idTraspaso, r);
                        Inventario.trasladar(c, origen, destino, r.idInsumo(), r.cantidad());
                        agregados++;
                    } else if (Math.abs(r.cantidad() - g.cantidad()) > Inventario.TOLERANCIA) {
                        try (PreparedStatement p = c.prepareStatement(
                                "UPDATE detalle_traspaso SET Cantidad = ? WHERE idDetalleTraspaso = ?")) {
                            p.setDouble(1, r.cantidad());
                            p.setInt(2, g.idDetalle());
                            p.executeUpdate();
                        }
                        double dif = r.cantidad() - g.cantidad();
                        if (dif > 0) {
                            Inventario.trasladar(c, origen, destino, r.idInsumo(), dif);
                        } else {
                            Inventario.trasladar(c, destino, origen, r.idInsumo(), -dif);
                        }
                        modificados++;
                    }
                }
                for (Linea g : guardado.values()) {
                    if (!capturado.containsKey(g.idInsumo())) {
                        cancelarDetalle(c, g.idDetalle(), hoy);
                        Inventario.trasladar(c, destino, origen, g.idInsumo(), g.cantidad());
                        quitados++;
                    }
                }
                boolean datos = !k.fecha().equals(fecha) || !texto(k.referencia()).equals(referencia)
                        || !texto(k.observaciones()).equals(observaciones);
                if (datos) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE traspaso_almacen SET FechaMov = ?, "
                            + "OrdenTraspaso = ?, Observaciones = ? WHERE idTraspaso = ?")) {
                        p.setDate(1, Date.valueOf(k.fecha()));
                        p.setString(2, nulo(k.referencia()));
                        p.setString(3, nulo(k.observaciones()));
                        p.setInt(4, idTraspaso);
                        p.executeUpdate();
                    }
                }
                Cambios r = new Cambios(datos, agregados, modificados, quitados);
                if (!r.hubo()) {
                    c.rollback();
                    return r;
                }
                c.commit();
                cambios.registrar("traspaso_almacen", "UPDATE", idTraspaso);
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
     * Cancela el traspaso (Estado 0, no se borra) y regresa la mercancía del destino al origen.
     *
     * @throws ErrorNegocio ya cancelado, o parte de la mercancía ya se usó en el destino
     */
    public void cancelar(int idTraspaso) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int origen, destino;
                try (PreparedStatement p = c.prepareStatement("SELECT idAlmacenOrigen, idAlmacenDestino, Estado "
                        + "FROM traspaso_almacen WHERE idTraspaso = ? FOR UPDATE")) {
                    p.setInt(1, idTraspaso);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("El traspaso " + idTraspaso + " ya no existe.");
                        }
                        if (rs.getInt(3) != 1) {
                            throw new ErrorNegocio("El traspaso " + idTraspaso + " ya estaba cancelado.");
                        }
                        origen = rs.getInt(1);
                        destino = rs.getInt(2);
                    }
                }
                Map<Integer, Double> regresa = new LinkedHashMap<>();
                List<Integer> detalles = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("SELECT idDetalleTraspaso, idInsumos, Cantidad "
                        + "FROM detalle_traspaso WHERE idTraspaso = ? AND Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idTraspaso);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            detalles.add(rs.getInt(1));
                            regresa.merge(rs.getInt(2), rs.getDouble(3), Double::sum);
                        }
                    }
                }
                List<Inventario.Faltante> f = Inventario.faltantes(c, destino, regresa);
                if (!f.isEmpty()) {
                    throw new ErrorNegocio(Inventario.mensajeCancelacion(f, "Parte de la mercancía ya se usó en el "
                            + "almacén destino. En su lugar haga un traspaso de regreso con lo que sí hay."));
                }
                LocalDate hoy = LocalDate.now();
                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE traspaso_almacen SET Estado = 0, FechaCancelado = ? WHERE idTraspaso = ?")) {
                    p.setDate(1, Date.valueOf(hoy));
                    p.setInt(2, idTraspaso);
                    p.executeUpdate();
                }
                for (int d : detalles) {
                    cancelarDetalle(c, d, hoy);
                }
                for (Map.Entry<Integer, Double> e : regresa.entrySet()) {
                    Inventario.trasladar(c, destino, origen, e.getKey(), e.getValue());
                }
                c.commit();
                cambios.registrar("traspaso_almacen", "DELETE", idTraspaso);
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
        if (k.idDestino() <= 0) {
            throw new ErrorNegocio("Elija el almacén de destino.");
        }
        if (k.fecha() == null) {
            throw new ErrorNegocio("Indique la fecha del traspaso.");
        }
        if (k.fecha().isAfter(LocalDate.now())) {
            throw new ErrorNegocio("La fecha del traspaso no puede ser futura.");
        }
        if (texto(k.referencia()).length() > MAX_REFERENCIA) {
            throw new ErrorNegocio("La referencia admite hasta " + MAX_REFERENCIA + " caracteres.");
        }
        if (texto(k.observaciones()).length() > MAX_OBSERVACIONES) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBSERVACIONES + " caracteres.");
        }
        if (k.renglones().isEmpty()) {
            throw new ErrorNegocio("Agregue los insumos que se traspasan.");
        }
        Set<Integer> vistos = new HashSet<>();
        for (Renglon r : k.renglones()) {
            if (!(r.cantidad() > 0)) {
                throw new ErrorNegocio("Hay insumos con cantidad cero: capture lo que se traspasa o quítelos.");
            }
            if (!vistos.add(r.idInsumo())) {
                throw new ErrorNegocio("Un insumo está repetido en el traspaso: sume las cantidades en un solo "
                        + "renglón.");
            }
        }
    }

    private static void revisarDestino(Connection c, int idEmpresa, int idDestino) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT idEmpresa, Activo FROM almacenes WHERE idAlmacen = ?")) {
            p.setInt(1, idDestino);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next() || rs.getInt(1) != idEmpresa) {
                    throw new ErrorNegocio("El almacén de destino no es de la empresa.");
                }
                if (rs.getInt(2) != 1) {
                    throw new ErrorNegocio("El almacén de destino está inactivo.");
                }
            }
        }
    }

    private static void revisar(Connection c, int idAlmacen, Map<Integer, Double> cantidades, String titulo,
            String alternativa) throws SQLException {
        if (cantidades.isEmpty()) {
            return;
        }
        List<Inventario.Faltante> f = Inventario.faltantes(c, idAlmacen, cantidades);
        if (!f.isEmpty()) {
            StringBuilder sb = new StringBuilder(titulo).append("\n\n");
            for (Inventario.Faltante x : f) {
                sb.append("• ").append(x.insumo()).append(": se requieren ").append(Inventario.fmt(x.requerido()))
                        .append(", hay ").append(Inventario.fmt(x.disponible())).append('\n');
            }
            sb.append('\n').append(alternativa);
            throw new ErrorNegocio(sb.toString());
        }
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    private static String nulo(String s) {
        String t = texto(s);
        return t.isEmpty() ? null : t;
    }

    private static void insertarDetalle(Connection c, int idTraspaso, Renglon r) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO detalle_traspaso (idTraspaso, idInsumos, Cantidad, "
                + "Estado) VALUES (?,?,?,1)")) {
            p.setInt(1, idTraspaso);
            p.setInt(2, r.idInsumo());
            p.setDouble(3, r.cantidad());
            p.executeUpdate();
        }
    }

    private static void cancelarDetalle(Connection c, int idDetalle, LocalDate hoy) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "UPDATE detalle_traspaso SET Estado = 0, FechaCancelado = ? WHERE idDetalleTraspaso = ?")) {
            p.setDate(1, Date.valueOf(hoy));
            p.setInt(2, idDetalle);
            p.executeUpdate();
        }
    }
}
