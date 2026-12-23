package mx.sicra.core.ia.verificacion;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * Lectura de las verificaciones guardadas ({@code ia_verificacion}). El guardado queda en SiCRA (depende del
 * auditor). {@link #listar} lanza (la bitácora lo dice en vez de mostrar una tabla vacía); las demás lecturas no
 * lanzan: una fila ilegible no tumba la pantalla ni el reporte.
 */
public class VerificacionesDAO {

    private static final String COLUMNAS = "v.id, v.fecha, v.tipo_caso, v.id_referencia, v.id_interpretacion, "
            + "v.huella, v.anotacion, v.backend, v.modelo, v.motivo, v.preguntas, v.respuestas, v.marcas, "
            + "v.sin_respuesta, v.hallazgos_payload, v.detalle, v.tokens_entrada, v.tokens_salida, v.costo_usd, "
            + "v.creditos_usd, v.milisegundos, v.idUsuario";

    private final ProveedorConexion conexiones;

    public VerificacionesDAO() {
        this(ProveedorConexion.POOL);
    }

    public VerificacionesDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    /** Última verificación de ese caso y referencia; {@code null} si no hay. */
    public VerificacionGuardada ultima(String tipoCaso, int idReferencia) {
        String sql = "SELECT " + COLUMNAS + " FROM ia_verificacion v WHERE v.tipo_caso = ? AND v.id_referencia "
                + (idReferencia > 0 ? "= ?" : "IS NULL") + " ORDER BY v.fecha DESC, v.id DESC LIMIT 1";
        try (Connection cn = conexiones.abrir(); PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setString(1, tipoCaso);
            if (idReferencia > 0) {
                ps.setInt(2, idReferencia);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? leer(rs) : null;
            }
        } catch (Exception e) {
            System.err.println("[IA-verificacion] No se pudo leer la última verificación: " + e.getMessage());
            return null;
        }
    }

    /** Última verificación de una interpretación; {@code null} si no hay. */
    public VerificacionGuardada ultimaDeInterpretacion(String tipoCaso, int idInterpretacion) {
        if (idInterpretacion <= 0) {
            return null;
        }
        String sql = "SELECT " + COLUMNAS + " FROM ia_verificacion v WHERE v.tipo_caso = ? AND v.id_interpretacion = ? "
                + "ORDER BY v.fecha DESC, v.id DESC LIMIT 1";
        try (Connection cn = conexiones.abrir(); PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setString(1, tipoCaso);
            ps.setInt(2, idInterpretacion);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? leer(rs) : null;
            }
        } catch (Exception e) {
            System.err.println("[IA-verificacion] No se pudo leer la verificación de la interpretación: "
                    + e.getMessage());
            return null;
        }
    }

    /** Última verificación de cualquier caso (el saldo que reportó el servicio); {@code null} si no hay. */
    public VerificacionGuardada ultimaGlobal() {
        String sql = "SELECT " + COLUMNAS + " FROM ia_verificacion v ORDER BY v.id DESC LIMIT 1";
        try (Connection cn = conexiones.abrir(); PreparedStatement ps = cn.prepareStatement(sql);
                ResultSet rs = ps.executeQuery()) {
            return rs.next() ? leer(rs) : null;
        } catch (Exception e) {
            System.err.println("[IA-verificacion] No se pudo leer el saldo de la ultima verificacion: "
                    + e.getMessage());
            return null;
        }
    }

    /** La bitácora: de la más reciente a la más antigua, SIN el detalle (pesado); el de una fila, con {@link #obtener}. */
    public List<VerificacionGuardada> listar(FiltroVerificaciones filtro) throws SQLException {
        FiltroVerificaciones f = filtro == null ? new FiltroVerificaciones() : filtro;
        StringBuilder sql = new StringBuilder(
                "SELECT v.id, v.fecha, v.tipo_caso, v.id_referencia, v.id_interpretacion, v.anotacion, "
                + "v.backend, v.modelo, v.motivo, v.preguntas, v.respuestas, v.marcas, v.tokens_entrada, "
                + "v.tokens_salida, v.costo_usd, v.creditos_usd, v.milisegundos, v.idUsuario, "
                + "COALESCE(u.NombreUsuario, u.Usuario) AS usuario, "
                + "CASE WHEN v.hallazgos_payload IS NULL OR v.hallazgos_payload = '' THEN 0 ELSE 1 END "
                + "AS tiene_hallazgos "
                + "FROM ia_verificacion v LEFT JOIN usuarios u ON u.idUsuario = v.idUsuario WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (f.tipoCaso != null && !f.tipoCaso.isBlank()) {
            sql.append(" AND v.tipo_caso = ?");
            params.add(f.tipoCaso);
        }
        if (f.fechaDesde != null) {
            sql.append(" AND v.fecha >= ?");
            params.add(java.sql.Date.valueOf(f.fechaDesde));
        }
        if (f.fechaHasta != null) {
            sql.append(" AND v.fecha < DATE_ADD(?, INTERVAL 1 DAY)");
            params.add(java.sql.Date.valueOf(f.fechaHasta));
        }
        if (f.soloConObservaciones) {
            sql.append(" AND v.marcas > 0");
        }
        sql.append(" ORDER BY v.fecha DESC, v.id DESC LIMIT ?");
        params.add(f.limite > 0 ? f.limite : 500);

        List<VerificacionGuardada> out = new ArrayList<>();
        try (Connection cn = conexiones.abrir(); PreparedStatement ps = cn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(leerLigero(rs));
                }
            }
        }
        return out;
    }

    /** Una verificación completa (con detalle y hallazgos) o {@code null}. */
    public VerificacionGuardada obtener(int id) {
        if (id <= 0) {
            return null;
        }
        String sql = "SELECT " + COLUMNAS + ", COALESCE(u.NombreUsuario, u.Usuario) AS usuario "
                + "FROM ia_verificacion v LEFT JOIN usuarios u ON u.idUsuario = v.idUsuario WHERE v.id = ?";
        try (Connection cn = conexiones.abrir(); PreparedStatement ps = cn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                VerificacionGuardada r = leer(rs);
                r.usuario = nulo(rs.getString("usuario"));
                r.tieneHallazgos = r.hallazgosPayload != null && !r.hallazgosPayload.isBlank();
                return r;
            }
        } catch (Exception e) {
            System.err.println("[IA-verificacion] No se pudo leer la verificación " + id + ": " + e.getMessage());
            return null;
        }
    }

    /**
     * «Dónde hubo problema» de cada fila listada: consulta solo las filas con marcas y solo el detalle. Nunca lanza:
     * devuelve lo que sí leyó.
     */
    public Map<Integer, List<String>> marcadasPorId(List<VerificacionGuardada> filas) {
        Map<Integer, List<String>> out = new LinkedHashMap<>();
        List<Integer> ids = new ArrayList<>();
        if (filas != null) {
            for (VerificacionGuardada r : filas) {
                if (r.marcas > 0) {
                    ids.add(r.id);
                }
            }
        }
        final int tanda = 200;
        for (int desde = 0; desde < ids.size(); desde += tanda) {
            List<Integer> parte = ids.subList(desde, Math.min(desde + tanda, ids.size()));
            StringBuilder sql = new StringBuilder("SELECT id, detalle FROM ia_verificacion WHERE marcas > 0 AND id IN (");
            for (int i = 0; i < parte.size(); i++) {
                sql.append(i == 0 ? "?" : ",?");
            }
            sql.append(')');
            try (Connection cn = conexiones.abrir(); PreparedStatement ps = cn.prepareStatement(sql.toString())) {
                for (int i = 0; i < parte.size(); i++) {
                    ps.setInt(i + 1, parte.get(i));
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        VerificacionGuardada r = new VerificacionGuardada();
                        r.detalle = nulo(rs.getString("detalle"));
                        out.put(rs.getInt("id"), r.preguntasMarcadas());
                    }
                }
            } catch (Exception e) {
                System.err.println("[IA-verificacion] No se pudieron leer las preguntas marcadas: " + e.getMessage());
            }
        }
        return out;
    }

    private static VerificacionGuardada leerLigero(ResultSet rs) throws SQLException {
        VerificacionGuardada r = new VerificacionGuardada();
        r.id = rs.getInt("id");
        r.fecha = rs.getTimestamp("fecha");
        r.tipoCaso = nulo(rs.getString("tipo_caso"));
        r.idReferencia = rs.getInt("id_referencia");
        r.idInterpretacion = rs.getInt("id_interpretacion");
        r.anotacion = nulo(rs.getString("anotacion"));
        r.backend = nulo(rs.getString("backend"));
        r.modelo = nulo(rs.getString("modelo"));
        r.motivo = nulo(rs.getString("motivo"));
        r.preguntas = rs.getInt("preguntas");
        r.respuestas = rs.getInt("respuestas");
        r.marcas = rs.getInt("marcas");
        r.tieneHallazgos = rs.getInt("tiene_hallazgos") > 0;
        r.tokensEntrada = rs.getInt("tokens_entrada");
        r.tokensSalida = rs.getInt("tokens_salida");
        double costo = rs.getDouble("costo_usd");
        r.costoUsd = rs.wasNull() ? -1 : costo;
        double creditos = rs.getDouble("creditos_usd");
        r.creditosUsd = rs.wasNull() ? -1 : creditos;
        r.milisegundos = rs.getLong("milisegundos");
        r.idUsuario = rs.getInt("idUsuario");
        r.usuario = nulo(rs.getString("usuario"));
        return r;
    }

    private static VerificacionGuardada leer(ResultSet rs) throws SQLException {
        VerificacionGuardada r = new VerificacionGuardada();
        r.id = rs.getInt("id");
        r.fecha = rs.getTimestamp("fecha");
        r.tipoCaso = nulo(rs.getString("tipo_caso"));
        r.idReferencia = rs.getInt("id_referencia");
        r.idInterpretacion = rs.getInt("id_interpretacion");
        r.huella = nulo(rs.getString("huella"));
        r.anotacion = nulo(rs.getString("anotacion"));
        r.backend = nulo(rs.getString("backend"));
        r.modelo = nulo(rs.getString("modelo"));
        r.motivo = nulo(rs.getString("motivo"));
        r.preguntas = rs.getInt("preguntas");
        r.respuestas = rs.getInt("respuestas");
        r.marcas = rs.getInt("marcas");
        r.sinRespuesta = nulo(rs.getString("sin_respuesta"));
        r.hallazgosPayload = nulo(rs.getString("hallazgos_payload"));
        r.detalle = nulo(rs.getString("detalle"));
        r.tokensEntrada = rs.getInt("tokens_entrada");
        r.tokensSalida = rs.getInt("tokens_salida");
        double costo = rs.getDouble("costo_usd");
        r.costoUsd = rs.wasNull() ? -1 : costo;
        double creditos = rs.getDouble("creditos_usd");
        r.creditosUsd = rs.wasNull() ? -1 : creditos;
        r.milisegundos = rs.getLong("milisegundos");
        r.idUsuario = rs.getInt("idUsuario");
        return r;
    }

    private static String nulo(String s) {
        return s == null ? "" : s;
    }
}
