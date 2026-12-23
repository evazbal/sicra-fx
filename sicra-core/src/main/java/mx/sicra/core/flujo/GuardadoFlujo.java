package mx.sicra.core.flujo;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import mx.sicra.core.flujo.FlujoEfectivoDAO.SiembraPlaneada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;

/**
 * Guardado del flujo por partes (otros movimientos, cosechas estimadas, siembras planificadas) con dos protecciones:
 * <ol>
 * <li>Solo se graban los renglones que el usuario cambió (o agregó / quitó), nunca la tabla completa.</li>
 * <li>No se pisa lo que cambió en otra ventana: antes de grabar un renglón se compara lo que hay en la base con lo que
 * había cuando se leyó ({@link Cambio#original()}); si es distinto, ese renglón NO se graba y se informa como
 * conflicto (los demás sí se graban).</li>
 * </ol>
 * Cada llamada es una transacción. Lo capturable que se compara es lo mismo que se graba ({@code iguales}).
 */
public final class GuardadoFlujo {

    private GuardadoFlujo() {
    }

    /** Un renglón cambiado: cómo estaba al leerlo ({@code null} si es nuevo) y cómo debe quedar. */
    public record Cambio<T>(T original, T nuevo) {
    }

    /**
     * Qué pasó: renglones grabados (altas y cambios), quitados, y los que NO se grabaron porque cambiaron en otra
     * ventana (los objetos {@code nuevo}/{@code original} tal como se recibieron).
     */
    public record Resultado<T>(int guardados, int quitados, List<T> enConflicto) {
        public boolean sinConflictos() {
            return enConflicto.isEmpty();
        }
    }

    // =================================================================================== guardar

    /** Cosechas estimadas de un escenario (no hay altas ni bajas: las agrega «Sincronizar»). */
    public static Resultado<CosechaEstimada> cosechas(int idEscenario, List<Cambio<CosechaEstimada>> cambios,
            Connection conn) throws SQLException {
        return enTransaccion(conn, () -> {
            Map<Integer, CosechaEstimada> actual = porId(FlujoEfectivoDAO.listarCosechas(idEscenario, conn), c -> c.id);
            List<CosechaEstimada> conflicto = new ArrayList<>();
            int n = 0;
            for (Cambio<CosechaEstimada> x : cambios) {
                CosechaEstimada hoy = actual.get(x.nuevo().id);
                if (hoy == null || !iguales(hoy, x.original())) {
                    conflicto.add(x.nuevo());
                    continue;
                }
                FlujoEfectivoDAO.guardarCosecha(x.nuevo(), conn);
                n++;
            }
            return new Resultado<>(n, 0, conflicto);
        });
    }

    /** Otros movimientos de la empresa: cambios, altas ({@code original} nulo) y bajas ({@code quitar}). */
    public static Resultado<MovimientoManual> movimientos(int idEmpresa, List<Cambio<MovimientoManual>> cambios,
            List<MovimientoManual> quitar, Connection conn) throws SQLException {
        return enTransaccion(conn, () -> {
            Map<Integer, MovimientoManual> actual = porId(
                    FlujoEfectivoDAO.listarMovimientosEmpresa(idEmpresa, false, conn), m -> m.id);
            List<MovimientoManual> conflicto = new ArrayList<>();
            int q = 0;
            for (MovimientoManual m : quitar) {
                MovimientoManual hoy = actual.get(m.id);
                if (hoy == null) {
                    continue;   // ya lo quitó alguien más: nada que hacer
                }
                if (!iguales(hoy, m)) {
                    conflicto.add(m);
                    continue;
                }
                FlujoEfectivoDAO.eliminarMovimientoEmpresa(m.id, conn);
                q++;
            }
            int n = 0;
            for (Cambio<MovimientoManual> x : cambios) {
                if (x.original() != null) {
                    MovimientoManual hoy = actual.get(x.nuevo().id);
                    if (hoy == null || !iguales(hoy, x.original())) {
                        conflicto.add(x.nuevo());
                        continue;
                    }
                }
                x.nuevo().id = FlujoEfectivoDAO.guardarMovimientoEmpresa(x.nuevo(), conn);
                n++;
            }
            return new Resultado<>(n, q, conflicto);
        });
    }

    /** Siembras planificadas de un escenario: cambios, altas ({@code original} nulo) y bajas ({@code quitar}). */
    public static Resultado<SiembraPlaneada> siembras(int idEscenario, List<Cambio<SiembraPlaneada>> cambios,
            List<SiembraPlaneada> quitar, Connection conn) throws SQLException {
        return enTransaccion(conn, () -> {
            Map<Integer, SiembraPlaneada> actual = porId(FlujoEfectivoDAO.listarSiembras(idEscenario, conn), s -> s.id);
            List<SiembraPlaneada> conflicto = new ArrayList<>();
            int q = 0;
            for (SiembraPlaneada s : quitar) {
                SiembraPlaneada hoy = actual.get(s.id);
                if (hoy == null) {
                    continue;
                }
                if (!iguales(hoy, s)) {
                    conflicto.add(s);
                    continue;
                }
                FlujoEfectivoDAO.eliminarSiembra(s.id, conn);
                q++;
            }
            int n = 0;
            for (Cambio<SiembraPlaneada> x : cambios) {
                if (x.original() != null) {
                    SiembraPlaneada hoy = actual.get(x.nuevo().id);
                    if (hoy == null || !iguales(hoy, x.original())) {
                        conflicto.add(x.nuevo());
                        continue;
                    }
                }
                x.nuevo().idEscenario = idEscenario;
                x.nuevo().id = FlujoEfectivoDAO.guardarSiembra(x.nuevo(), conn);
                n++;
            }
            return new Resultado<>(n, q, conflicto);
        });
    }

