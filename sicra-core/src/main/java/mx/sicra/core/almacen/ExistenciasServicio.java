package mx.sicra.core.almacen;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.insumos.InsumosSeleccionServicio;

/**
 * Existencias por almacén y kardex de un insumo (solo consulta). Lee {@code inventario_almacen} y la vista unificada
 * {@code vw_movimientos_almacen} (compra, salida a campo, traspaso, devolución, sobrante y ajuste). Fuente única para la
 * pestaña «Existencias» (Ola 3, diseño aprobado 25-dic-2026).
 *
 * <p>El valor es un <b>estimado</b>: existencia × último precio del módulo de Precios (por fecha; en empate, el último
 * registrado). No es costo contable. Mano de obra, servicios y maquilas no llevan inventario y no aparecen.
 */
public class ExistenciasServicio {

    /** Un insumo en el almacén; {@code precio} null = sin precio capturado. */
    public record Existencia(int idInsumo, String insumo, String categoria, String marca, String unidad,
            double existencia, LocalDate ultimoMovimiento, Double precio) {

        /** Existencia × último precio; null sin precio. */
        public Double valor() {
            return precio == null ? null : existencia * precio;
        }
    }

    /** Clase de movimiento del kardex: rótulo, prefijo del folio. */
    public enum Clase {
        COMPRA("Compra", "E-"), CAMPO("Salida a campo", "S-"), TRASPASO("Traspaso", "T-"),
        DEVOLUCION("Devolución", "D-"), SOBRANTE("Sobrante", "SB-"), AJUSTE("Ajuste", "A-");

        private final String rotulo, prefijo;

        Clase(String rotulo, String prefijo) {
            this.rotulo = rotulo;
            this.prefijo = prefijo;
        }

        public String rotulo() {
            return rotulo;
        }

        public String prefijo() {
            return prefijo;
        }

        /** De la columna {@code motivo} de la vista («AJUSTE: Conteo físico» → AJUSTE). */
        public static Clase de(String motivo) {
            String m = motivo == null ? "" : motivo.trim().toUpperCase(Locale.ROOT);
            for (Clase c : values()) {
                if (m.startsWith(c.name())) {
                    return c;
                }
            }
            throw new IllegalArgumentException("Movimiento desconocido: " + motivo);
        }
    }

    /**
     * Un renglón del kardex. {@code entra}/{@code sale} en positivo; {@code saldo} después del movimiento (en uno
     * cancelado, el saldo no cambia). {@code detalle} = motivo del ajuste u otra precisión.
     */
    public record Movimiento(LocalDate fecha, LocalDateTime registrado, Clase clase, String detalle, int folio,
            String contraparte, String documento, double entra, double sale, double saldo, boolean activo) {

        public String folioTexto() {
            return clase.prefijo() + folio;
        }
    }

    /**
     * El kardex de un insumo en un almacén para un periodo. {@code saldoInicial} = existencia al empezar el periodo;
     * {@code saldoFinal} = al terminarlo; {@code existencia} = la guardada hoy; {@code sinExplicar} = lo que la
     * existencia guardada no explica con sus movimientos (debe ser 0; si no, hay descuadre).
     */
    public record Kardex(double saldoInicial, List<Movimiento> movimientos, double entro, double salio,
            double saldoFinal, double existencia, double sinExplicar) {

        public Kardex {
            movimientos = List.copyOf(movimientos);
        }

        public boolean descuadre() {
            return Math.abs(sinExplicar) > 0.0001;
        }
    }

    private final ProveedorConexion conexiones;

    public ExistenciasServicio() {
        this(ProveedorConexion.POOL);
    }

