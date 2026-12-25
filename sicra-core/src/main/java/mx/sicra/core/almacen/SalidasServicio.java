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
 * Salidas de almacén a campo: {@code movalmacen} (TipoMov 0) + {@code salidaalmacen} + {@code detallesalidas}. Fuente
 * única para la pestaña JavaFX y la Swing de respaldo. Guardar, modificar y cancelar son todo o nada y mueven el
 * inventario por {@link Inventario}; lo que sale se revisa contra la existencia del almacén (todo junto, diciendo qué
 * falta). Cancelar no borra: deja la salida en Estado 0 y regresa la mercancía.
 *
 * <p>Sobrantes: un sobrante sobró de UNA salida ({@code sobrantecampo.idSalidaAlmacen}). Por eso una salida con
 * sobrantes activos no se cancela ni cambia de destino, y la cantidad de un insumo no puede quedar por debajo de lo que
 * ya regresó como sobrante de ella.
 */
public class SalidasServicio {

    public static final int MAX_ORDEN_TECNICA = 25;
    public static final int MAX_OBSERVACIONES = 150;

    /** Una salida para la lista. {@code sobrantes} = sobrantes activos ligados a ella. */
    public record Salida(int id, int idMovAlmacen, int idAlmacen, LocalDate fecha, int idPredio, String predio,
            int idCiclo, String ciclo, int idLote, String lote, String ordenTecnica, String observaciones, int insumos,
            boolean activa, LocalDate fechaCancelado, LocalDateTime registrada, int sobrantes) {
    }

    /** Un insumo de una salida guardada; {@code sobrante} = lo que ya regresó como sobrante de esta salida. */
    public record Linea(int idDetalle, int idInsumo, String insumo, String fabricante, String categoria,
            double cantidad, double sobrante) {
    }

    /** Un renglón capturado. */
    public record Renglon(int idInsumo, double cantidad) {
    }

    /** Lo capturado en la ficha. */
    public record Captura(int idPredio, int idCiclo, int idLote, LocalDate fecha, String ordenTecnica,
            String observaciones, List<Renglon> renglones) {

        public Captura {
            renglones = List.copyOf(renglones);
        }
    }

    /** Un predio o ciclo para elegir. */
    public record Opcion(int id, String nombre) {

        @Override
        public String toString() {
            return nombre;
        }
    }

    /** Un lote destino: sin melgas no puede recibir salidas. */
    public record LoteDestino(int id, String nombre, String cultivo, int melgas, boolean activo) {

        @Override
        public String toString() {
            return nombre;
        }
    }

    /** Una orden técnica del lote, para escribir su folio en la salida. */
    public record OrdenDelLote(int folio, LocalDate fecha, String aplicacion, String melgas) {

