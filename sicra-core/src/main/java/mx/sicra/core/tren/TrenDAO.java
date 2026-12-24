package mx.sicra.core.tren;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * Datos del Tren: las melgas activas de la vista {@code v_tren_melga} (V201: joins, inducción y cascada de la cosecha
 * objetivo; la misma que lee SiCRA Móvil), las etapas de {@code cat_etapa_cultivo} y los umbrales de
 * {@code configuracion_sistema}. Los días se calculan aquí contra la fecha pedida, no contra el CURDATE de la vista.
 */
public class TrenDAO {

    private static final String SQL = "SELECT v.idMelga, v.idEmpresa, l.idPredio, v.idLote, v.idCiclo, v.idCultivo, "
            + "v.idVariedad, v.FertilidadSuelo, v.NombrePredio, v.NombreLote, v.identificacionMelga, v.Superficie, "
            + "v.NoPlantas, v.fechaSiembra, v.fechaInduccion, v.cosechada, v.idGrupoCultivo, v.claveGrupo, "
            + "v.UsaInduccionFloral, v.cosechaObjetivo, v.origenCosechaObjetivo "
            + "FROM v_tren_melga v JOIN lotes l ON l.idLote = v.idLote ";

    private final ProveedorConexion conexiones;

    public TrenDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    /** Filtro de melgas: {@code where} con un solo parámetro entero, o lista de ids. */
    record Filtro(String where, int valor, Collection<Integer> ids) {

        static Filtro empresa(int idEmpresa) {
            return new Filtro("WHERE v.idEmpresa = ? ", idEmpresa, null);
        }

        static Filtro lote(int idLote) {
            return new Filtro("WHERE v.idLote = ? ", idLote, null);
        }

        static Filtro melgas(Collection<Integer> ids) {
            return new Filtro(null, 0, ids);
        }
    }