    public ExistenciasServicio(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    /** Insumos del almacén (de la empresa) con su existencia; {@code soloConExistencia} omite los que están en 0. */
    public List<Existencia> existencias(int idEmpresa, int idAlmacen, boolean soloConExistencia) throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre, IFNULL(i.Categoria,''), IFNULL(i.Fabricante,''), "
                + "IFNULL(u.Abreviatura,''), ia.Existencia, "
                + "(SELECT MAX(v.FechaMov) FROM vw_movimientos_almacen v WHERE v.idAlmacen = ia.idAlmacen "
                + "   AND v.idInsumos = ia.idInsumos AND v.estado = 1), "
                + "(SELECT y.precio FROM precioinsumos y WHERE y.idInsumos = i.idInsumos "
                + "   ORDER BY y.fecha DESC, y.idPrecioInsumos DESC LIMIT 1) "
                + "FROM inventario_almacen ia JOIN almacenes a ON a.idAlmacen = ia.idAlmacen "
                + "JOIN insumos i ON i.idInsumos = ia.idInsumos "
                + "LEFT JOIN cat_unidad_insumo u ON u.idUnidadInsumo = i.idUnidadMedida "
                + "WHERE a.idEmpresa = ? AND ia.idAlmacen = ?" + (soloConExistencia ? " AND ia.Existencia > 0.0001" : "")
                + " ORDER BY i.Nombre";
        List<Existencia> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql)) {
            p.setInt(1, idEmpresa);
            p.setInt(2, idAlmacen);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    String cat = rs.getString(3);
                    if (!InsumosSeleccionServicio.inventariable(cat)) {
                        continue;
                    }
                    Date um = rs.getDate(7);
                    double pr = rs.getDouble(8);
                    l.add(new Existencia(rs.getInt(1), rs.getString(2), cat, rs.getString(4), rs.getString(5),
                            rs.getDouble(6), um == null ? null : um.toLocalDate(), rs.wasNull() ? null : pr));
                }
            }
        }
        return l;
    }

    /**
     * Kardex del insumo en el almacén entre {@code desde} y {@code hasta} (null = sin límite). Los cancelados solo se
     * incluyen si {@code conCancelados}, y nunca mueven el saldo.
     */
    public Kardex kardex(int idEmpresa, int idAlmacen, int idInsumo, LocalDate desde, LocalDate hasta,
            boolean conCancelados) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            double existencia = Inventario.existencia(c, idAlmacen, idInsumo);
            List<Movimiento> todos = new ArrayList<>();
            double neto = 0;
            try (PreparedStatement p = c.prepareStatement("SELECT FechaMov, FechaRegistro, motivo, signo, Cantidad, "
                    + "estado, folio, IFNULL(contraparte,''), IFNULL(documento,'') FROM vw_movimientos_almacen "
                    + "WHERE idEmpresa = ? AND idAlmacen = ? AND idInsumos = ? "
                    + "ORDER BY FechaMov, FechaRegistro, tipo, folio, idDetalle")) {
                p.setInt(1, idEmpresa);
                p.setInt(2, idAlmacen);
                p.setInt(3, idInsumo);
                try (ResultSet rs = p.executeQuery()) {
                    while (rs.next()) {
                        String motivo = rs.getString(3);
                        Clase cl = Clase.de(motivo);
                        int signo = rs.getInt(4);
                        double q = rs.getDouble(5);
                        boolean activo = rs.getInt(6) == 1;
                        if (activo) {
                            neto += signo * q;
                        }
                        Timestamp reg = rs.getTimestamp(2);
                        String det = cl == Clase.AJUSTE && motivo.contains(":")
                                ? motivo.substring(motivo.indexOf(':') + 1).trim() : "";
                        String doc = rs.getString(9);
                        todos.add(new Movimiento(rs.getDate(1).toLocalDate(),
                                reg == null ? null : reg.toLocalDateTime(), cl, det, rs.getInt(7), rs.getString(8),
                                "N/A".equalsIgnoreCase(doc) ? "" : doc, signo > 0 ? q : 0, signo < 0 ? q : 0,
                                0, activo));
                    }
                }
            }
            return armar(todos, existencia, existencia - neto, desde, hasta, conCancelados);
        }
    }

    /**
     * Recorre los movimientos en orden: los anteriores a {@code desde} forman el saldo inicial; los posteriores a
     * {@code hasta} quedan fuera. {@code base} = lo que la existencia no explica (saldo antes del primer movimiento).
     */
    static Kardex armar(List<Movimiento> todos, double existencia, double base, LocalDate desde, LocalDate hasta,
            boolean conCancelados) {
        double saldo = base, inicial = base, entro = 0, salio = 0;
        List<Movimiento> l = new ArrayList<>();
        for (Movimiento m : todos) {
            if (hasta != null && m.fecha().isAfter(hasta)) {
                break;
            }
            double nuevo = m.activo() ? saldo + m.entra() - m.sale() : saldo;
            if (desde != null && m.fecha().isBefore(desde)) {
                saldo = nuevo;
                inicial = saldo;
                continue;
            }
            saldo = nuevo;
            if (m.activo()) {
                entro += m.entra();
                salio += m.sale();
            }
            if (m.activo() || conCancelados) {
                l.add(new Movimiento(m.fecha(), m.registrado(), m.clase(), m.detalle(), m.folio(), m.contraparte(),
                        m.documento(), m.entra(), m.sale(), saldo, m.activo()));
            }
        }
        return new Kardex(inicial, l, entro, salio, saldo, existencia, base);
    }
}
