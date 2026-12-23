package mx.sicra.core.lotes;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.ProveedorConexion;

/**
 * {@link LotesRepositorio} sobre MySQL. Las bajas revisan antes los registros que dependen del predio, lote o melga
 * y devuelven cuál lo impide; cualquier otro problema llega como {@link SQLException} con el mensaje real.
 */
public class LotesDAO implements LotesRepositorio {

    private static final String LOTES = "SELECT lotes.idLote, lotes.idPredio, prognut.idProgNut, prognut.NombrePrograma, "
            + "prognut.Ciclo AS ProgCiclo, lotes.idCiclo, lotes.Ciclo, lotes.NombreLote, lotes.Superficie, "
            + "lotes.StatusActivo, lotes.idEstacionClimatica, lotes.FechaCosechaObjetivo, lotes.CicloObjetivoDias, "
            + "lotes.FechaInduccionObjetivo, lotes.CicloInduccionDias, lotes.FertilidadSuelo, lotes.idCultivo, "
            + "lotes.RendimientoObjetivo, lotes.Latitud, lotes.Longitud, lotes.idProtocolo "
            + "FROM lotes INNER JOIN predios ON lotes.idPredio = predios.idPredio "
            + "INNER JOIN prognut ON lotes.idProgNut = prognut.idProgNut ";

    private static final String SUBDIVIDE = "SELECT cg.SeSubdivideEnMelgas FROM cat_cultivo cc "
            + "INNER JOIN cat_grupo_cultivo cg ON cc.idGrupoCultivo = cg.idGrupoCultivo WHERE cc.idCultivo = ?";

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public LotesDAO() {
        this(ProveedorConexion.POOL, RegistroCambios.NINGUNO);
    }

    public LotesDAO(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    // =========================================================================== catálogos

    @Override
    public List<Opcion> ciclos() throws SQLException {
        List<Opcion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT idCiclos, NombreCiclo FROM ciclos ORDER BY NombreCiclo")) {
            while (rs.next()) {
                l.add(new Opcion(rs.getInt(1), rs.getString(2)));
            }
        }
        return l;
    }

    @Override
    public List<Opcion> estaciones() throws SQLException {
        List<Opcion> l = new ArrayList<>();
        l.add(new Opcion(null, "Sin Estación (Histórico 2024)"));
        try (Connection c = conexiones.abrir(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT idEstacionClimatica, NombreEstacion, FuenteDatos "
                        + "FROM estaciones_climaticas ORDER BY NombreEstacion")) {
            while (rs.next()) {
                String nombre = rs.getString(2);
                String fuente = rs.getString(3);
                l.add(new Opcion(rs.getInt(1), fuente != null && !fuente.trim().isEmpty()
                        ? nombre + " (" + fuente.trim() + ")" : nombre));
            }
        }
        return l;
    }