    // =================================================================================== comparar y copiar

    /** Lo capturable de una cosecha (lo que graba {@link FlujoEfectivoDAO#guardarCosecha}). */
    public static boolean iguales(CosechaEstimada a, CosechaEstimada b) {
        return a.idUnidadCosecha == b.idUnidadCosecha && mismo(a.rendimientoPorPlanta, b.rendimientoPorPlanta, 4)
                && mismo(a.precioPorUnidad, b.precioPorUnidad, 4) && mismo(a.mermaPct, b.mermaPct, 2)
                && a.incluir == b.incluir;
    }

    /** Lo capturable de un otro movimiento. */
    public static boolean iguales(MovimientoManual a, MovimientoManual b) {
        return a.idConcepto == b.idConcepto && mismo(a.monto, b.monto, 2) && Objects.equals(a.fecha, b.fecha)
                && a.recurrencia == b.recurrencia && Objects.equals(a.fechaFinRecurrencia, b.fechaFinRecurrencia)
                && a.activo == b.activo;
    }

    /** Lo capturable de una siembra planificada. */
    public static boolean iguales(SiembraPlaneada a, SiembraPlaneada b) {
        return a.idCultivo == b.idCultivo && a.idLote == b.idLote && texto(a.identificacion).equals(texto(b.identificacion))
                && mismo(a.superficie, b.superficie, 4) && mismo(a.plantas, b.plantas, 2)
                && Objects.equals(a.fechaSiembra, b.fechaSiembra) && Objects.equals(a.fechaInduccion, b.fechaInduccion)
                && a.idUnidadCosecha == b.idUnidadCosecha && mismo(a.rendimientoPorPlanta, b.rendimientoPorPlanta, 4)
                && mismo(a.precioPorUnidad, b.precioPorUnidad, 2) && mismo(a.mermaPct, b.mermaPct, 2)
                && a.incluir == b.incluir && a.idProtocolo == b.idProtocolo;
    }

    /** Copia de lo capturable (y la identidad) de una cosecha: el «cómo estaba» al leerla. */
    public static CosechaEstimada copia(CosechaEstimada c) {
        CosechaEstimada x = new CosechaEstimada();
        x.id = c.id;
        x.idEscenario = c.idEscenario;
        x.idMelga = c.idMelga;
        x.idLote = c.idLote;
        x.idUnidadCosecha = c.idUnidadCosecha;
        x.rendimientoPorPlanta = c.rendimientoPorPlanta;
        x.precioPorUnidad = c.precioPorUnidad;
        x.mermaPct = c.mermaPct;
        x.incluir = c.incluir;
        return x;
    }

    public static MovimientoManual copia(MovimientoManual m) {
        MovimientoManual x = new MovimientoManual();
        x.id = m.id;
        x.idEmpresa = m.idEmpresa;
        x.idConcepto = m.idConcepto;
        x.monto = m.monto;
        x.fecha = m.fecha;
        x.recurrencia = m.recurrencia;
        x.fechaFinRecurrencia = m.fechaFinRecurrencia;
        x.activo = m.activo;
        return x;
    }

    public static SiembraPlaneada copia(SiembraPlaneada s) {
        SiembraPlaneada x = new SiembraPlaneada();
        x.id = s.id;
        x.idEscenario = s.idEscenario;
        x.idCultivo = s.idCultivo;
        x.idLote = s.idLote;
        x.identificacion = s.identificacion;
        x.superficie = s.superficie;
        x.plantas = s.plantas;
        x.fechaSiembra = s.fechaSiembra;
        x.fechaInduccion = s.fechaInduccion;
        x.idUnidadCosecha = s.idUnidadCosecha;
        x.rendimientoPorPlanta = s.rendimientoPorPlanta;
        x.precioPorUnidad = s.precioPorUnidad;
        x.mermaPct = s.mermaPct;
        x.incluir = s.incluir;
        x.idProtocolo = s.idProtocolo;
        return x;
    }

    // =================================================================================== auxiliares

    /**
     * Iguales a la escala de su columna en la base ({@code dec} decimales, redondeo medio hacia arriba como MySQL): lo
     * capturado con más decimales y lo que la base guardó redondeado cuentan como lo mismo.
     */
    static boolean mismo(double a, double b, int dec) {
        return java.math.BigDecimal.valueOf(a).setScale(dec, java.math.RoundingMode.HALF_UP)
                .compareTo(java.math.BigDecimal.valueOf(b).setScale(dec, java.math.RoundingMode.HALF_UP)) == 0;
    }

    private static String texto(String s) {
        return s == null ? "" : s.trim();
    }

    private static <T> Map<Integer, T> porId(List<T> l, java.util.function.ToIntFunction<T> id) {
        Map<Integer, T> m = new HashMap<>();
        for (T x : l) {
            m.put(id.applyAsInt(x), x);
        }
        return m;
    }

    @FunctionalInterface
    private interface Trabajo<R> {
        R hacer() throws SQLException;
    }

    /** Transacción propia; si la conexión ya está dentro de una (autocommit apagado), la decide quien la abrió. */
    private static <R> R enTransaccion(Connection conn, Trabajo<R> t) throws SQLException {
        boolean auto = conn.getAutoCommit();
        if (!auto) {
            return t.hacer();
        }
        conn.setAutoCommit(false);
        try {
            R r = t.hacer();
            conn.commit();
            return r;
        } catch (SQLException | RuntimeException e) {
            conn.rollback();
            throw e;
        } finally {
            conn.setAutoCommit(auto);
        }
    }
}
