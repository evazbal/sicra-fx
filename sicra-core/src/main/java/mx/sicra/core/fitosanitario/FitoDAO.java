package mx.sicra.core.fitosanitario;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.servicio.ErrorNegocio;

/** {@link FitoRepositorio} sobre MySQL. */
public class FitoDAO implements FitoRepositorio {

    private static final String AGENTE = "SELECT idAgente, nombreComun, nombreCientifico, autor, tipoAgente, subtipo, "
            + "ordenTax, familiaTax, agenteCausal, esVector, morfologia, biologiaCiclo, activo, claveCatalogo, "
            + "origenCatalogo, versionCatalogo, modificadoLocal FROM fito_agente ";

    private static final String FICHA = "SELECT f.idFicha, f.idAgente, f.idCultivo, c.Nombre, f.estatusZona, "
            + "f.potencialDano, f.potencialDanoNota, f.unidadMonitoreo, f.estadoFicha, f.origen, f.autorFicha, "
            + "f.danoSintomas, f.condicionesFavorables, f.monitoreoMetodo, f.manejoCultural, f.manejoBiologico, "
            + "f.manejoEtologicoFisico, f.manejoGenetico, f.manejoResistencia, f.relacionNutricional, f.referencias, "
            + "f.notasLocales, f.version, f.fechaRevision, f.origenCatalogo, f.versionCatalogo, f.modificadoLocal "
            + "FROM fito_ficha f JOIN cat_cultivo c ON c.idCultivo = f.idCultivo ";

    private final ProveedorConexion conexiones;

    public FitoDAO() {
        this(ProveedorConexion.POOL);
    }

    public FitoDAO(ProveedorConexion conexiones) {
        this.conexiones = conexiones;
    }

