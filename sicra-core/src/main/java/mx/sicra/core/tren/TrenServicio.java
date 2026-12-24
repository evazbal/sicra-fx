package mx.sicra.core.tren;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * Tren de seguimiento del protocolo: en qué etapa fenológica está cada melga activa y si requiere atención, derivado
 * de fechas que SiCRA ya captura (siembra, primer pase de inducción, cosecha objetivo). Fuente ÚNICA del cálculo para
 * el Tren, sus reportes, ProgNut, BioBalance, la IA y el KPI del tablero.
 */
public class TrenServicio {

    private final TrenDAO dao;

    public TrenServicio() {
        this(ProveedorConexion.POOL);
    }

    public TrenServicio(ProveedorConexion conexiones) {
        this.dao = new TrenDAO(conexiones);
    }

    public List<MelgaTren> porEmpresa(int idEmpresa, LocalDate hoy) throws SQLException {
        return dao.melgas(TrenDAO.Filtro.empresa(idEmpresa), dia(hoy));
    }

    public List<MelgaTren> porLote(int idLote, LocalDate hoy) throws SQLException {
        return dao.melgas(TrenDAO.Filtro.lote(idLote), dia(hoy));
    }

    /** Las melgas dadas ubicadas a {@code hoy} (p. ej. la fecha de una aplicación); vacío si no hay ids. */
    public List<MelgaTren> porMelgas(Collection<Integer> ids, LocalDate hoy) throws SQLException {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        return dao.melgas(TrenDAO.Filtro.melgas(ids), dia(hoy));
    }

    /** Melgas que requieren atención (con alerta), para el KPI del tablero. */
    public int conteoAtencion(int idEmpresa) throws SQLException {
        return (int) porEmpresa(idEmpresa, null).stream().filter(MelgaTren::excede).count();
    }

    /** Estaciones visibles de un grupo; las de piña si el catálogo no responde o no tiene. */
    public List<Estacion> estaciones(String claveGrupo) {
        try {
            List<Estacion> l = dao.estaciones(claveGrupo);
            return l.isEmpty() ? Estacion.RESPALDO_PINA : l;
        } catch (SQLException e) {
            return Estacion.RESPALDO_PINA;
        }
    }

    /**
     * Unión de las estaciones de cada grupo de cultivo presente en las melgas (en orden de idGrupoCultivo; una clave
     * compartida queda una vez, con el título y color del primer grupo): así una melga de maíz no se pierde por no
     * coincidir con las estaciones de piña.
     */
    public List<Estacion> estacionesUnion(List<MelgaTren> melgas) {
        Map<Integer, String> grupos = new TreeMap<>();
        for (MelgaTren m : melgas) {
            if (m.claveGrupo() != null) {
                grupos.put(m.idGrupoCultivo(), m.claveGrupo());
            }
        }
        if (grupos.isEmpty()) {
            return Estacion.RESPALDO_PINA;
        }
        Map<String, Estacion> union = new LinkedHashMap<>();
        for (String g : grupos.values()) {
            for (Estacion e : estaciones(g)) {
                union.putIfAbsent(e.clave(), e);
            }
        }
        return new ArrayList<>(union.values());
    }

    public List<EtapaCultivo> etapas(int idGrupo, Integer idVariedad) throws SQLException {
        return dao.etapas(idGrupo, idVariedad);
    }

    public ParametrosTren parametros() throws SQLException {
        return dao.parametros();
    }

    private static LocalDate dia(LocalDate hoy) {
        return hoy == null ? LocalDate.now() : hoy;
    }
}