    /** Las melgas del filtro, ubicadas a la fecha {@code hoy}. */
    List<MelgaTren> melgas(Filtro f, LocalDate hoy) throws SQLException {
        List<MelgaTren> l = new ArrayList<>();
        String where;
        if (f.ids() != null) {
            StringBuilder in = new StringBuilder();
            for (Integer id : f.ids()) {
                if (id != null) {
                    in.append(in.length() > 0 ? "," : "").append(id.intValue());
                }
            }
            if (in.length() == 0) {
                return l;
            }
            where = "WHERE v.idMelga IN (" + in + ") ";
        } else {
            where = f.where();
        }
        try (Connection c = conexiones.abrir()) {
            ParametrosTren p = parametros(c);
            Map<String, List<EtapaCultivo>> cache = new HashMap<>();
            try (PreparedStatement ps = c.prepareStatement(SQL + where + "ORDER BY v.NombreLote, v.fechaSiembra")) {
                if (f.ids() == null) {
                    ps.setInt(1, f.valor());
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        l.add(ubicar(c, rs, hoy, p, cache));
                    }
                }
            }
        }
        return l;
    }

    private MelgaTren ubicar(Connection c, ResultSet rs, LocalDate hoy, ParametrosTren p,
            Map<String, List<EtapaCultivo>> cache) throws SQLException {
        Integer idVariedad = (Integer) rs.getObject("idVariedad");
        LocalDate siembra = fecha(rs, "fechaSiembra");
        LocalDate induccion = fecha(rs, "fechaInduccion");
        LocalDate objetivo = fecha(rs, "cosechaObjetivo");
        boolean cosechada = rs.getBoolean("cosechada");
        int idGrupo = rs.getInt("idGrupoCultivo");
        String claveGrupo = rs.getString("claveGrupo");
        Integer ciclo = null;
        if (objetivo != null && siembra != null) {
            long d = ChronoUnit.DAYS.between(siembra, objetivo);
            ciclo = d > 0 ? (int) d : null;
        }
        ModeloGrupoCultivo modelo = ModelosCultivo.porClave(claveGrupo);
        String etapa;
        UnidadTiempo unidad;
        int dias;
        String alerta;
        if (cosechada) {
            // la cosechada no se clasifica por días; la unidad es la del grupo
            etapa = MelgaTren.COSECHADA;
            unidad = modelo.usaInduccionFloral() ? UnidadTiempo.DDI : UnidadTiempo.DDS;
            dias = 0;
            alerta = null;
        } else if (siembra == null) {
            etapa = null;               // sin siembra no hay reloj (captura incompleta)
            unidad = UnidadTiempo.DDS;
            dias = 0;
            alerta = null;
        } else {
            List<EtapaCultivo> etapas = cache.get(idGrupo + "|" + idVariedad);
            if (etapas == null) {
                etapas = etapas(c, idGrupo, idVariedad);
                cache.put(idGrupo + "|" + idVariedad, etapas);
            }
            EtapaCalculada e = modelo.clasificar(new ContextoFenologico(hoy, siembra, induccion, objetivo, p), etapas);
            etapa = e.clave();
            unidad = e.unidad();
            dias = e.dias();
            alerta = e.tipoAlerta();
        }
        LocalDate io = objetivo == null ? null : objetivo.minusDays(p.cosechaPostInduccion());
        Integer desfase = induccion != null && io != null ? (int) ChronoUnit.DAYS.between(io, induccion) : null;
        return new MelgaTren(rs.getInt("idMelga"), rs.getInt("idEmpresa"), rs.getInt("idPredio"), rs.getInt("idLote"), rs.getInt("idCiclo"),
                rs.getInt("idCultivo"), idVariedad, rs.getString("FertilidadSuelo"), rs.getString("NombrePredio"),
                rs.getString("NombreLote"), rs.getString("identificacionMelga"), rs.getDouble("Superficie"),
                rs.getInt("NoPlantas"), siembra, induccion, cosechada, idGrupo, claveGrupo,
                rs.getBoolean("UsaInduccionFloral"), objetivo, rs.getString("origenCosechaObjetivo"), ciclo, etapa,
                unidad, dias, alerta, desfase);
    }

    /**
     * Etapas de (grupo, variedad), visibles o no (la clasificación las necesita todas); si la variedad no tiene juego
     * propio, las del grupo.
     */
    public List<EtapaCultivo> etapas(int idGrupo, Integer idVariedad) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return etapas(c, idGrupo, idVariedad);
        }
    }

    private static List<EtapaCultivo> etapas(Connection c, int idGrupo, Integer idVariedad) throws SQLException {
        List<EtapaCultivo> propias = consultarEtapas(c, idGrupo, idVariedad);
        if (idVariedad == null || !propias.isEmpty()) {
            return propias;
        }
        return consultarEtapas(c, idGrupo, null);
    }

    private static List<EtapaCultivo> consultarEtapas(Connection c, int idGrupo, Integer idVariedad)
            throws SQLException {
        List<EtapaCultivo> l = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT Clave, Titulo, Orden, UnidadTiempo, DiaInicio, "
                + "FronteraInicio, ColorHex, VisibleEnTren FROM cat_etapa_cultivo WHERE idGrupoCultivo = ? "
                + "AND idVariedad <=> ? ORDER BY Orden")) {
            ps.setInt(1, idGrupo);
            if (idVariedad != null) {
                ps.setInt(2, idVariedad);
            } else {
                ps.setNull(2, Types.INTEGER);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new EtapaCultivo(rs.getString(1), rs.getString(2), rs.getInt(3),
                            UnidadTiempo.valueOf(rs.getString(4)), (Integer) rs.getObject(5), rs.getString(6),
                            rs.getString(7), rs.getBoolean(8)));
                }
            }
        }
        return l;
    }

    /** Estaciones visibles de un grupo (sin Cosechada), en orden; vacío si el grupo no tiene. */
    public List<Estacion> estaciones(String claveGrupo) throws SQLException {
        List<Estacion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT e.Clave, e.Titulo, e.ColorHex FROM cat_etapa_cultivo e "
                + "JOIN cat_grupo_cultivo g ON g.idGrupoCultivo = e.idGrupoCultivo "
                + "WHERE g.Clave = ? AND e.idVariedad IS NULL AND e.VisibleEnTren = 1 ORDER BY e.Orden")) {
            ps.setString(1, claveGrupo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new Estacion(rs.getString(1), rs.getString(2), rs.getString(3)));
                }
            }
        }
        return l;
    }

    public ParametrosTren parametros() throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return parametros(c);
        }
    }

    private static ParametrosTren parametros(Connection c) throws SQLException {
        Map<String, String> v = new HashMap<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT parametro_key, parametro_value FROM configuracion_sistema WHERE parametro_key LIKE 'dias\\_%'");
                ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                v.put(rs.getString(1), rs.getString(2));
            }
        }
        return ParametrosTren.de(v);
    }

    private static LocalDate fecha(ResultSet rs, String col) throws SQLException {
        Date d = rs.getDate(col);
        return d == null ? null : d.toLocalDate();
    }
}