    @Override
    public List<CultivoLote> cultivos() throws SQLException {
        List<CultivoLote> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); Statement st = c.createStatement();
                ResultSet rs = st.executeQuery("SELECT cc.idCultivo, cc.Nombre, cc.RequiereTipoPlanta, "
                        + "cg.SeSubdivideEnMelgas, cg.UsaInduccionFloral FROM cat_cultivo cc "
                        + "INNER JOIN cat_grupo_cultivo cg ON cc.idGrupoCultivo = cg.idGrupoCultivo "
                        + "WHERE cc.Activo = 1 ORDER BY cc.Nombre")) {
            while (rs.next()) {
                l.add(new CultivoLote(rs.getInt(1), rs.getString(2), rs.getBoolean(3), rs.getBoolean(4),
                        rs.getBoolean(5)));
            }
        }
        return l;
    }

    @Override
    public boolean seSubdivideEnMelgas(int idCultivo) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return seSubdivide(c, idCultivo);
        }
    }

    private static boolean seSubdivide(Connection c, int idCultivo) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SUBDIVIDE)) {
            ps.setInt(1, idCultivo);
            try (ResultSet rs = ps.executeQuery()) {
                return !rs.next() || rs.getBoolean(1);
            }
        }
    }

    @Override
    public List<Opcion> protocolos(int idCultivo) throws SQLException {
        List<Opcion> l = new ArrayList<>();
        String sql = "SELECT id_protocolo, nombre FROM cat_protocolos_nutricion WHERE status = 1 "
                + (idCultivo > 0 ? "AND idCultivo = ? " : "") + "ORDER BY nombre";
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (idCultivo > 0) {
                ps.setInt(1, idCultivo);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new Opcion(rs.getInt(1), rs.getString(2)));
                }
            }
        }
        return l;
    }

    @Override
    public int protocoloBaseDePrograma(int idProgNut) throws SQLException {
        if (idProgNut <= 0) {
            return 0;
        }
        return entero("SELECT id_protocolo_base FROM prognut WHERE idProgNut = ?", idProgNut);
    }

    @Override
    public int densidadPrograma(int idLote) throws SQLException {
        return entero("SELECT p.Densidad FROM lotes l INNER JOIN prognut p ON l.idProgNut = p.idProgNut "
                + "WHERE l.idLote = ?", idLote);
    }

    @Override
    public int diasCosechaPostInduccion() throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT parametro_value FROM configuracion_sistema WHERE parametro_key = 'dias_cosecha_post_induccion'");
                ResultSet rs = ps.executeQuery()) {
            if (rs.next() && rs.getString(1) != null) {
                try {
                    return Integer.parseInt(rs.getString(1).trim());
                } catch (NumberFormatException e) {
                    return 170;
                }
            }
        }
        return 170;
    }

    // =========================================================================== predios

    @Override
    public List<Predio> predios(int idEmpresa) throws SQLException {
        List<Predio> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT p.idPredio, p.idEmpresa, p.NombrePredio, p.idMunicipio, m.NombreMunicipio, p.Superficie, "
                + "p.Propietario, p.Tenencia FROM predios p LEFT JOIN municipios m ON p.idMunicipio = m.idMunicipio "
                + "WHERE p.idEmpresa = ? ORDER BY p.NombrePredio")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new Predio(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getInt(4), rs.getString(5),
                            rs.getFloat(6), rs.getString(7), rs.getString(8)));
                }
            }
        }
        return l;
    }

    @Override
    public Double superficiePredio(int idPredio) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT Superficie FROM predios WHERE idPredio = ?")) {
            ps.setInt(1, idPredio);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? (double) rs.getFloat(1) : null;
            }
        }
    }

    @Override
    public boolean tieneVencimientoRenta(int idPredio) throws SQLException {
        return existe("SELECT 1 FROM rentapredios WHERE idPredio = ? LIMIT 1", idPredio);
    }

    @Override
    public LocalDate ultimoVencimientoRenta(int idPredio) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT Vencimiento FROM rentapredios WHERE idPredio = ? ORDER BY Vencimiento DESC LIMIT 1")) {
            ps.setInt(1, idPredio);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? fecha(rs.getDate(1)) : null;
            }
        }
    }

    @Override
    public List<SuperficieCiclo> superficiePorCiclo(int idPredio) throws SQLException {
        List<SuperficieCiclo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT l.idCiclo, MAX(l.Ciclo), SUM(l.Superficie) FROM lotes l WHERE l.idPredio = ? "
                + "GROUP BY l.idCiclo ORDER BY 3 DESC")) {
            ps.setInt(1, idPredio);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new SuperficieCiclo(rs.getInt(1), rs.getString(2), rs.getDouble(3)));
                }
            }
        }
        return l;
    }

    @Override
    public int plantasPredio(int idPredio, int idCiclo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT SUM(NoPlantas) FROM melgas INNER JOIN lotes ON melgas.idLote = lotes.idLote "
                + "WHERE lotes.idPredio = ? AND lotes.idCiclo = ?")) {
            ps.setInt(1, idPredio);
            ps.setInt(2, idCiclo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    @Override
    public int insertarPredio(Predio p) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO predios (idPredio, idEmpresa, NombrePredio, idMunicipio, Superficie, Propietario, Tenencia) "
                + "VALUES (null, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            datosPredio(ps, p);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                return k.next() ? k.getInt(1) : 0;
            }
        }
    }

    @Override
    public void actualizarPredio(Predio p) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE predios SET idEmpresa = ?, NombrePredio = ?, idMunicipio = ?, Superficie = ?, Propietario = ?, "
                + "Tenencia = ? WHERE idPredio = ?")) {
            datosPredio(ps, p);
            ps.setInt(7, p.id());
            ps.executeUpdate();
        }
    }

    private static void datosPredio(PreparedStatement ps, Predio p) throws SQLException {
        ps.setInt(1, p.idEmpresa());
        ps.setString(2, p.nombre());
        ps.setInt(3, p.idMunicipio());
        ps.setFloat(4, (float) p.superficie());
        ps.setString(5, p.propietario());
        ps.setString(6, p.tenencia());
    }

    @Override
    public Borrado.Predio borrarPredio(int idPredio) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            if (existe(c, "lotes", "idPredio", idPredio)) {
                return Borrado.Predio.EN_USO_LOTES;
            }
            if (existe(c, "rentapredios", "idPredio", idPredio)) {
                return Borrado.Predio.EN_USO_RENTA;
            }
            if (existe(c, "contratosrenta", "idpredio", idPredio)) {
                return Borrado.Predio.EN_USO_CONTRATOS;
            }
            if (existe(c, "salidaalmacen", "idPredio", idPredio)) {
                return Borrado.Predio.EN_USO_SALIDA_ALMACEN;
            }
            if (existe(c, "sobrantecampo", "idPredio", idPredio)) {
                return Borrado.Predio.EN_USO_SOBRANTE_CAMPO;
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM predios WHERE idPredio = ?")) {
                ps.setInt(1, idPredio);
                return ps.executeUpdate() == 1 ? Borrado.Predio.OK : Borrado.Predio.ERROR;
            }
        }
    }

    // =========================================================================== lotes

    @Override
    public List<Lote> lotes(int idPredio) throws SQLException {
        return lotes("WHERE predios.idPredio = ?", idPredio);
    }

    @Override
    public List<Lote> lotes(int idPredio, int idCiclo) throws SQLException {
        return lotes("WHERE predios.idPredio = ? AND lotes.idCiclo = ?", idPredio, idCiclo);
    }

    @Override
    public Lote lote(int idLote) throws SQLException {
        List<Lote> l = lotes("WHERE lotes.idLote = ?", idLote);
        return l.isEmpty() ? null : l.get(0);
    }

    private List<Lote> lotes(String filtro, int... p) throws SQLException {
        List<Lote> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(LOTES + filtro)) {
            for (int i = 0; i < p.length; i++) {
                ps.setInt(i + 1, p[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new Lote(rs.getInt(1), rs.getInt(2), rs.getInt(3), rs.getString(4), rs.getString(5),
                            rs.getInt(6), rs.getString(7), rs.getString(8), rs.getFloat(9), rs.getByte(10) == 1,
                            entero(rs, 11), fecha(rs.getDate(12)), entero(rs, 13), fecha(rs.getDate(14)),
                            entero(rs, 15), rs.getString(16), rs.getInt(17), decimal(rs, 18), decimal(rs, 19),
                            decimal(rs, 20), entero(rs, 21)));
                }
            }
        }
        return l;
    }

    @Override
    public double superficieLotes(int idPredio, int idCiclo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT COALESCE(SUM(Superficie), 0) FROM lotes WHERE idPredio = ? AND idCiclo = ?")) {
            ps.setInt(1, idPredio);
            ps.setInt(2, idCiclo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0;
            }
        }
    }

    @Override
    public List<Opcion> lotesParaOrigen(int idEmpresa) throws SQLException {
        List<Opcion> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT MAX(lotes.idLote), lotes.NombreLote FROM lotes INNER JOIN predios "
                + "ON lotes.idPredio = predios.idPredio WHERE predios.idEmpresa = ? "
                + "GROUP BY lotes.NombreLote ORDER BY lotes.NombreLote")) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new Opcion(rs.getInt(1), rs.getString(2)));
                }
            }
        }
        return l;
    }

    @Override
    public int insertarLote(Lote l, SistemaCultivo sistema, MelgaImplicita implicita) throws SQLException {
        List<Object[]> bitacora = new ArrayList<>();
        int id;
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO lotes (idLote, idPredio, idProgNut, "
                        + "NombreLote, idCiclo, Ciclo, Superficie, StatusActivo, FechaApertura, FechaCierre, "
                        + "idEstacionClimatica, FechaCosechaObjetivo, idCultivo, RendimientoObjetivo, CicloObjetivoDias, "
                        + "FertilidadSuelo, FechaInduccionObjetivo, CicloInduccionDias, Latitud, Longitud, idProtocolo) "
                        + "VALUES (null, ?, ?, ?, ?, ?, ?, 1, ?, null, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, l.idPredio());
                    ps.setInt(2, l.idProgNut());
                    ps.setString(3, l.nombre());
                    ps.setInt(4, l.idCiclo());
                    ps.setString(5, l.ciclo());
                    ps.setFloat(6, (float) l.superficie());
                    ps.setDate(7, Date.valueOf(LocalDate.now()));
                    enteroONulo(ps, 8, l.idEstacion());
                    fechaONula(ps, 9, l.cosechaObjetivo());
                    ps.setInt(10, l.idCultivo());
                    decimalONulo(ps, 11, l.rendimientoObjetivo());
                    enteroONulo(ps, 12, l.cicloObjetivoDias());
                    textoONulo(ps, 13, l.fertilidadSuelo(), false);
                    fechaONula(ps, 14, l.induccionObjetivo());
                    enteroONulo(ps, 15, l.cicloInduccionDias());
                    decimalONulo(ps, 16, l.latitud());
                    decimalONulo(ps, 17, l.longitud());
                    enteroONulo(ps, 18, cero(l.idProtocolo()));
                    ps.executeUpdate();
                    try (ResultSet k = ps.getGeneratedKeys()) {
                        if (!k.next()) {
                            c.rollback();
                            return 0;
                        }
                        id = k.getInt(1);
                    }
                }
                bitacora.add(new Object[]{"lotes", "INSERT", id});
                if (!seSubdivide(c, l.idCultivo())) {
                    MelgaImplicita m = implicita != null ? implicita
                            : new MelgaImplicita(0, l.superficie(), 0, LocalDate.now(), 0, null);
                    int idM = insertarImplicita(c, id, l.superficie(),
                            m.fechaSiembra() == null ? LocalDate.now() : m.fechaSiembra(), m.noPlantas(),
                            m.idVariedad());
                    bitacora.add(new Object[]{"melgas", "INSERT", idM});
                }
                if (sistema != null) {
                    guardarSistema(c, id, sistema);
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
        anotar(bitacora);
        return id;
    }

    @Override
    public void actualizarLote(Lote l, SistemaCultivo sistema, MelgaImplicita implicita) throws SQLException {
        List<Object[]> bitacora = new ArrayList<>();
        try (Connection c = conexiones.abrir()) {
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("UPDATE lotes SET NombreLote = ?, Ciclo = ?, "
                        + "idCiclo = ?, Superficie = ?, idProgNut = ?, idEstacionClimatica = ?, FechaCosechaObjetivo = ?, "
                        + "RendimientoObjetivo = ?, CicloObjetivoDias = ?, FertilidadSuelo = ?, "
                        + "FechaInduccionObjetivo = ?, CicloInduccionDias = ?, Latitud = ?, Longitud = ?, "
                        + "idProtocolo = ? WHERE idLote = ?")) {
                    ps.setString(1, l.nombre());
                    ps.setString(2, l.ciclo());
                    ps.setInt(3, l.idCiclo());
                    ps.setFloat(4, (float) l.superficie());
                    ps.setInt(5, l.idProgNut());
                    enteroONulo(ps, 6, l.idEstacion());
                    fechaONula(ps, 7, l.cosechaObjetivo());
                    decimalONulo(ps, 8, l.rendimientoObjetivo());
                    enteroONulo(ps, 9, l.cicloObjetivoDias());
                    textoONulo(ps, 10, l.fertilidadSuelo(), false);
                    fechaONula(ps, 11, l.induccionObjetivo());
                    enteroONulo(ps, 12, l.cicloInduccionDias());
                    decimalONulo(ps, 13, l.latitud());
                    decimalONulo(ps, 14, l.longitud());
                    enteroONulo(ps, 15, cero(l.idProtocolo()));
                    ps.setInt(16, l.id());
                    ps.executeUpdate();
                }
                bitacora.add(new Object[]{"lotes", "UPDATE", l.id()});
                if (sistema != null) {
                    guardarSistema(c, l.id(), sistema);
                }
                if (implicita != null) {
                    bitacora.add(guardarImplicita(c, l.id(), implicita));
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
        anotar(bitacora);
    }

    @Override
    public void cambiarEstado(int idLote, boolean activo) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(activo
                ? "UPDATE lotes SET StatusActivo = 1, FechaCierre = NULL WHERE idLote = ?"
                : "UPDATE lotes SET StatusActivo = 0, FechaCierre = ? WHERE idLote = ?")) {
            if (activo) {
                ps.setInt(1, idLote);
            } else {
                ps.setDate(1, Date.valueOf(LocalDate.now()));
                ps.setInt(2, idLote);
            }
            ps.executeUpdate();
        }
        cambios.registrar("lotes", "UPDATE", idLote);
    }

    @Override
    public Borrado.Lote borrarLote(int idLote) throws SQLException {
        List<Object[]> bitacora = new ArrayList<>();
        Borrado.Lote r;
        try (Connection c = conexiones.abrir()) {
            // Las melgas reales bloquean; la implícita (granos) se borra con el lote, salvo que tenga producción.
            if (existe(c, "SELECT 1 FROM melgas WHERE idLote = ? AND Implicita = 0 LIMIT 1", idLote)) {
                return Borrado.Lote.EN_USO_MELGAS;
            }
            Integer impl = null;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT idMelga FROM melgas WHERE idLote = ? AND Implicita = 1 LIMIT 1")) {
                ps.setInt(1, idLote);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        impl = rs.getInt(1);
                    }
                }
            }
            if (impl != null && (existe(c, "actividadmelgas", "idMelga", impl) || existe(c, "cosechadetalle", "idMelga", impl)
                    || existe(c, "bio_monitoreo_crecimiento_cabecera", "id_melga", impl))) {
                return Borrado.Lote.EN_USO_MELGAS;
            }
            if (existe(c, "croquis", "idlote", idLote)) {
                return Borrado.Lote.EN_USO_CROQUIS;
            }
            if (existe(c, "ordentecnica", "IdLote", idLote)) {
                return Borrado.Lote.EN_USO_ORDEN_TECNICA;
            }
            if (existe(c, "gasto_distribuido_lote_detalle", "idLote", idLote)) {
                return Borrado.Lote.EN_USO_GASTO_DISTRIBUIDO;
            }
            if (existe(c, "sobrantecampo", "idLote", idLote)) {
                return Borrado.Lote.EN_USO_SOBRANTE_CAMPO;
            }
            if (existe(c, "salidaalmacen", "idLote", idLote)) {
                return Borrado.Lote.EN_USO_SALIDA_ALMACEN;
            }
            if (existe(c, "bio_analisis_suelo", "idLote", idLote)) {
                return Borrado.Lote.EN_USO_ANALISIS_SUELO;
            }
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                if (impl != null) {
                    try (PreparedStatement ps = c.prepareStatement("DELETE FROM melgas WHERE idMelga = ?")) {
                        ps.setInt(1, impl);
                        ps.executeUpdate();
                    }
                    bitacora.add(new Object[]{"melgas", "DELETE", impl});
                }
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM lotes WHERE idLote = ?")) {
                    ps.setInt(1, idLote);
                    r = ps.executeUpdate() == 1 ? Borrado.Lote.OK : Borrado.Lote.ERROR;
                }
                if (r == Borrado.Lote.OK) {
                    bitacora.add(new Object[]{"lotes", "DELETE", idLote});
                }
                c.commit();
            } catch (SQLException e) {
                c.rollback();
                throw e;
            } finally {
                c.setAutoCommit(auto);
            }
        }
        anotar(bitacora);
        return r;
    }

    @Override
    public MelgaImplicita melgaImplicita(int idLote) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT m.idMelga, m.Superficie, m.NoPlantas, m.fechaSiembra, m.idVariedad, v.Nombre FROM melgas m "
                + "LEFT JOIN variedades v ON m.idVariedad = v.idVariedad "
                + "WHERE m.idLote = ? AND m.Implicita = 1 AND m.Status = 1 LIMIT 1")) {
            ps.setInt(1, idLote);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new MelgaImplicita(rs.getInt(1), rs.getFloat(2), rs.getInt(3),
                        fecha(rs.getDate(4)), rs.getInt(5), rs.getString(6)) : null;
            }
        }
    }

    @Override
    public void guardarMelgaImplicita(int idLote, MelgaImplicita m) throws SQLException {
        Object[] anot;
        try (Connection c = conexiones.abrir()) {
            anot = guardarImplicita(c, idLote, m);
        }
        anotar(List.<Object[]>of(anot));
    }

    private Object[] guardarImplicita(Connection c, int idLote, MelgaImplicita m) throws SQLException {
        Integer existente = null;
        try (PreparedStatement q = c.prepareStatement(
                "SELECT idMelga FROM melgas WHERE idLote = ? AND Implicita = 1 AND Status = 1 LIMIT 1")) {
            q.setInt(1, idLote);
            try (ResultSet rs = q.executeQuery()) {
                if (rs.next()) {
                    existente = rs.getInt(1);
                }
            }
        }
        if (existente == null) {
            return new Object[]{"melgas", "INSERT",
                insertarImplicita(c, idLote, m.superficie(), m.fechaSiembra(), m.noPlantas(), m.idVariedad())};
        }
        try (PreparedStatement u = c.prepareStatement(
                "UPDATE melgas SET Superficie = ?, NoPlantas = ?, fechaSiembra = ?, idVariedad = ? WHERE idMelga = ?")) {
            u.setFloat(1, (float) m.superficie());
            u.setInt(2, m.noPlantas());
            u.setDate(3, Date.valueOf(m.fechaSiembra()));
            enteroONulo(u, 4, m.idVariedad() == 0 ? null : m.idVariedad());
            u.setInt(5, existente);
            u.executeUpdate();
        }
        return new Object[]{"melgas", "UPDATE", existente};
    }

    /** La melga implícita: sin tipo de planta, identificación fija «(LOTE)», oculta en la lista de melgas. */
    private static int insertarImplicita(Connection c, int idLote, double superficie, LocalDate siembra, int plantas,
            int idVariedad) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO melgas (idMelga, Identificacion, idLote, "
                + "idTipoPlanta, idVariedad, Superficie, NoPlantas, fechaSiembra, cosechada, distribuible, Status, "
                + "Implicita) VALUES (null, '(LOTE)', ?, NULL, ?, ?, ?, ?, 0, 0, 1, 1)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idLote);
            enteroONulo(ps, 2, idVariedad == 0 ? null : idVariedad);
            ps.setFloat(3, (float) superficie);
            ps.setInt(4, plantas);
            ps.setDate(5, Date.valueOf(siembra));
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                return k.next() ? k.getInt(1) : 0;
            }
        }
    }

    @Override
    public SistemaCultivo sistemaCultivo(int idLote) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT * FROM lote_sistema_cultivo WHERE idLote = ?")) {
            ps.setInt(1, idLote);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return SistemaCultivo.vacio();
                }
                return new SistemaCultivo(rs.getString("sistema_riego"), entero(rs, "fertirriego"),
                        entero(rs, "encamado"), entero(rs, "hileras_por_cama"), entero(rs, "ancho_cama_cm"),
                        entero(rs, "dist_entre_camas_cm"), entero(rs, "dist_entre_hileras_cm"),
                        entero(rs, "dist_entre_plantas_cm"), rs.getString("sistema_siembra"),
                        rs.getString("orientacion"), entero(rs, "acolchado_plastico"), rs.getString("color_acolchado"),
                        entero(rs, "cobertura_plastica"), entero(rs, "mallasombra"));
            }
        }
    }

    @Override
    public void guardarSistemaCultivo(int idLote, SistemaCultivo sc) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            guardarSistema(c, idLote, sc);
        }
    }

    private static void guardarSistema(Connection c, int idLote, SistemaCultivo sc) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO lote_sistema_cultivo (idLote, sistema_riego, "
                + "fertirriego, encamado, hileras_por_cama, ancho_cama_cm, dist_entre_camas_cm, dist_entre_hileras_cm, "
                + "dist_entre_plantas_cm, sistema_siembra, orientacion, acolchado_plastico, color_acolchado, "
                + "cobertura_plastica, mallasombra) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) AS nuevo "
                + "ON DUPLICATE KEY UPDATE sistema_riego = nuevo.sistema_riego, fertirriego = nuevo.fertirriego, "
                + "encamado = nuevo.encamado, hileras_por_cama = nuevo.hileras_por_cama, "
                + "ancho_cama_cm = nuevo.ancho_cama_cm, dist_entre_camas_cm = nuevo.dist_entre_camas_cm, "
                + "dist_entre_hileras_cm = nuevo.dist_entre_hileras_cm, "
                + "dist_entre_plantas_cm = nuevo.dist_entre_plantas_cm, sistema_siembra = nuevo.sistema_siembra, "
                + "orientacion = nuevo.orientacion, acolchado_plastico = nuevo.acolchado_plastico, "
                + "color_acolchado = nuevo.color_acolchado, cobertura_plastica = nuevo.cobertura_plastica, "
                + "mallasombra = nuevo.mallasombra")) {
            ps.setInt(1, idLote);
            textoONulo(ps, 2, sc.sistemaRiego(), true);
            enteroONulo(ps, 3, sc.fertirriego());
            enteroONulo(ps, 4, sc.encamado());
            enteroONulo(ps, 5, sc.hilerasPorCama());
            enteroONulo(ps, 6, sc.anchoCamaCm());
            enteroONulo(ps, 7, sc.distEntreCamasCm());
            enteroONulo(ps, 8, sc.distEntreHilerasCm());
            enteroONulo(ps, 9, sc.distEntrePlantasCm());
            textoONulo(ps, 10, sc.sistemaSiembra(), true);
            textoONulo(ps, 11, sc.orientacion(), true);
            enteroONulo(ps, 12, sc.acolchadoPlastico());
            textoONulo(ps, 13, sc.colorAcolchado(), true);
            enteroONulo(ps, 14, sc.coberturaPlastica());
            enteroONulo(ps, 15, sc.mallasombra());
            ps.executeUpdate();
        }
    }

    // =========================================================================== melgas

    @Override
    public List<Melga> melgas(int idLote) throws SQLException {
        List<Melga> l = new ArrayList<>();
        // LEFT JOIN a tipoplanta: es opcional desde V103 (cultivos sin tipo de planta).
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT melgas.idMelga, melgas.Identificacion, melgas.idLote, tipoplanta.idTipoPlanta, NombreHijuelo, "
                + "variedades.idVariedad, variedades.Nombre, melgas.Superficie, melgas.NoPlantas, melgas.fechaSiembra, "
                + "melgas.cosechada, melgas.distribuible, melgas.FechaCosechaObjetivo, melgas.FechaInduccionObjetivo, "
                + "melgas.OrigenIdLote, melgas.OrigenExterno, lo.NombreLote "
                + "FROM melgas INNER JOIN lotes ON melgas.idLote = lotes.idLote "
                + "LEFT JOIN tipoplanta ON melgas.idTipoPlanta = tipoplanta.idTipoPlanta "
                + "INNER JOIN variedades ON melgas.idVariedad = variedades.idVariedad "
                + "LEFT JOIN lotes lo ON melgas.OrigenIdLote = lo.idLote "
                + "WHERE melgas.idLote = ? AND melgas.Status = 1 AND melgas.Implicita = 0 ORDER BY melgas.Identificacion")) {
            ps.setInt(1, idLote);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String hijuelo = rs.getString(5);
                    l.add(new Melga(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getInt(4),
                            hijuelo == null ? "" : hijuelo, rs.getInt(6), rs.getString(7), rs.getFloat(8),
                            rs.getInt(9), fecha(rs.getDate(10)), rs.getByte(11) == 1, rs.getByte(12) == 1,
                            fecha(rs.getDate(13)), fecha(rs.getDate(14)), entero(rs, 15), rs.getString(16),
                            rs.getString(17)));
                }
            }
        }
        return l;
    }

    @Override
    public int insertarMelga(Melga m) throws SQLException {
        int id;
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("INSERT INTO melgas "
                + "(idMelga, Identificacion, idLote, idTipoPlanta, idVariedad, Superficie, NoPlantas, fechaSiembra, "
                + "cosechada, distribuible, FechaCosechaObjetivo, FechaInduccionObjetivo, OrigenIdLote, OrigenExterno, "
                + "Status) VALUES (null, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, m.identificacion());
            ps.setInt(2, m.idLote());
            datosMelga(ps, 3, m);
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    return 0;
                }
                id = k.getInt(1);
            }
        }
        cambios.registrar("melgas", "INSERT", id);
        return id;
    }

    @Override
    public void actualizarMelga(Melga m) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement("UPDATE melgas SET "
                + "Identificacion = ?, idTipoPlanta = ?, idVariedad = ?, Superficie = ?, NoPlantas = ?, fechaSiembra = ?, "
                + "cosechada = ?, distribuible = ?, FechaCosechaObjetivo = ?, FechaInduccionObjetivo = ?, "
                + "OrigenIdLote = ?, OrigenExterno = ? WHERE idMelga = ?")) {
            ps.setString(1, m.identificacion());
            datosMelga(ps, 2, m);
            ps.setInt(13, m.id());
            ps.executeUpdate();
        }
        cambios.registrar("melgas", "UPDATE", m.id());
    }

    /** Desde {@code i}: tipo de planta (0 → NULL), variedad, superficie, plantas, siembra, cosechada, distribuible,
     *  objetivos, origen. */
    private static void datosMelga(PreparedStatement ps, int i, Melga m) throws SQLException {
        enteroONulo(ps, i, m.idTipoPlanta() == 0 ? null : m.idTipoPlanta());
        ps.setInt(i + 1, m.idVariedad());
        ps.setFloat(i + 2, (float) m.superficie());
        ps.setInt(i + 3, m.noPlantas());
        ps.setDate(i + 4, Date.valueOf(m.fechaSiembra()));
        ps.setByte(i + 5, (byte) (m.cosechada() ? 1 : 0));
        ps.setByte(i + 6, (byte) (m.distribuible() ? 1 : 0));
        fechaONula(ps, i + 7, m.cosechaObjetivo());
        fechaONula(ps, i + 8, m.induccionObjetivo());
        enteroONulo(ps, i + 9, m.origenIdLote());
        textoONulo(ps, i + 10, m.origenExterno(), true);
    }

    @Override
    public Borrado.Melga borrarMelga(int idMelga) throws SQLException {
        Borrado.Melga r;
        try (Connection c = conexiones.abrir()) {
            if (existe(c, "actividadmelgas", "idMelga", idMelga)) {
                return Borrado.Melga.EN_USO_ACTIVIDADES;
            }
            if (existe(c, "cosechadetalle", "idMelga", idMelga)) {
                return Borrado.Melga.EN_USO_COSECHA;
            }
            if (existe(c, "bio_monitoreo_crecimiento_cabecera", "id_melga", idMelga)) {
                return Borrado.Melga.EN_USO_CRECIMIENTO;
            }
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM melgas WHERE idMelga = ?")) {
                ps.setInt(1, idMelga);
                r = ps.executeUpdate() == 1 ? Borrado.Melga.OK : Borrado.Melga.ERROR;
            }
        }
        if (r == Borrado.Melga.OK) {
            cambios.registrar("melgas", "DELETE", idMelga);
        }
        return r;
    }

    // =========================================================================== croquis

    @Override
    public boolean tieneCroquis(int idLote) throws SQLException {
        return existe("SELECT 1 FROM croquis WHERE idlote = ? LIMIT 1", idLote);
    }

    @Override
    public Croquis croquis(int idLote) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT nombrearchivo, datos_pdf FROM croquis WHERE idlote = ?")) {
            ps.setInt(1, idLote);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new Croquis(rs.getString(1), rs.getBytes(2)) : null;
            }
        }
    }

    @Override
    public void guardarCroquis(int idLote, String nombreArchivo, byte[] pdf) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            try (PreparedStatement ps = c.prepareStatement("DELETE FROM croquis WHERE idlote = ?")) {
                ps.setInt(1, idLote);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO croquis (idlote, nombrearchivo, datos_pdf) VALUES (?, ?, ?)")) {
                ps.setInt(1, idLote);
                ps.setString(2, nombreArchivo);
                ps.setBytes(3, pdf);
                ps.executeUpdate();
            }
        }
    }

    @Override
    public boolean borrarCroquis(int idLote) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "DELETE FROM croquis WHERE idlote = ?")) {
            ps.setInt(1, idLote);
            return ps.executeUpdate() > 0;
        }
    }

    // =========================================================================== vencimientos de renta

    @Override
    public List<VencimientoRenta> vencimientosRenta(int idPredio) throws SQLException {
        List<VencimientoRenta> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "SELECT idRentaPredios, idPredio, Vencimiento FROM rentapredios WHERE idPredio = ? "
                + "ORDER BY Vencimiento, idRentaPredios")) {
            ps.setInt(1, idPredio);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    l.add(new VencimientoRenta(rs.getInt(1), rs.getInt(2), fecha(rs.getDate(3))));
                }
            }
        }
        return l;
    }

    @Override
    public int insertarVencimientoRenta(int idPredio, LocalDate fecha) throws SQLException {
        int id;
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO rentapredios (idPredio, Vencimiento) VALUES (?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, idPredio);
            ps.setDate(2, Date.valueOf(fecha));
            ps.executeUpdate();
            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) {
                    throw new SQLException("No se obtuvo el id del vencimiento");
                }
                id = k.getInt(1);
            }
        }
        cambios.registrar("rentapredios", "INSERT", id);
        return id;
    }

    @Override
    public void actualizarVencimientoRenta(int id, LocalDate fecha) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "UPDATE rentapredios SET Vencimiento = ? WHERE idRentaPredios = ?")) {
            ps.setDate(1, Date.valueOf(fecha));
            ps.setInt(2, id);
            if (ps.executeUpdate() != 1) {
                throw new SQLException("No se encontró el vencimiento " + id);
            }
        }
        cambios.registrar("rentapredios", "UPDATE", id);
    }

    @Override
    public boolean borrarVencimientoRenta(int id) throws SQLException {
        boolean ok;
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(
                "DELETE FROM rentapredios WHERE idRentaPredios = ?")) {
            ps.setInt(1, id);
            ok = ps.executeUpdate() == 1;
        }
        if (ok) {
            cambios.registrar("rentapredios", "DELETE", id);
        }
        return ok;
    }

    // =========================================================================== auxiliares

    private void anotar(List<Object[]> bitacora) {
        for (Object[] b : bitacora) {
            cambios.registrar((String) b[0], (String) b[1], b[2]);
        }
    }

    private boolean existe(String sql, int p) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            return existe(c, sql, p);
        }
    }

    private static boolean existe(Connection c, String sql, int p) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, p);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** ¿Hay registros de {@code tabla} con {@code columna} = valor? El error dice qué revisión falló. */
    private static boolean existe(Connection c, String tabla, String columna, int valor) throws SQLException {
        try {
            return existe(c, "SELECT 1 FROM " + tabla + " WHERE " + columna + " = ? LIMIT 1", valor);
        } catch (SQLException e) {
            throw new SQLException("Error al verificar " + tabla + "." + columna + ": " + e.getMessage(), e);
        }
    }

    private int entero(String sql, int p) throws SQLException {
        try (Connection c = conexiones.abrir(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, p);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    int v = rs.getInt(1);
                    return rs.wasNull() ? 0 : v;
                }
            }
        }
        return 0;
    }

    private static Integer cero(Integer v) {
        return v == null || v == 0 ? null : v;
    }

    private static LocalDate fecha(Date d) {
        return d == null ? null : d.toLocalDate();
    }

    private static Integer entero(ResultSet rs, int col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    private static Integer entero(ResultSet rs, String col) throws SQLException {
        int v = rs.getInt(col);
        return rs.wasNull() ? null : v;
    }

    private static Double decimal(ResultSet rs, int col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }

    private static void enteroONulo(PreparedStatement ps, int i, Integer v) throws SQLException {
        if (v == null) {
            ps.setNull(i, Types.INTEGER);
        } else {
            ps.setInt(i, v);
        }
    }

    private static void decimalONulo(PreparedStatement ps, int i, Double v) throws SQLException {
        if (v == null) {
            ps.setNull(i, Types.DECIMAL);
        } else {
            ps.setDouble(i, v);
        }
    }

    private static void fechaONula(PreparedStatement ps, int i, LocalDate v) throws SQLException {
        if (v == null) {
            ps.setNull(i, Types.DATE);
        } else {
            ps.setDate(i, Date.valueOf(v));
        }
    }

    /** @param recortar quitar espacios a los lados (como el original en origen y sistema de cultivo) */
    private static void textoONulo(PreparedStatement ps, int i, String v, boolean recortar) throws SQLException {
        if (v == null || v.isBlank()) {
            ps.setNull(i, Types.VARCHAR);
        } else {
            ps.setString(i, recortar ? v.trim() : v);
        }
    }
}