    @Override
    public <T> T enTransaccion(Trabajo<T> t) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            if (!c.getAutoCommit()) {
                return t.correr(new FitoDAO(() -> sinCerrar(c)));   // ya en la transacción de quien llama
            }
            c.setAutoCommit(false);
            try {
                T r = t.correr(new FitoDAO(() -> sinCerrar(c)));
                c.commit();
                return r;
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(true);
            }
        }
    }

    /** La misma conexión, pero cerrarla no la cierra (la cierra {@link #enTransaccion}). */
    private static Connection sinCerrar(Connection c) {
        return (Connection) Proxy.newProxyInstance(FitoDAO.class.getClassLoader(), new Class<?>[]{Connection.class},
                (p, m, args) -> {
                    if (m.getName().equals("close")) {
                        return null;
                    }
                    try {
                        return m.invoke(c, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    // ------------------------------------------------------------------ catálogos

    @Override
    public LinkedHashMap<Integer, String> cultivos() throws SQLException {
        LinkedHashMap<Integer, String> m = new LinkedHashMap<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idCultivo, Nombre FROM cat_cultivo WHERE Activo = 1 ORDER BY Nombre");
                ResultSet r = ps.executeQuery()) {
            while (r.next()) {
                m.put(r.getInt(1), r.getString(2));
            }
        }
        return m;
    }

    @Override
    public LinkedHashMap<Integer, String> etapas(int idCultivo) throws SQLException {
        LinkedHashMap<Integer, String> m = new LinkedHashMap<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT e.idEtapa, e.Clave, e.Titulo FROM cat_etapa_cultivo e "
                + "JOIN cat_cultivo c ON c.idGrupoCultivo = e.idGrupoCultivo "
                + "WHERE c.idCultivo = ? AND e.idVariedad IS NULL ORDER BY e.Orden")) {
            ps.setInt(1, idCultivo);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    m.put(r.getInt(1), r.getString(2) + " — " + r.getString(3));
                }
            }
        }
        return m;
    }

    @Override
    public Optional<Integer> cultivoPorNombre(String nombre) throws SQLException {
        if (nombre == null || nombre.isBlank()) {
            return Optional.empty();
        }
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idCultivo FROM cat_cultivo WHERE Nombre = ? LIMIT 1")) {
            ps.setString(1, nombre.strip());
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? Optional.of(r.getInt(1)) : Optional.empty();
            }
        }
    }

    @Override
    public java.util.Map<Integer, Integer> fichasPorCultivo() throws SQLException {
        java.util.Map<Integer, Integer> m = new java.util.HashMap<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idCultivo, COUNT(*) FROM fito_ficha GROUP BY idCultivo"); ResultSet r = ps.executeQuery()) {
            while (r.next()) {
                m.put(r.getInt(1), r.getInt(2));
            }
        }
        return m;
    }

    // -------------------------------------------------------------------- agentes

    @Override
    public List<Agente> agentes(TipoAgente tipo, String texto) throws SQLException {
        StringBuilder sql = new StringBuilder(AGENTE).append("WHERE activo = 1");
        boolean conTexto = texto != null && !texto.isBlank();
        if (tipo != null) {
            sql.append(" AND tipoAgente = ?");
        }
        if (conTexto) {
            sql.append(" AND (nombreComun LIKE ? OR nombreCientifico LIKE ?)");
        }
        sql.append(" ORDER BY nombreComun, idAgente");
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql.toString())) {
            int i = 1;
            if (tipo != null) {
                ps.setString(i++, tipo.name());
            }
            if (conTexto) {
                String like = "%" + texto.strip() + "%";
                ps.setString(i++, like);
                ps.setString(i, like);
            }
            return agentes(ps);
        }
    }

    @Override
    public List<Agente> todosLosAgentes() throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(AGENTE + "ORDER BY idAgente")) {
            return agentes(ps);
        }
    }

    @Override
    public Optional<Agente> agente(int idAgente) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(AGENTE + "WHERE idAgente = ?")) {
            ps.setInt(1, idAgente);
            return agentes(ps).stream().findFirst();
        }
    }

    @Override
    public Optional<Agente> agentePorClave(String clave) throws SQLException {
        if (clave == null || clave.isBlank()) {
            return Optional.empty();
        }
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                AGENTE + "WHERE claveCatalogo = ?")) {
            ps.setString(1, clave);
            return agentes(ps).stream().findFirst();
        }
    }

    private static List<Agente> agentes(PreparedStatement ps) throws SQLException {
        List<Agente> l = new ArrayList<>();
        try (ResultSet r = ps.executeQuery()) {
            while (r.next()) {
                l.add(new Agente(r.getInt(1), r.getString(2), r.getString(3), r.getString(4),
                        TipoAgente.de(r.getString(5)), r.getString(6), r.getString(7), r.getString(8), r.getString(9),
                        r.getBoolean(10), r.getString(11), r.getString(12), r.getBoolean(13),
                        new Catalogo(r.getString(14), r.getString(15), r.getInt(16), r.getBoolean(17))));
            }
        }
        return l;
    }

    @Override
    public int guardarAgente(Agente a) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            if (!a.esNuevo()) {
                try (PreparedStatement ps = c.prepareStatement("UPDATE fito_agente SET nombreComun = ?, "
                        + "nombreCientifico = ?, autor = ?, tipoAgente = ?, subtipo = ?, ordenTax = ?, familiaTax = ?, "
                        + "agenteCausal = ?, esVector = ?, morfologia = ?, biologiaCiclo = ?, activo = ? "
                        + "WHERE idAgente = ?")) {
                    enlazar(ps, a);
                    ps.setInt(13, a.id());
                    ejecutarAgente(ps, a);
                }
                return a.id();
            }
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO fito_agente (nombreComun, nombreCientifico, "
                    + "autor, tipoAgente, subtipo, ordenTax, familiaTax, agenteCausal, esVector, morfologia, "
                    + "biologiaCiclo, activo) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                enlazar(ps, a);
                ejecutarAgente(ps, a);
                return llave(ps);
            }
        }
    }

    private static void ejecutarAgente(PreparedStatement ps, Agente a) throws SQLException {
        try {
            ps.executeUpdate();
        } catch (SQLIntegrityConstraintViolationException e) {
            if (e.getMessage() != null && e.getMessage().contains("uq_agente_cientifico")) {
                throw new ErrorNegocio("Ya existe otro agente con el nombre científico «" + a.nombreCientifico()
                        + "».");
            }
            throw e;
        }
    }

    private static void enlazar(PreparedStatement ps, Agente a) throws SQLException {
        ps.setString(1, a.nombreComun());
        ps.setString(2, Textos.oNull(a.nombreCientifico()));
        ps.setString(3, Textos.oNull(a.autor()));
        ps.setString(4, a.tipo().name());
        ps.setString(5, Textos.oNull(a.subtipo()));
        ps.setString(6, Textos.oNull(a.ordenTax()));
        ps.setString(7, Textos.oNull(a.familiaTax()));
        ps.setString(8, Textos.oNull(a.agenteCausal()));
        ps.setBoolean(9, a.esVector());
        ps.setString(10, Textos.oNull(a.morfologia()));
        ps.setString(11, Textos.oNull(a.biologiaCiclo()));
        ps.setBoolean(12, a.activo());
    }

    @Override
    public void eliminarAgente(int idAgente) throws SQLException {
        ejecutar("DELETE FROM fito_agente WHERE idAgente = ?", idAgente);
    }

    // --------------------------------------------------------------------- fichas

    @Override
    public Optional<Ficha> ficha(int idAgente, int idCultivo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                FICHA + "WHERE f.idAgente = ? AND f.idCultivo = ?")) {
            ps.setInt(1, idAgente);
            ps.setInt(2, idCultivo);
            List<Ficha> l = fichas(c, ps);
            return l.stream().findFirst();
        }
    }

    @Override
    public List<Ficha> fichasDeAgente(int idAgente) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                FICHA + "WHERE f.idAgente = ? ORDER BY f.idCultivo")) {
            ps.setInt(1, idAgente);
            return fichas(c, ps);
        }
    }

    private static List<Ficha> fichas(Connection c, PreparedStatement ps) throws SQLException {
        List<Ficha> cab = new ArrayList<>();
        try (ResultSet r = ps.executeQuery()) {
            while (r.next()) {
                Date fr = r.getDate(24);
                cab.add(new Ficha(r.getInt(1), r.getInt(2), r.getInt(3), r.getString(4), r.getString(5),
                        r.getString(6), r.getString(7), r.getString(8), r.getString(9), r.getString(10),
                        r.getString(11), r.getString(12), r.getString(13), r.getString(14), r.getString(15),
                        r.getString(16), r.getString(17), r.getString(18), r.getString(19), r.getString(20),
                        r.getString(21), r.getString(22), r.getInt(23), fr == null ? null : fr.toLocalDate(),
                        new Catalogo(null, r.getString(25), r.getInt(26), r.getBoolean(27)), null, null, null));
            }
        }
        List<Ficha> l = new ArrayList<>();
        for (Ficha f : cab) {
            l.add(f.conHijos(umbrales(c, f.id()), controles(c, f.id()), predisposiciones(c, f.id())));
        }
        return l;
    }

    private static List<Umbral> umbrales(Connection c, int idFicha) throws SQLException {
        List<Umbral> l = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT u.idEtapa, IFNULL(CONCAT(e.Clave, ' — ', e.Titulo), ''), "
                + "u.umbralOperador, u.umbralValor, u.umbralTexto, u.notas FROM fito_ficha_umbral u "
                + "LEFT JOIN cat_etapa_cultivo e ON e.idEtapa = u.idEtapa WHERE u.idFicha = ? "
                + "ORDER BY e.Orden, u.idUmbral")) {
            ps.setInt(1, idFicha);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new Umbral(entero(r, 1), r.getString(2), r.getString(3), decimal(r, 4), r.getString(5),
                            r.getString(6)));
                }
            }
        }
        return l;
    }

    private static List<Control> controles(Connection c, int idFicha) throws SQLException {
        List<Control> l = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT ingredienteActivo, sistemaGrupo, codigoGrupo, dosis, "
                + "momento, idEtapa, phiDias, reentradaHoras, notas FROM fito_ficha_control WHERE idFicha = ? "
                + "ORDER BY orden, idControl")) {
            ps.setInt(1, idFicha);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new Control(r.getString(1), r.getString(2), r.getString(3), r.getString(4), r.getString(5),
                            entero(r, 6), entero(r, 7), entero(r, 8), r.getString(9)));
                }
            }
        }
        return l;
    }

    private static List<Predisposicion> predisposiciones(Connection c, int idFicha) throws SQLException {
        List<Predisposicion> l = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT factor, nivel, notas FROM fito_ficha_predisposicion "
                + "WHERE idFicha = ? ORDER BY factor")) {
            ps.setInt(1, idFicha);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new Predisposicion(r.getString(1), r.getString(2), r.getString(3)));
                }
            }
        }
        return l;
    }

    @Override
    public int guardarFicha(Ficha f) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            int id = f.id();
            if (!f.esNueva()) {
                try (PreparedStatement ps = c.prepareStatement("UPDATE fito_ficha SET estatusZona = ?, "
                        + "danoSintomas = ?, condicionesFavorables = ?, monitoreoMetodo = ?, unidadMonitoreo = ?, "
                        + "potencialDano = ?, potencialDanoNota = ?, manejoCultural = ?, manejoBiologico = ?, "
                        + "manejoEtologicoFisico = ?, manejoGenetico = ?, manejoResistencia = ?, "
                        + "relacionNutricional = ?, referencias = ?, notasLocales = ?, estadoFicha = ?, origen = ?, "
                        + "version = ?, fechaRevision = ?, autorFicha = ? WHERE idFicha = ?")) {
                    enlazar(ps, f, 1);
                    ps.setInt(21, id);
                    ps.executeUpdate();
                }
            } else {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO fito_ficha (idAgente, idCultivo, "
                        + "estatusZona, danoSintomas, condicionesFavorables, monitoreoMetodo, unidadMonitoreo, "
                        + "potencialDano, potencialDanoNota, manejoCultural, manejoBiologico, manejoEtologicoFisico, "
                        + "manejoGenetico, manejoResistencia, relacionNutricional, referencias, notasLocales, "
                        + "estadoFicha, origen, version, fechaRevision, autorFicha) "
                        + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, f.idAgente());
                    ps.setInt(2, f.idCultivo());
                    enlazar(ps, f, 3);
                    ps.executeUpdate();
                    id = llave(ps);
                }
            }
            hijos(c, id, f);
            return id;
        }
    }

    private static void enlazar(PreparedStatement ps, Ficha f, int i) throws SQLException {
        ps.setString(i++, Textos.oNull(f.estatusZona()));
        ps.setString(i++, Textos.oNull(f.danoSintomas()));
        ps.setString(i++, Textos.oNull(f.condicionesFavorables()));
        ps.setString(i++, Textos.oNull(f.monitoreoMetodo()));
        ps.setString(i++, Textos.oNull(f.unidadMonitoreo()));
        ps.setString(i++, Textos.oNull(f.potencialDano()));
        ps.setString(i++, Textos.oNull(f.potencialDanoNota()));
        ps.setString(i++, Textos.oNull(f.manejoCultural()));
        ps.setString(i++, Textos.oNull(f.manejoBiologico()));
        ps.setString(i++, Textos.oNull(f.manejoEtologicoFisico()));
        ps.setString(i++, Textos.oNull(f.manejoGenetico()));
        ps.setString(i++, Textos.oNull(f.manejoResistencia()));
        ps.setString(i++, Textos.oNull(f.relacionNutricional()));
        ps.setString(i++, Textos.oNull(f.referencias()));
        ps.setString(i++, Textos.oNull(f.notasLocales()));
        ps.setString(i++, f.estado());
        ps.setString(i++, f.origen());
        ps.setInt(i++, f.version());
        if (f.fechaRevision() == null) {
            ps.setNull(i++, Types.DATE);
        } else {
            ps.setDate(i++, Date.valueOf(f.fechaRevision()));
        }
        ps.setString(i, Textos.oNull(f.autorFicha()));
    }

    private static void hijos(Connection c, int idFicha, Ficha f) throws SQLException {
        for (String t : new String[]{"fito_ficha_umbral", "fito_ficha_control", "fito_ficha_predisposicion"}) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM " + t + " WHERE idFicha = ?")) {
                ps.setInt(1, idFicha);
                ps.executeUpdate();
            }
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO fito_ficha_umbral (idFicha, idEtapa, umbralTexto, "
                + "umbralValor, umbralOperador, notas) VALUES (?,?,?,?,?,?)")) {
            for (Umbral u : f.umbrales()) {
                ps.setInt(1, idFicha);
                entero(ps, 2, u.idEtapa());
                ps.setString(3, Textos.oNull(u.texto()));
                if (u.valor() == null) {
                    ps.setNull(4, Types.DECIMAL);
                } else {
                    ps.setBigDecimal(4, java.math.BigDecimal.valueOf(u.valor()));
                }
                ps.setString(5, Textos.oNull(u.operador()));
                ps.setString(6, Textos.oNull(u.notas()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO fito_ficha_control (idFicha, ingredienteActivo, "
                + "sistemaGrupo, codigoGrupo, dosis, momento, idEtapa, phiDias, reentradaHoras, orden, notas) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?)")) {
            int orden = 1;
            for (Control k : f.controles()) {
                ps.setInt(1, idFicha);
                ps.setString(2, k.ingrediente());
                ps.setString(3, Textos.oNull(k.sistema()));
                ps.setString(4, Textos.oNull(k.codigo()));
                ps.setString(5, Textos.oNull(k.dosis()));
                ps.setString(6, Textos.oNull(k.momento()));
                entero(ps, 7, k.idEtapa());
                entero(ps, 8, k.phiDias());
                entero(ps, 9, k.reentradaHoras());
                ps.setInt(10, orden++);
                ps.setString(11, Textos.oNull(k.notas()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO fito_ficha_predisposicion (idFicha, factor, nivel, "
                + "notas) VALUES (?,?,?,?)")) {
            for (Predisposicion p : f.predisposiciones()) {
                ps.setInt(1, idFicha);
                ps.setString(2, p.factor());
                ps.setString(3, p.nivel());
                ps.setString(4, Textos.oNull(p.notas()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    // ----------------------------------------------------------------- relaciones

    @Override
    public List<Relacion> relaciones(int idAgente) throws SQLException {
        List<Relacion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT r.idAgenteRel, a.nombreComun, r.tipoRelacion, r.notas FROM fito_relacion r "
                + "JOIN fito_agente a ON a.idAgente = r.idAgenteRel WHERE r.idAgente = ? "
                + "ORDER BY a.nombreComun, r.idAgenteRel, r.tipoRelacion")) {
            ps.setInt(1, idAgente);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new Relacion(r.getInt(1), r.getString(2), r.getString(3), r.getString(4)));
                }
            }
        }
        return l;
    }

    @Override
    public void guardarRelaciones(int idAgente, List<Relacion> relaciones) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM fito_relacion WHERE idAgente = ?")) {
                ps.setInt(1, idAgente);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO fito_relacion (idAgente, idAgenteRel, tipoRelacion, notas) VALUES (?,?,?,?)")) {
                for (Relacion r : relaciones) {
                    ps.setInt(1, idAgente);
                    ps.setInt(2, r.idAgenteRel());
                    ps.setString(3, r.tipo());
                    ps.setString(4, Textos.oNull(r.notas()));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        }
    }

    @Override
    public void agregarRelacionSiNoExiste(int idAgente, int idAgenteRel, String tipo, String notas)
            throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT IGNORE INTO fito_relacion (idAgente, idAgenteRel, tipoRelacion, notas) VALUES (?,?,?,?)")) {
            ps.setInt(1, idAgente);
            ps.setInt(2, idAgenteRel);
            ps.setString(3, tipo);
            ps.setString(4, Textos.oNull(notas));
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------- catálogo

    @Override
    public void catalogoAgente(int idAgente, Catalogo k) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE fito_agente SET "
                + "claveCatalogo = ?, origenCatalogo = ?, versionCatalogo = ?, modificadoLocal = ? WHERE idAgente = ?")) {
            ps.setString(1, k.clave());
            ps.setString(2, k.origen());
            ps.setInt(3, k.version());
            ps.setBoolean(4, k.modificadoLocal());
            ps.setInt(5, idAgente);
            ps.executeUpdate();
        }
    }

    @Override
    public void catalogoFicha(int idFicha, Catalogo k) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE fito_ficha SET "
                + "origenCatalogo = ?, versionCatalogo = ?, modificadoLocal = ? WHERE idFicha = ?")) {
            ps.setString(1, k.origen());
            ps.setInt(2, k.version());
            ps.setBoolean(3, k.modificadoLocal());
            ps.setInt(4, idFicha);
            ps.executeUpdate();
        }
    }

    @Override
    public void catalogoFoto(int idFoto, Catalogo k) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE fito_foto SET "
                + "claveFoto = ?, origenCatalogo = ?, versionCatalogo = ? WHERE idFoto = ?")) {
            ps.setString(1, k.clave());
            ps.setString(2, k.origen());
            ps.setInt(3, k.version());
            ps.setInt(4, idFoto);
            ps.executeUpdate();
        }
    }

    // ---------------------------------------------------------------------- fotos

    @Override
    public List<Foto> fotos(int idAgente) throws SQLException {
        List<Foto> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("SELECT idFoto, idAgente, "
                + "idFicha, etiqueta, orden, claveFoto, origenCatalogo, versionCatalogo FROM fito_foto "
                + "WHERE idAgente = ? ORDER BY orden, idFoto")) {
            ps.setInt(1, idAgente);
            try (ResultSet r = ps.executeQuery()) {
                while (r.next()) {
                    l.add(new Foto(r.getInt(1), r.getInt(2), entero(r, 3), r.getString(4), entero(r, 5),
                            new Catalogo(r.getString(6), r.getString(7), r.getInt(8), false)));
                }
            }
        }
        return l;
    }

    @Override
    public byte[] imagen(int idFoto) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT imagen FROM fito_foto WHERE idFoto = ?")) {
            ps.setInt(1, idFoto);
            try (ResultSet r = ps.executeQuery()) {
                return r.next() ? r.getBytes(1) : null;
            }
        }
    }

    @Override
    public int agregarFoto(int idAgente, String etiqueta, byte[] imagen, Integer orden) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO fito_foto (idAgente, idFicha, etiqueta, imagen, orden) VALUES (?, NULL, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idAgente);
            ps.setString(2, Textos.oNull(etiqueta));
            ps.setBytes(3, imagen);
            entero(ps, 4, orden);
            ps.executeUpdate();
            return llave(ps);
        }
    }

    @Override
    public void etiquetaFoto(int idFoto, String etiqueta) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE fito_foto SET etiqueta = ? WHERE idFoto = ?")) {
            ps.setString(1, Textos.oNull(etiqueta));
            ps.setInt(2, idFoto);
            ps.executeUpdate();
        }
    }

    @Override
    public void imagenFoto(int idFoto, byte[] imagen) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE fito_foto SET imagen = ? WHERE idFoto = ?")) {
            ps.setBytes(1, imagen);
            ps.setInt(2, idFoto);
            ps.executeUpdate();
        }
    }

    @Override
    public void eliminarFoto(int idFoto) throws SQLException {
        ejecutar("DELETE FROM fito_foto WHERE idFoto = ?", idFoto);
    }

    // ------------------------------------------------------------------ utilidades

    private void ejecutar(String sql, int id) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    private static int llave(PreparedStatement ps) throws SQLException {
        try (ResultSet k = ps.getGeneratedKeys()) {
            if (!k.next()) {
                throw new SQLException("La base no devolvió el id del registro nuevo.");
            }
            return k.getInt(1);
        }
    }

    private static Integer entero(ResultSet r, int i) throws SQLException {
        int v = r.getInt(i);
        return r.wasNull() ? null : v;
    }

    private static Double decimal(ResultSet r, int i) throws SQLException {
        java.math.BigDecimal v = r.getBigDecimal(i);
        return v == null ? null : v.doubleValue();
    }

    private static void entero(PreparedStatement ps, int i, Integer v) throws SQLException {
        if (v == null) {
            ps.setNull(i, Types.INTEGER);
        } else {
            ps.setInt(i, v);
        }
    }
}
