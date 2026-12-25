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
 * Sobrantes de campo: {@code sobrantecampo} + {@code detallesobrantecampo}. Fuente única para la pestaña JavaFX y la
 * Swing de respaldo.
 *
 * <p>Regla (diseño aprobado 25-dic-2026): un sobrante sobró de UNA salida a campo ({@code idSalidaAlmacen}, V62).
 * Regresa al almacén de esa salida y hereda su predio, ciclo y lote; solo insumos de la salida; cada uno hasta lo que
 * salió menos lo ya regresado en otros sobrantes activos de ella. Bloquea (sustituye el aviso de jul-2026). Fecha no
 * anterior a la salida ni futura. Guardar, modificar y cancelar son todo o nada. Lo que baja o se cancela vuelve a
 * salir del almacén, así que debe estar todavía ahí. La salida no cambia una vez guardado (un sobrante viejo sin
 * salida puede ligarse al corregirlo, si la salida es del mismo almacén). Cancelar no borra: Estado 0.
 */
public class SobrantesServicio {

    public static final int MAX_OBSERVACIONES = 150;

    /** Un sobrante para la lista; {@code idSalida} 0 = sin salida ligada (anterior a la regla). */
    public record Sobrante(int id, LocalDate fecha, int idAlmacen, String almacen, int idSalida, String predio,
            String lote, String ciclo, String ordenTecnica, String observaciones, int insumos, boolean activo,
            LocalDate fechaCancelado, LocalDateTime registrado) {
    }

    /** Un insumo de un sobrante guardado. */
    public record Linea(int idDetalle, int idInsumo, String insumo, String categoria, double cantidad) {
    }

    /** Una salida a campo de la que todavía puede regresar algo. */
    public record SalidaSobrable(int id, LocalDate fecha, int idAlmacen, String almacen, int idPredio, String predio,
            int idLote, String lote, String ciclo, String ordenTecnica, int insumos) {

        /** Texto corto para combos y menús. */
        public String etiqueta() {
            return "S-" + id + " · " + fecha + " · " + lote + (ordenTecnica.isBlank() ? "" : " · " + ordenTecnica);
        }
    }

    /**
     * Un insumo de la salida con sus topes: {@code regresado} = en otros sobrantes activos (sin contar el que se
     * corrige); {@code existencia} = en el almacén ahora.
     */
    public record InsumoSalida(int idInsumo, String insumo, String categoria, double salio, double regresado,
            double existencia) {

        public double pendiente() {
            return Math.max(0, salio - regresado);
        }
    }

    /** Un renglón capturado. */
    public record Renglon(int idInsumo, double cantidad) {
    }

    /** Lo capturado: la salida fija almacén, predio, ciclo y lote. */
    public record Captura(int idSalida, LocalDate fecha, String observaciones, List<Renglon> renglones) {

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

    public SobrantesServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public SobrantesServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ============================================================================================ consultas