        /** Como se escribe en la salida. */
        public String clave() {
            return "OT-" + folio;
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

    public SalidasServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public SalidasServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // ============================================================================================ consultas

    /**
     * Salidas del almacén (más recientes primero), de los predios de la empresa. Fechas opcionales (null = sin
     * límite); {@code conCanceladas} incluye las canceladas.
     */
    public List<Salida> listar(int idEmpresa, int idAlmacen, LocalDate desde, LocalDate hasta, boolean conCanceladas)
            throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT sa.idSalidaAlmacen, ma.idMovAlmacen, IFNULL(ma.idAlmacen,0), "
                + "ma.FechaMov, sa.idPredio, p.NombrePredio, sa.idCiclos, c.NombreCiclo, sa.idLote, l.NombreLote, "
                + "IFNULL(sa.OrdenTecnica,''), IFNULL(sa.Observacion,''), "
                + "(SELECT COUNT(*) FROM detallesalidas d WHERE d.idSalidaAlmacen = sa.idSalidaAlmacen "
                + "   AND (d.Estado = 1 OR (sa.Estado = 0 AND d.FechaCancelado <=> sa.FechaCancelado))), "
                + "sa.Estado, sa.FechaCancelado, sa.FechaRegistro, "
                + "(SELECT COUNT(*) FROM sobrantecampo s WHERE s.idSalidaAlmacen = sa.idSalidaAlmacen AND s.Estado = 1) "
                + "FROM salidaalmacen sa JOIN movalmacen ma ON ma.idMovAlmacen = sa.idMovAlmacen "
                + "JOIN predios p ON p.idPredio = sa.idPredio JOIN ciclos c ON c.idCiclos = sa.idCiclos "
                + "JOIN lotes l ON l.idLote = sa.idLote WHERE ma.TipoMov = 0 AND p.idEmpresa = ?");
        if (idAlmacen > 0) {
            sql.append(" AND ma.idAlmacen = ?");
        }
        if (!conCanceladas) {
            sql.append(" AND sa.Estado = 1");
        }
        if (desde != null) {
            sql.append(" AND ma.FechaMov >= ?");
        }
        if (hasta != null) {
            sql.append(" AND ma.FechaMov <= ?");
        }
        sql.append(" ORDER BY ma.FechaMov DESC, sa.idSalidaAlmacen DESC");
        List<Salida> l = new ArrayList<>();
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
                    Date can = rs.getDate(15);
                    Timestamp reg = rs.getTimestamp(16);
                    l.add(new Salida(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getDate(4).toLocalDate(),
                            rs.getInt(5), rs.getString(6), rs.getInt(7), rs.getString(8), rs.getInt(9),
                            rs.getString(10), rs.getString(11), rs.getString(12), rs.getInt(13), rs.getInt(14) == 1,
                            can == null ? null : can.toLocalDate(), reg == null ? null : reg.toLocalDateTime(),
                            rs.getInt(17)));
                }
            }
        }
        return l;
    }

    /** Los insumos de una salida (de una cancelada, los que tenía al cancelarse), con lo regresado como sobrante. */
    public List<Linea> detalle(int idSalida) throws SQLException {
        List<Linea> l = new ArrayList<>();
        try (Connection c = conexiones.abrir()) {
            Map<Integer, Double> sob = sobrantesPorInsumo(c, idSalida);
            try (PreparedStatement p = c.prepareStatement("SELECT d.idDetalleSalidas, d.idInsumos, i.Nombre, "
                    + "IFNULL(i.Fabricante,''), IFNULL(i.Categoria,''), d.Cantidad FROM detallesalidas d "
                    + "JOIN salidaalmacen sa ON sa.idSalidaAlmacen = d.idSalidaAlmacen "
                    + "JOIN insumos i ON i.idInsumos = d.idInsumos WHERE d.idSalidaAlmacen = ? "
                    + "AND (d.Estado = 1 OR (sa.Estado = 0 AND d.FechaCancelado <=> sa.FechaCancelado)) "
                    + "ORDER BY i.Nombre")) {
                p.setInt(1, idSalida);
                try (ResultSet rs = p.executeQuery()) {
                    while (rs.next()) {
                        l.add(new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4),
                                rs.getString(5), rs.getDouble(6), sob.getOrDefault(rs.getInt(2), 0.0)));
                    }
                }
            }
        }
        return l;
    }

    /** Predios de la empresa. */
    public List<Opcion> predios(int idEmpresa) throws SQLException {
        return opciones("SELECT idPredio, NombrePredio FROM predios WHERE idEmpresa = ? ORDER BY NombrePredio",
                idEmpresa);
    }

    /** Ciclos con lotes en el predio (el más reciente primero). */
    public List<Opcion> ciclos(int idPredio) throws SQLException {
        return opciones("SELECT c.idCiclos, c.NombreCiclo FROM ciclos c WHERE EXISTS (SELECT 1 FROM lotes l "
                + "WHERE l.idCiclo = c.idCiclos AND l.idPredio = ?) ORDER BY c.idCiclos DESC", idPredio);
    }

    /** Lotes del predio en el ciclo, con su cultivo y cuántas melgas tienen (activos primero). */
    public List<LoteDestino> lotes(int idPredio, int idCiclo) throws SQLException {
        List<LoteDestino> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement("SELECT l.idLote, "
                + "l.NombreLote, IFNULL(cc.Nombre,''), (SELECT COUNT(*) FROM melgas m WHERE m.idLote = l.idLote), "
                + "IFNULL(l.StatusActivo,0) = 1 FROM lotes l LEFT JOIN cat_cultivo cc ON cc.idCultivo = l.idCultivo "
                + "WHERE l.idPredio = ? AND l.idCiclo = ? ORDER BY 5 DESC, l.NombreLote")) {
            p.setInt(1, idPredio);
            p.setInt(2, idCiclo);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new LoteDestino(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                            rs.getBoolean(5)));
                }
            }
        }
        return l;
    }

    /** Órdenes técnicas del lote (la más reciente primero). */
    public List<OrdenDelLote> ordenesDelLote(int idLote) throws SQLException {
        List<OrdenDelLote> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement("SELECT o.idordentecnica, "
                + "o.FechaAplicacion, COALESCE(a.Descripcion,''), COALESCE(o.Melgas,'') FROM ordentecnica o "
                + "LEFT JOIN aplicaciones a ON a.idAplicaciones = o.IdAplicacion WHERE o.IdLote = ? "
                + "ORDER BY o.FechaAplicacion DESC, o.idordentecnica DESC")) {
            p.setInt(1, idLote);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    Date f = rs.getDate(2);
                    l.add(new OrdenDelLote(rs.getInt(1), f == null ? null : f.toLocalDate(), rs.getString(3),
                            rs.getString(4)));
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

    private List<Opcion> opciones(String sql, int param) throws SQLException {
        List<Opcion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setInt(1, param);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new Opcion(rs.getInt(1), rs.getString(2)));
                }
            }
        }
        return l;
    }

    // ============================================================================================ guardar

    /**
     * Da de alta la salida del almacén al lote y baja la existencia. Devuelve el folio.
     *
     * @throws ErrorNegocio datos incompletos o inválidos, destino inválido, o no alcanza la existencia
     */
    public int guardar(int idEmpresa, int idAlmacen, Captura k) throws SQLException {
        validar(k);
        if (idAlmacen <= 0) {
            throw new ErrorNegocio("Elija el almacén del que sale la mercancía.");
        }
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                revisarDestino(c, idEmpresa, k);
                Map<Integer, Double> sale = new LinkedHashMap<>();
                for (Renglon r : k.renglones()) {
                    sale.put(r.idInsumo(), r.cantidad());
                }
                revisarExistencia(c, idAlmacen, sale, "No alcanza la existencia del almacén para esta salida.",
                        "Ajuste las cantidades o elija otro almacén de salida.");
                int idMov;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO movalmacen (FechaMov, TipoMov, idEmpresa, "
                        + "idAlmacen) VALUES (?, 0, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                    p.setDate(1, Date.valueOf(k.fecha()));
                    p.setObject(2, idEmpresa > 0 ? idEmpresa : null);
                    p.setInt(3, idAlmacen);
                    p.executeUpdate();
                    idMov = llave(p);
                }
                int id;
                try (PreparedStatement p = c.prepareStatement("INSERT INTO salidaalmacen (idMovAlmacen, idPredio, "
                        + "idLote, idCiclos, Observacion, Estado, OrdenTecnica, idEmpresa) VALUES (?,?,?,?,?,1,?,?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    p.setInt(1, idMov);
                    p.setInt(2, k.idPredio());
                    p.setInt(3, k.idLote());
                    p.setInt(4, k.idCiclo());
                    p.setString(5, texto(k.observaciones()));
                    p.setString(6, texto(k.ordenTecnica()));
                    p.setObject(7, idEmpresa > 0 ? idEmpresa : null);
                    p.executeUpdate();
                    id = llave(p);
                }
                for (Renglon r : k.renglones()) {
                    insertarDetalle(c, id, r);
                    Inventario.sacar(c, idAlmacen, r.idInsumo(), r.cantidad());
                }
                c.commit();
                cambios.registrar("salidaalmacen", "INSERT", id);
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
     * Modifica una salida guardada: destino, fecha, orden técnica, observaciones, cantidades, insumos agregados y
     * quitados. Lo que sube o se agrega sale del almacén (si alcanza); lo que baja o se quita regresa.
     *
     * @throws ErrorNegocio datos inválidos, salida cancelada, no alcanza la existencia, o choca con sus sobrantes
     */
    public Cambios modificar(int idEmpresa, int idSalida, Captura k) throws SQLException {
        validar(k);
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idMov, idAlmacen, idPredio, idCiclo, idLote;
                LocalDate fecha;
                String orden, observaciones;
                try (PreparedStatement p = c.prepareStatement("SELECT sa.idMovAlmacen, IFNULL(ma.idAlmacen,0), "
                        + "ma.FechaMov, sa.idPredio, sa.idCiclos, sa.idLote, IFNULL(sa.OrdenTecnica,''), "
                        + "IFNULL(sa.Observacion,''), sa.Estado FROM salidaalmacen sa "
                        + "JOIN movalmacen ma ON ma.idMovAlmacen = sa.idMovAlmacen "
                        + "WHERE sa.idSalidaAlmacen = ? FOR UPDATE")) {
                    p.setInt(1, idSalida);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("La salida " + idSalida + " ya no existe.");
                        }
                        if (rs.getInt(9) != 1) {
                            throw new ErrorNegocio("La salida " + idSalida + " está cancelada: no se puede modificar.");
                        }
                        idMov = rs.getInt(1);
                        idAlmacen = rs.getInt(2);
                        fecha = rs.getDate(3).toLocalDate();
                        idPredio = rs.getInt(4);
                        idCiclo = rs.getInt(5);
                        idLote = rs.getInt(6);
                        orden = rs.getString(7);
                        observaciones = rs.getString(8);
                    }
                }
                boolean cambiaDestino = k.idPredio() != idPredio || k.idCiclo() != idCiclo || k.idLote() != idLote;
                if (cambiaDestino) {
                    if (contarSobrantes(c, idSalida) > 0) {
                        throw new ErrorNegocio("La salida " + idSalida + " tiene sobrantes registrados: no se puede "
                                + "cambiar el predio, ciclo o lote. Cancele primero los sobrantes.");
                    }
                    revisarDestino(c, idEmpresa, k);
                }
                Map<Integer, Linea> guardado = new LinkedHashMap<>();
                try (PreparedStatement p = c.prepareStatement("SELECT d.idDetalleSalidas, d.idInsumos, i.Nombre, "
                        + "d.Cantidad FROM detallesalidas d JOIN insumos i ON i.idInsumos = d.idInsumos "
                        + "WHERE d.idSalidaAlmacen = ? AND d.Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idSalida);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            guardado.put(rs.getInt(2), new Linea(rs.getInt(1), rs.getInt(2), rs.getString(3), "", "",
                                    rs.getDouble(4), 0));
                        }
                    }
                }
                // ---- sobrantes: ningún insumo puede quedar por debajo de lo que ya regresó de esta salida
                Map<Integer, Double> sob = sobrantesPorInsumo(c, idSalida);
                Map<Integer, Double> capturado = new HashMap<>();
                for (Renglon r : k.renglones()) {
                    capturado.put(r.idInsumo(), r.cantidad());
                }
                StringBuilder choque = new StringBuilder();
                for (Map.Entry<Integer, Double> e : sob.entrySet()) {
                    double nueva = capturado.getOrDefault(e.getKey(), 0.0);
                    if (nueva + Inventario.TOLERANCIA < e.getValue()) {
                        Linea g = guardado.get(e.getKey());
                        choque.append("• ").append(g == null ? "Insumo " + e.getKey() : g.insumo())
                                .append(": regresaron ").append(Inventario.fmt(e.getValue()))
                                .append(" como sobrante; quedaría en ").append(Inventario.fmt(nueva)).append('\n');
                    }
                }
                if (choque.length() > 0) {
                    throw new ErrorNegocio("No se puede guardar: la cantidad no puede quedar por debajo de lo que ya "
                            + "regresó como sobrante de esta salida.\n\n" + choque
                            + "\nSi el sobrante estaba mal, corríjalo primero.");
                }
                // ---- qué sale de más del almacén: revisar antes de mover nada, para avisar de todo junto
                Map<Integer, Double> sale = new LinkedHashMap<>();
                for (Renglon r : k.renglones()) {
                    Linea g = guardado.get(r.idInsumo());
                    double antes = g == null ? 0 : g.cantidad();
                    if (r.cantidad() > antes + Inventario.TOLERANCIA) {
                        sale.put(r.idInsumo(), r.cantidad() - antes);
                    }
                }
                if (idAlmacen > 0) {
                    revisarExistencia(c, idAlmacen, sale, "No se puede guardar: no alcanza la existencia del almacén "
                            + "para lo que se agrega o se aumenta.", "Ajuste las cantidades.");
                }
                int agregados = 0, modificados = 0, quitados = 0;
                LocalDate hoy = LocalDate.now();
                for (Renglon r : k.renglones()) {
                    Linea g = guardado.get(r.idInsumo());
                    if (g == null) {
                        insertarDetalle(c, idSalida, r);
                        Inventario.sacar(c, idAlmacen, r.idInsumo(), r.cantidad());
                        agregados++;
                    } else if (Math.abs(r.cantidad() - g.cantidad()) > Inventario.TOLERANCIA) {
                        try (PreparedStatement p = c.prepareStatement(
                                "UPDATE detallesalidas SET Cantidad = ? WHERE idDetalleSalidas = ?")) {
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
                        try (PreparedStatement p = c.prepareStatement("INSERT INTO modificacioninsumossalida "
                                + "(idInsumos, idSalidaAlmacen, CantidadAnterior, CantidadNueva, FechaModificacion) "
                                + "VALUES (?,?,?,?,?)")) {
                            p.setInt(1, r.idInsumo());
                            p.setInt(2, idSalida);
                            p.setDouble(3, g.cantidad());
                            p.setDouble(4, r.cantidad());
                            p.setDate(5, Date.valueOf(hoy));
                            p.executeUpdate();
                        }
                        modificados++;
                    }
                }
                for (Linea g : guardado.values()) {
                    if (!capturado.containsKey(g.idInsumo())) {
                        cancelarDetalle(c, g.idDetalle(), hoy);
                        Inventario.entrar(c, idAlmacen, g.idInsumo(), g.cantidad());
                        quitados++;
                    }
                }
                boolean datos = cambiaDestino || !texto(k.ordenTecnica()).equals(orden)
                        || !texto(k.observaciones()).equals(observaciones);
                if (datos) {
                    try (PreparedStatement p = c.prepareStatement("UPDATE salidaalmacen SET idPredio = ?, idCiclos = ?, "
                            + "idLote = ?, OrdenTecnica = ?, Observacion = ? WHERE idSalidaAlmacen = ?")) {
                        p.setInt(1, k.idPredio());
                        p.setInt(2, k.idCiclo());
                        p.setInt(3, k.idLote());
                        p.setString(4, texto(k.ordenTecnica()));
                        p.setString(5, texto(k.observaciones()));
                        p.setInt(6, idSalida);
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
                cambios.registrar("salidaalmacen", "UPDATE", idSalida);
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
     * Cancela la salida completa (Estado 0, no se borra) y regresa al almacén lo que sacó.
     *
     * @throws ErrorNegocio ya cancelada, o tiene sobrantes activos (se cancelan primero)
     */
    public void cancelar(int idSalida) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                int idAlmacen;
                try (PreparedStatement p = c.prepareStatement("SELECT IFNULL(ma.idAlmacen,0), sa.Estado "
                        + "FROM salidaalmacen sa JOIN movalmacen ma ON ma.idMovAlmacen = sa.idMovAlmacen "
                        + "WHERE sa.idSalidaAlmacen = ? FOR UPDATE")) {
                    p.setInt(1, idSalida);
                    try (ResultSet rs = p.executeQuery()) {
                        if (!rs.next()) {
                            throw new ErrorNegocio("La salida " + idSalida + " ya no existe.");
                        }
                        if (rs.getInt(2) != 1) {
                            throw new ErrorNegocio("La salida " + idSalida + " ya estaba cancelada.");
                        }
                        idAlmacen = rs.getInt(1);
                    }
                }
                int sob = contarSobrantes(c, idSalida);
                if (sob > 0) {
                    throw new ErrorNegocio("La salida " + idSalida + " tiene " + (sob == 1 ? "un sobrante registrado"
                            : sob + " sobrantes registrados") + ". Cancele primero "
                            + (sob == 1 ? "el sobrante" : "los sobrantes")
                            + ": si no, la mercancía que ya regresó se contaría dos veces.");
                }
                Map<Integer, Double> regresa = new LinkedHashMap<>();
                List<Integer> detalles = new ArrayList<>();
                try (PreparedStatement p = c.prepareStatement("SELECT idDetalleSalidas, idInsumos, Cantidad "
                        + "FROM detallesalidas WHERE idSalidaAlmacen = ? AND Estado = 1 FOR UPDATE")) {
                    p.setInt(1, idSalida);
                    try (ResultSet rs = p.executeQuery()) {
                        while (rs.next()) {
                            detalles.add(rs.getInt(1));
                            regresa.merge(rs.getInt(2), rs.getDouble(3), Double::sum);
                        }
                    }
                }
                LocalDate hoy = LocalDate.now();
                try (PreparedStatement p = c.prepareStatement(
                        "UPDATE salidaalmacen SET Estado = 0, FechaCancelado = ? WHERE idSalidaAlmacen = ?")) {
                    p.setDate(1, Date.valueOf(hoy));
                    p.setInt(2, idSalida);
                    p.executeUpdate();
                }
                for (int d : detalles) {
                    cancelarDetalle(c, d, hoy);
                }
                for (Map.Entry<Integer, Double> e : regresa.entrySet()) {
                    Inventario.entrar(c, idAlmacen, e.getKey(), e.getValue());
                }
                c.commit();
                cambios.registrar("salidaalmacen", "DELETE", idSalida);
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
        if (k.idPredio() <= 0) {
            throw new ErrorNegocio("Elija el predio al que va la salida.");
        }
        if (k.idCiclo() <= 0) {
            throw new ErrorNegocio("Elija el ciclo de la salida.");
        }
        if (k.idLote() <= 0) {
            throw new ErrorNegocio("Elija el lote al que va la salida.");
        }
        if (k.fecha() == null) {
            throw new ErrorNegocio("Indique la fecha de la salida.");
        }
        if (k.fecha().isAfter(LocalDate.now())) {
            throw new ErrorNegocio("La fecha de la salida no puede ser futura.");
        }
        String o = texto(k.ordenTecnica());
        if (o.isEmpty()) {
            throw new ErrorNegocio("Indique la orden técnica a la que corresponde la salida.");
        }
        if (o.length() > MAX_ORDEN_TECNICA) {
            throw new ErrorNegocio("La orden técnica admite hasta " + MAX_ORDEN_TECNICA + " caracteres.");
        }
        if (texto(k.observaciones()).length() > MAX_OBSERVACIONES) {
            throw new ErrorNegocio("Las observaciones admiten hasta " + MAX_OBSERVACIONES + " caracteres.");
        }
        if (k.renglones().isEmpty()) {
            throw new ErrorNegocio("Agregue los insumos que salen.");
        }
        Set<Integer> vistos = new HashSet<>();
        for (Renglon r : k.renglones()) {
            if (!(r.cantidad() > 0)) {
                throw new ErrorNegocio("Hay insumos con cantidad cero: capture lo que sale o quítelos.");
            }
            if (!vistos.add(r.idInsumo())) {
                throw new ErrorNegocio("Un insumo está repetido en la salida: sume las cantidades en un solo renglón.");
            }
        }
    }

    /** El lote es del predio y ciclo elegidos, el predio es de la empresa y el lote tiene melgas. */
    private static void revisarDestino(Connection c, int idEmpresa, Captura k) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT pr.idEmpresa, "
                + "(SELECT COUNT(*) FROM melgas m WHERE m.idLote = l.idLote) FROM lotes l "
                + "JOIN predios pr ON pr.idPredio = l.idPredio WHERE l.idLote = ? AND l.idPredio = ? AND l.idCiclo = ?")) {
            p.setInt(1, k.idLote());
            p.setInt(2, k.idPredio());
            p.setInt(3, k.idCiclo());
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next() || (idEmpresa > 0 && rs.getInt(1) != idEmpresa)) {
                    throw new ErrorNegocio("El lote elegido no pertenece al predio y ciclo de la salida.");
                }
                if (rs.getInt(2) == 0) {
                    throw new ErrorNegocio("El lote elegido no tiene melgas. Si requiere asignarle insumos, cree la "
                            + "melga M-00 para gastos distribuibles.");
                }
            }
        }
    }

    private static void revisarExistencia(Connection c, int idAlmacen, Map<Integer, Double> sale, String titulo,
            String alternativa) throws SQLException {
        if (sale.isEmpty()) {
            return;
        }
        List<Inventario.Faltante> f = Inventario.faltantes(c, idAlmacen, sale);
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

    private static int contarSobrantes(Connection c, int idSalida) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "SELECT COUNT(*) FROM sobrantecampo WHERE idSalidaAlmacen = ? AND Estado = 1")) {
            p.setInt(1, idSalida);
            try (ResultSet rs = p.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Lo que ya regresó como sobrante activo de esta salida, por insumo. */
    static Map<Integer, Double> sobrantesPorInsumo(Connection c, int idSalida) throws SQLException {
        Map<Integer, Double> m = new HashMap<>();
        try (PreparedStatement p = c.prepareStatement("SELECT ds.idInsumos, SUM(ds.Cantidad) FROM detallesobrantecampo ds "
                + "JOIN sobrantecampo s ON s.idSobrante = ds.idSobrante WHERE s.idSalidaAlmacen = ? AND s.Estado = 1 "
                + "AND ds.Estado = 1 GROUP BY ds.idInsumos")) {
            p.setInt(1, idSalida);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    m.put(rs.getInt(1), rs.getDouble(2));
                }
            }
        }
        return m;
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

    private static void insertarDetalle(Connection c, int idSalida, Renglon r) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("INSERT INTO detallesalidas (idSalidaAlmacen, idInsumos, "
                + "Cantidad, Estado) VALUES (?,?,?,1)")) {
            p.setInt(1, idSalida);
            p.setInt(2, r.idInsumo());
            p.setDouble(3, r.cantidad());
            p.executeUpdate();
        }
    }

    private static void cancelarDetalle(Connection c, int idDetalle, LocalDate hoy) throws SQLException {
        try (PreparedStatement p = c.prepareStatement(
                "UPDATE detallesalidas SET Estado = 0, FechaCancelado = ? WHERE idDetalleSalidas = ?")) {
            p.setDate(1, Date.valueOf(hoy));
            p.setInt(2, idDetalle);
            p.executeUpdate();
        }
    }
}