    /** Sobrantes que regresaron al almacén ({@code idAlmacen} 0 = todos los de la empresa), más recientes primero. */
    public List<Sobrante> listar(int idEmpresa, int idAlmacen, LocalDate desde, LocalDate hasta, boolean conCanceladas)
            throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT s.idSobrante, s.FechaMov, s.idAlmacen, a.Nombre, "
                + "IFNULL(s.idSalidaAlmacen,0), IFNULL(p.NombrePredio,''), IFNULL(l.NombreLote,''), "
                + "IFNULL(c.NombreCiclo,''), IFNULL(sa.OrdenTecnica,''), IFNULL(s.Observaciones,''), "
                + "(SELECT COUNT(*) FROM detallesobrantecampo x WHERE x.idSobrante = s.idSobrante "
                + "   AND (x.Estado = 1 OR (s.Estado = 0 AND x.FechaCancelado <=> s.FechaCancelado))), "
                + "s.Estado, s.FechaCancelado, s.FechaRegistro FROM sobrantecampo s "
                + "JOIN almacenes a ON a.idAlmacen = s.idAlmacen LEFT JOIN predios p ON p.idPredio = s.idPredio "
                + "LEFT JOIN lotes l ON l.idLote = s.idLote LEFT JOIN ciclos c ON c.idCiclos = s.idCiclos "
                + "LEFT JOIN salidaalmacen sa ON sa.idSalidaAlmacen = s.idSalidaAlmacen WHERE s.idEmpresa = ?");
        if (idAlmacen > 0) {
            sql.append(" AND s.idAlmacen = ?");
        }
        if (!conCanceladas) {
            sql.append(" AND s.Estado = 1");
        }
        if (desde != null) {
            sql.append(" AND s.FechaMov >= ?");
        }
        if (hasta != null) {
            sql.append(" AND s.FechaMov <= ?");
        }
        sql.append(" ORDER BY s.FechaMov DESC, s.idSobrante DESC");
        List<Sobrante> l = new ArrayList<>();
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
                    l.add(new Sobrante(rs.getInt(1), rs.getDate(2).toLocalDate(), rs.getInt(3), rs.getString(4),
                            rs.getInt(5), rs.getString(6), rs.getString(7), rs.getString(8), rs.getString(9),
                            rs.getString(10), rs.getInt(11), rs.getInt(12) == 1,
                            can == null ? null : can.toLocalDate(), reg == null ? null : reg.toLocalDateTime()));
                }
            }
        }
        return l;
    }

    /** Los insumos de un sobrante (de uno cancelado, los que tenía al cancelarse). */
    public List<Linea> detalle(int idSobrante) throws SQLException {
        List<Linea> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement("SELECT x.idDetalleSobrante, "
                + "x.idInsumos, i.Nombre, IFNULL(i.Categoria,''), x.Cantidad FROM detallesobrantecampo x "
                + "JOIN sobrantecampo s ON s.idSobrante = x.idSobrante JOIN insumos i ON i.idInsumos = x.idInsumos "
                + "WHERE x.idSobrante = ? AND (x.Estado = 1 OR (s.Estado = 0 AND x.FechaCancelado <=> s.FechaCancelado)) "
                + "ORDER BY i.Nombre")) {
            p.setInt(1, idSobrante);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getDouble(5)));
                }
            }
        }
        return l;
    }

    /**
     * Salidas activas del almacén (opcionalmente de un lote; 0 = todos) de las que todavía puede regresar algo, más
     * recientes primero.
     */
    public List<SalidaSobrable> salidasSobrables(int idEmpresa, int idAlmacen, int idLote) throws SQLException {
        List<SalidaSobrable> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(SQL_SALIDA
                + " WHERE pr.idEmpresa = ? AND ma.idAlmacen = ? AND sa.Estado = 1"
                + (idLote > 0 ? " AND sa.idLote = ?" : "") + " ORDER BY ma.FechaMov DESC, sa.idSalidaAlmacen DESC "
                + "LIMIT 300")) {
            p.setInt(1, idEmpresa);
            p.setInt(2, idAlmacen);
            if (idLote > 0) {
                p.setInt(3, idLote);
            }
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    SalidaSobrable s = salidaDe(rs);
                    if (tienePendiente(c, s.id())) {
                        l.add(s);
                    }
                }
            }
        }
        return l;
    }

    /** Una salida (para precargar el sobrante desde la pestaña Salidas). */
    public SalidaSobrable salida(int idSalida) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(SQL_SALIDA
                + " WHERE sa.idSalidaAlmacen = ?")) {
            p.setInt(1, idSalida);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) {
                    throw new ErrorNegocio("La salida " + idSalida + " ya no existe.");
                }
                return salidaDe(rs);
            }
        }
    }

    /**
     * Los insumos de la salida con lo que salió, lo regresado en otros sobrantes activos (sin contar
     * {@code idSobranteExcluir}; 0 = ninguno) y la existencia del almacén de la salida.
     */
    public List<InsumoSalida> insumosDeSalida(int idSalida, int idSobranteExcluir) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return insumosDeSalida(c, idSalida, idSobranteExcluir, almacenDe(c, idSalida));
        }
    }

    // ============================================================================================ guardar

    /**
     * Da de alta el sobrante de la salida de la captura y regresa la mercancía al almacén. Devuelve el folio.
     *
     * @throws ErrorNegocio datos inválidos, salida inválida, insumo ajeno a la salida o pasa de lo pendiente
     */
    public int guardar(int idEmpresa, Captura k) throws SQLException {
        validar(k);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                SalidaBloqueada s = bloquearSalida(c, idEmpresa, k.idSalida(), k.fecha());
                Map<Integer, Double> nuevo = new LinkedHashMap<>();
                k.renglones().forEach(r -> nuevo.put(r.idInsumo(), r.cantidad()));
                revisarTopes(c, s, 0, nuevo, Map.of());
                int id;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO sobrantecampo (FechaMov, idAlmacen, idPredio, "
                        + "idLote, idCiclos, idSalidaAlmacen, Observaciones, Estado, idEmpresa) VALUES (?,?,?,?,?,?,?,1,?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    p.setDate(1, Date.valueOf(k.fecha()));
                    p.setInt(2, s.idAlmacen());
                    p.setInt(3, s.idPredio());
                    p.setInt(4, s.idLote());
                    p.setInt(5, s.idCiclos());
                    p.setInt(6, s.id());
                    p.setString(7, nulo(k.observaciones()));
                    p.setInt(8, idEmpresa);
                    p.executeUpdate();
                    try (ResultSet g = p.getGeneratedKeys()) {
                        g.next();
                        id = g.getInt(1);
                    }
                }
                for (Renglon r : k.renglones()) {
                    insertarDetalle(c, id, r);
                    Inventario.entrar(c, s.idAlmacen(), r.idInsumo(), r.cantidad());
                }
                c.commit();
                cambios.registrar("sobrantecampo", "INSERT", id);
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
     * Corrige un sobrante guardado. Lo que sube entra al almacén (dentro del tope de la salida); lo que baja o se
     * quita vuelve a salir del almacén, si todavía está. La salida no cambia (la de un sobrante viejo se fija aquí).
     *
     * @throws ErrorNegocio datos inválidos, cancelado, otra salida, pasa de los topes o ya no está en el almacén
     */
    public Cambios modificar(int idSobrante, Captura k) throws SQLException {
        validar(k);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idEmpresa, idAlmacen, idSalida;
                LocalDate fecha;
                String observaciones;
                try (PreparedStatement p = c.prepareStatement("SELECT idEmpresa, idAlmacen, IFNULL(idSalidaAlmacen,0), "
                        + "FechaMov, IFNULL(Observaciones,''), Estado FROM sobrantecampo WHERE idSobrante = ? FOR UPDATE")) {
                    p.setInt(1, idSobrante);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("El sobrante " + idSobrante + " ya no existe.");
                        }
                        if (rs.getInt(6) != 1) {
                            throw new ErrorNegocio("El sobrante " + idSobrante + " está cancelado: no se puede "
                                    + "modificar.");
                        }
                        idEmpresa = rs.getInt(1);
                        idAlmacen = rs.getInt(2);
                        idSalida = rs.getInt(3);
                        fecha = rs.getDate(4).toLocalDate();
                        observaciones = rs.getString(5);
                    }
                }
                if (idSalida > 0 && k.idSalida() != idSalida) {
                    throw new ErrorNegocio("La salida de un sobrante guardado no se cambia: cancélelo y registre otro.");
                }
                SalidaBloqueada s = bloquearSalida(c, idEmpresa, k.idSalida(), k.fecha());
                boolean ligar = idSalida == 0;
                if (ligar && s.idAlmacen() != idAlmacen) {
                    throw new ErrorNegocio("La salida " + k.idSalida() + " es de otro almacén que este sobrante.");
                }
                Map<Integer, Linea> guardado = new LinkedHashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT x.idDetalleSobrante, x.idInsumos, i.Nombre, "
                        + "x.Cantidad FROM detallesobrantecampo x JOIN insumos i ON i.idInsumos = x.idInsumos "
                        + "WHERE x.idSobrante = ? AND x.Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idSobrante);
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
                revisarTopes(c, s, idSobrante, nuevo, antes);
                // lo que baja o se quita vuelve a salir del almacén: debe estar
                Map<Integer, Double> sale = new LinkedHashMap<>();
                for (Linea g : guardado.values()) {
                    double q = nuevo.getOrDefault(g.idInsumo(), 0.0);
                    if (q < g.cantidad() - Inventario.TOLERANCIA) {
                        sale.put(g.idInsumo(), g.cantidad() - q);
                    }
                }
                if (!sale.isEmpty()) {
                    List<Inventario.Faltante> f = Inventario.faltantes(c, idAlmacen, sale);
                    if (!f.isEmpty()) {
                        StringBuilder m = new StringBuilder("No se puede guardar: parte de lo que se reduce o se quita "
                                + "ya no está en el almacén (volvió a salir).\n\n");
                        for (Inventario.Faltante x : f) {
                            m.append("• ").append(x.insumo()).append(": se quieren sacar ")
                                    .append(Inventario.fmt(x.requerido())).append(", hay ")
                                    .append(Inventario.fmt(x.disponible())).append('\n');
                        }
                        m.append("\nSi la cantidad era otra, corrija la salida posterior o haga un ajuste de inventario.");
                        throw new ErrorNegocio(m.toString());
                    }
                }
                int agregados = 0, modificados = 0, quitados = 0;
                LocalDate hoy = LocalDate.now();
                for (Renglon r : k.renglones()) {
                    Linea g = guardado.get(r.idInsumo());
                    if (g == null) {
                        insertarDetalle(c, idSobrante, r);
                        Inventario.entrar(c, idAlmacen, r.idInsumo(), r.cantidad());
                        agregados++;
                    } else if (Math.abs(r.cantidad() - g.cantidad()) > Inventario.TOLERANCIA) {
                        try (PreparedStatement p = c.prepareStatement(
                                "UPDATE detallesobrantecampo SET Cantidad = ? WHERE idDetalleSobrante = ?")) {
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
                        modificados++;
                    }
                }
                for (Linea g : guardado.values()) {
                    if (!nuevo.containsKey(g.idInsumo())) {
                        cancelarDetalle(c, g.idDetalle(), hoy);
                        Inventario.sacar(c, idAlmacen, g.idInsumo(), g.cantidad());
                        quitados++;
                    }
                }
                boolean datos = ligar || !k.fecha().equals(fecha) || !texto(k.observaciones()).equals(observaciones);
                if (datos) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE sobrantecampo SET FechaMov = ?, "
                            + "Observaciones = ?, idSalidaAlmacen = ?, idPredio = ?, idLote = ?, idCiclos = ? "
                            + "WHERE idSobrante = ?")) {
                        p.setDate(1, Date.valueOf(k.fecha()));
                        p.setString(2, nulo(k.observaciones()));
                        p.setInt(3, s.id());
                        p.setInt(4, s.idPredio());
                        p.setInt(5, s.idLote());
                        p.setInt(6, s.idCiclos());
                        p.setInt(7, idSobrante);
                        p.executeUpdate();
                    }
                }
                Cambios r = new Cambios(datos, agregados, modificados, quitados);
                if (!r.hubo()) {
                    c.rollback();
                    return r;
                }
                c.commit();
                cambios.registrar("sobrantecampo", "UPDATE", idSobrante);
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
     * Cancela el sobrante (Estado 0, no se borra): lo regresado vuelve a salir del almacén.
     *
     * @throws ErrorNegocio ya cancelado, o parte ya no está en el almacén
     */
    public void cancelar(int idSobrante) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idAlmacen;
                try (PreparedStatement p = c.prepareStatement(
                        "SELECT idAlmacen, Estado FROM sobrantecampo WHERE idSobrante = ? FOR UPDATE")) {
                    p.setInt(1, idSobrante);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("El sobrante " + idSobrante + " ya no existe.");
                        }
                        if (rs.getInt(2) != 1) {
                            throw new ErrorNegocio("El sobrante " + idSobrante + " ya estaba cancelado.");
                        }
                        idAlmacen = rs.getInt(1);
                    }
                }
                Map<Integer, Double> sale = new LinkedHashMap<>();
                List<Integer> detalles = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("SELECT idDetalleSobrante, idInsumos, Cantidad "
                        + "FROM detallesobrantecampo WHERE idSobrante = ? AND Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idSobrante);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            detalles.add(rs.getInt(1));
                            sale.merge(rs.getInt(2), rs.getDouble(3), Double::sum);
                        }
                    }
                }
                List<Inventario.Faltante> f = Inventario.faltantes(c, idAlmacen, sale);
                if (!f.isEmpty()) {
                    throw new ErrorNegocio(Inventario.mensajeCancelacion(f, "Parte de lo que regresó ya volvió a "
                            + "salir del almacén. Corrija el sobrante con lo que sí está, o haga un ajuste."));
                }
                LocalDate hoy = LocalDate.now();
                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE sobrantecampo SET Estado = 0, FechaCancelado = ? WHERE idSobrante = ?")) {
                    p.setDate(1, Date.valueOf(hoy));
                    p.setInt(2, idSobrante);
                    p.executeUpdate();
                }
                for (int d : detalles) {
                    cancelarDetalle(c, d, hoy);
                }
                for (Map.Entry<Integer, Double> x : sale.entrySet()) {
                    Inventario.sacar(c, idAlmacen, x.getKey(), x.getValue());
                }
                c.commit();
                cambios.registrar("sobrantecampo", "DELETE", idSobrante);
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
        if (k.idSalida() <= 0) {
            throw new ErrorNegocio("Elija la salida a campo de la que sobró.");
        }
        if (k.fecha() == null) {
            throw new ErrorNegocio("Indique la fecha del sobrante.");
        }
        if (k.fecha().isAfter(LocalDate.now())) {
            throw new ErrorNegocio("La fecha del sobrante no puede ser futura.");
        }
        if (texto(k.observaciones()).length() > MAX_OBSERVACIONES) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBSERVACIONES + " caracteres.");
        }
        if (k.renglones().isEmpty()) {
            throw new ErrorNegocio("Capture lo que regresa de al menos un insumo.");
        }
        Set<Integer> vistos = new HashSet<>();
        for (Renglon r : k.renglones()) {
            if (!(r.cantidad() > 0)) {
                throw new ErrorNegocio("Hay insumos con cantidad cero: capture lo que regresa o quítelos.");
            }
            if (!vistos.add(r.idInsumo())) {
                throw new ErrorNegocio("Un insumo está repetido en el sobrante: sume las cantidades en un solo "
                        + "renglón.");
            }
        }
    }

    /** Lo regresado de la salida por insumo en sobrantes activos (sin contar {@code idSobranteExcluir}). */
    static Map<Integer, Double> regresadoPorInsumo(Connection c, int idSalida, int idSobranteExcluir)
            throws SQLException {
        Map<Integer, Double> m = new HashMap<>();
        try (PreparedStatement p = c.prepareStatement("SELECT x.idInsumos, SUM(x.Cantidad) FROM detallesobrantecampo x "
                + "JOIN sobrantecampo s ON s.idSobrante = x.idSobrante WHERE s.idSalidaAlmacen = ? AND s.Estado = 1 "
                + "AND x.Estado = 1 AND s.idSobrante <> ? GROUP BY x.idInsumos")) {
            p.setInt(1, idSalida);
            p.setInt(2, idSobranteExcluir);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    m.put(rs.getInt(1), rs.getDouble(2));
                }
            }
        }
        return m;
    }

    private record SalidaBloqueada(int id, int idAlmacen, int idPredio, int idLote, int idCiclos) {
    }

    /** Bloquea la salida (serializa sobrantes simultáneos de la misma) y revisa que sirva. */
    private static SalidaBloqueada bloquearSalida(Connection c, int idEmpresa, int idSalida, LocalDate fecha)
            throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT pr.idEmpresa, sa.Estado, IFNULL(ma.idAlmacen,0), "
                + "sa.idPredio, sa.idLote, sa.idCiclos, ma.FechaMov FROM salidaalmacen sa "
                + "JOIN movalmacen ma ON ma.idMovAlmacen = sa.idMovAlmacen JOIN predios pr ON pr.idPredio = sa.idPredio "
                + "WHERE sa.idSalidaAlmacen = ? FOR UPDATE")) {
            p.setInt(1, idSalida);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next() || rs.getInt(1) != idEmpresa) {
                    throw new ErrorNegocio("La salida " + idSalida + " no es de la empresa.");
                }
                if (rs.getInt(2) != 1) {
                    throw new ErrorNegocio("La salida " + idSalida + " está cancelada: no pudo sobrar nada de ella.");
                }
                if (rs.getInt(3) <= 0) {
                    throw new ErrorNegocio("La salida " + idSalida + " no tiene almacén.");
                }
                LocalDate salio = rs.getDate(7).toLocalDate();
                if (fecha.isBefore(salio)) {
                    throw new ErrorNegocio("El sobrante no puede ser anterior a la salida (" + salio + ").");
                }
                return new SalidaBloqueada(idSalida, rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6));
            }
        }
    }

    /** Cada insumo debe ser de la salida y no pasar de lo que salió menos lo regresado en otros sobrantes. */
    private static void revisarTopes(Connection c, SalidaBloqueada s, int idSobrante, Map<Integer, Double> nuevo,
            Map<Integer, Double> antes) throws SQLException {
        Map<Integer, InsumoSalida> ins = new HashMap<>();
        for (InsumoSalida x : insumosDeSalida(c, s.id(), idSobrante, 0)) {
            ins.put(x.idInsumo(), x);
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<Integer, Double> r : nuevo.entrySet()) {
            InsumoSalida x = ins.get(r.getKey());
            if (x == null) {
                sb.append("• Insumo ").append(r.getKey()).append(": no salió en la salida ").append(s.id()).append('\n');
                continue;
            }
            if (r.getValue() > x.pendiente() + Inventario.TOLERANCIA) {
                sb.append("• ").append(x.insumo()).append(": salieron ").append(Inventario.fmt(x.salio()));
                if (x.regresado() > Inventario.TOLERANCIA) {
                    sb.append(" y ya regresaron ").append(Inventario.fmt(x.regresado()));
                }
                sb.append("; pueden regresar hasta ").append(Inventario.fmt(x.pendiente())).append('\n');
            }
        }
        if (sb.length() > 0) {
            throw new ErrorNegocio("No puede sobrar más de lo que salió en la salida " + s.id() + ".\n\n" + sb
                    + "\nAjuste las cantidades.");
        }
    }

    private static List<InsumoSalida> insumosDeSalida(Connection c, int idSalida, int idSobranteExcluir, int idAlmacen)
            throws SQLException {
        Map<Integer, Double> reg = regresadoPorInsumo(c, idSalida, idSobranteExcluir);
        List<InsumoSalida> l = new ArrayList<>();
        try (PreparedStatement p = c.prepareStatement("SELECT d.idInsumos, i.Nombre, IFNULL(i.Categoria,''), "
                + "SUM(d.Cantidad) FROM detallesalidas d JOIN insumos i ON i.idInsumos = d.idInsumos "
                + "WHERE d.idSalidaAlmacen = ? AND d.Estado = 1 GROUP BY d.idInsumos, i.Nombre, i.Categoria "
                + "ORDER BY i.Nombre")) {
            p.setInt(1, idSalida);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt(1);
                    l.add(new InsumoSalida(id, rs.getString(2), rs.getString(3), rs.getDouble(4),
                            reg.getOrDefault(id, 0.0), idAlmacen > 0 ? Inventario.existencia(c, idAlmacen, id) : 0));
                }
            }
        }
        return l;
    }

    private static int almacenDe(Connection c, int idSalida) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT IFNULL(ma.idAlmacen,0) FROM salidaalmacen sa "
                + "JOIN movalmacen ma ON ma.idMovAlmacen = sa.idMovAlmacen WHERE sa.idSalidaAlmacen = ?")) {
            p.setInt(1, idSalida);
            try (ResultSet rs = p.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private static boolean tienePendiente(Connection c, int idSalida) throws SQLException {
        for (InsumoSalida x : insumosDeSalida(c, idSalida, 0, 0)) {
            if (x.pendiente() > Inventario.TOLERANCIA) {
                return true;
            }
        }
        return false;
    }

    private static final String SQL_SALIDA = "SELECT sa.idSalidaAlmacen, ma.FechaMov, IFNULL(ma.idAlmacen,0), "
            + "IFNULL(a.Nombre,''), sa.idPredio, pr.NombrePredio, sa.idLote, l.NombreLote, IFNULL(c.NombreCiclo,''), "
            + "IFNULL(sa.OrdenTecnica,''), (SELECT COUNT(*) FROM detallesalidas d WHERE d.idSalidaAlmacen = "
            + "sa.idSalidaAlmacen AND d.Estado = 1) FROM salidaalmacen sa "
            + "JOIN movalmacen ma ON ma.idMovAlmacen = sa.idMovAlmacen LEFT JOIN almacenes a ON a.idAlmacen = ma.idAlmacen "
            + "JOIN predios pr ON pr.idPredio = sa.idPredio JOIN lotes l ON l.idLote = sa.idLote "
            + "LEFT JOIN ciclos c ON c.idCiclos = sa.idCiclos";

    private static SalidaSobrable salidaDe(ResultSet rs) throws SQLException {
        return new SalidaSobrable(rs.getInt(1), rs.getDate(2).toLocalDate(), rs.getInt(3), rs.getString(4),
                rs.getInt(5), rs.getString(6), rs.getInt(7), rs.getString(8), rs.getString(9), rs.getString(10),
                rs.getInt(11));
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    private static String nulo(String s) {
        String t = texto(s);
        return t.isEmpty() ? null : t;
    }

    private static void insertarDetalle(Connection c, int idSobrante, Renglon r) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO detallesobrantecampo (idSobrante, idInsumos, "
                + "Cantidad, Estado) VALUES (?,?,?,1)")) {
            p.setInt(1, idSobrante);
            p.setInt(2, r.idInsumo());
            p.setDouble(3, r.cantidad());
            p.executeUpdate();
        }
    }

    private static void cancelarDetalle(Connection c, int idDetalle, LocalDate hoy) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("UPDATE detallesobrantecampo SET Estado = 0, FechaCancelado = ? "
                + "WHERE idDetalleSobrante = ?")) {
            p.setDate(1, Date.valueOf(hoy));
            p.setInt(2, idDetalle);
            p.executeUpdate();
        }
    }
}
