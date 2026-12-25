package mx.sicra.core.salud;

import mx.sicra.core.geo.Distancia;
import mx.sicra.core.lotes.ReglasLotes;
import mx.sicra.core.salud.Hallazgo.Destino;
import mx.sicra.core.salud.Hallazgo.Severidad;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Revisor de "salud de datos": busca datos incompletos o contradictorios que alteran el pronóstico,
 * los cálculos de nutrición, los reportes o la IA, antes de que pasen desapercibidos (como la
 * longitud de una estación en el hemisferio equivocado, que llevó el pronóstico a Myanmar).
 *
 * <p>Solo LEE. Cada revisión es independiente: si una falla (p. ej. tabla de una versión anterior),
 * se reporta como hallazgo informativo y las demás siguen. Multicultivo: nada asume piña; lo que es
 * propio de la inducción floral se gatea por {@code cat_grupo_cultivo.UsaInduccionFloral}.
 *
 * <p>Umbrales y criterios en {@link ReglasSalud}. Se usa a través de {@link SaludDatosServicio}.
 */
final class MotorSalud {

    private static final double UMBRAL_KM = ReglasSalud.UMBRAL_KM;

    private static final String CLIMA = "Clima y georreferencia";
    private static final String LOTES = "Lotes y melgas";
    private static final String INSUMOS = "Insumos";
    private static final String APLIC = "Aplicaciones";
    private static final String CAMPO = "Capturas de campo";
    private static final String GASTOS = "Gastos distribuibles";
    private static final String ALMACEN = "Almacén";

    private final Connection con;
    private final int idEmpresa;
    private final List<Hallazgo> hallazgos = new ArrayList<>();

    // Datos base, cargados una vez y compartidos por varias revisiones.
    private final Map<Integer, Lote> lotes = new LinkedHashMap<>();
    private final Map<Integer, Estacion> estaciones = new LinkedHashMap<>();
    private final List<Melga> melgas = new ArrayList<>();

    private MotorSalud(Connection con, int idEmpresa) {
        this.con = con;
        this.idEmpresa = idEmpresa;
    }

    /** Corre todas las revisiones para la empresa activa. Ordenado: críticos primero, luego área. */
    static List<Hallazgo> revisar(Connection con, int idEmpresa) {
        MotorSalud m = new MotorSalud(con, idEmpresa);
        m.correr("Datos de lotes y estaciones", m::cargarBase);
        m.correr("Distancia estación–lote", m::estacionLejosDeLotes);
        m.correr("Lote alejado de los demás", m::loteAlejadoDelResto);
        m.correr("Lotes sin estación", m::lotesSinEstacion);
        m.correr("Estaciones sin coordenadas", m::estacionesSinCoordenadas);
        m.correr("Antigüedad del pronóstico", m::pronosticoViejo);
        m.correr("Lotes sin coordenadas", m::lotesSinCoordenadas);
        m.correr("Superficie lote vs melgas", m::superficieLoteVsMelgas);
        m.correr("Melgas incompletas", m::melgasIncompletas);
        m.correr("Densidad atípica", m::densidadAtipica);
        m.correr("Fechas incoherentes", m::fechasIncoherentes);
        m.correr("Lotes sin cultivo/programa/protocolo", m::lotesIncompletos);
        m.correr("Lotes cerrados con melgas activas", m::loteCerradoConMelgas);
        m.correr("Aplicaciones en programas sin lote activo", m::aplicacionesSinLoteActivo);
        m.correr("Aplicaciones sin melgas destino", m::aplicacionesSinDestino);
        m.correr("Nutrición antes de la siembra", m::nutricionAntesDeSiembra);
        m.correr("Capturas de campo incompletas", m::capturasDeCampoIncompletas);
        m.correr("Insumos sin precio", m::insumosSinPrecio);
        m.correr("Fertilizantes sin composición", m::fertilizantesSinComposicion);
        m.correr("Agroquímicos sin ingrediente activo", m::agroquimicosSinIngrediente);
        m.correr("Líquidos sin densidad", m::liquidosSinDensidad);
        m.correr("Precios repetidos en la misma fecha", m::preciosRepetidosMismaFecha);
        m.correr("Gastos distribuibles sin repartir", m::gastosSinRepartir);
        m.correr("Devoluciones a proveedor sin entrada", m::devolucionesSinEntrada);
        m.correr("Sobrantes de campo sin salida o excedidos", m::sobrantesSinSalida);
        m.hallazgos.sort(Comparator.comparing(Hallazgo::severidad)
                .thenComparing(Hallazgo::area).thenComparing(Hallazgo::registro));
        return m.hallazgos;
    }

    private interface Revision { void correr() throws SQLException; }

    private void correr(String nombre, Revision r) {
        try {
            r.correr();
        } catch (Exception e) {
            hallazgos.add(new Hallazgo(Severidad.INFO, "Sistema", "ERR", nombre,
                    "No se pudo ejecutar esta revisión: " + e.getMessage(), Destino.NINGUNO));
        }
    }

    // =============================================================================================
    // Datos base
    // =============================================================================================

    private static final class Lote {
        int id, idPredio, idEstacion, idCultivo, idProgNut, idProtocolo;
        String nombre, cultivo;
        boolean activo, induccion, subdivide;
        double superficie, densidadPrograma;
        Double lat, lon;
        Date induccionObj, cosechaObj;
    }

    private static final class Estacion {
        int id; String nombre; Double lat, lon; boolean predeterminada;
    }

    private static final class Melga {
        int id, idLote, noPlantas; String ident; double superficie;
        Date siembra, induccionObj, cosechaObj; boolean cosechada, implicita, distribuible;
    }

    private void cargarBase() throws SQLException {
        String sqlLotes = "SELECT l.idLote, l.idPredio, l.NombreLote, l.StatusActivo, l.Superficie, l.Latitud, "
                + "l.Longitud, l.idEstacionClimatica, l.idCultivo, l.idProgNut, l.idProtocolo, "
                + "l.FechaInduccionObjetivo, l.FechaCosechaObjetivo, c.Nombre AS cultivo, "
                + "g.UsaInduccionFloral, g.SeSubdivideEnMelgas, pn.Densidad AS densProg "
                + "FROM lotes l JOIN predios p ON p.idPredio = l.idPredio "
                + "LEFT JOIN cat_cultivo c ON c.idCultivo = l.idCultivo "
                + "LEFT JOIN cat_grupo_cultivo g ON g.idGrupoCultivo = c.idGrupoCultivo "
                + "LEFT JOIN prognut pn ON pn.idProgNut = l.idProgNut "
                + "WHERE p.idEmpresa = ?";
        try (PreparedStatement ps = con.prepareStatement(sqlLotes)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Lote l = new Lote();
                    l.id = rs.getInt("idLote");
                    l.idPredio = rs.getInt("idPredio");
                    l.nombre = rs.getString("NombreLote");
                    l.activo = rs.getInt("StatusActivo") == 1;
                    l.superficie = rs.getDouble("Superficie");
                    l.lat = dbl(rs, "Latitud");
                    l.lon = dbl(rs, "Longitud");
                    l.idEstacion = rs.getInt("idEstacionClimatica");
                    l.idCultivo = rs.getInt("idCultivo");
                    l.idProgNut = rs.getInt("idProgNut");
                    l.idProtocolo = rs.getInt("idProtocolo");
                    l.induccionObj = rs.getDate("FechaInduccionObjetivo");
                    l.cosechaObj = rs.getDate("FechaCosechaObjetivo");
                    l.cultivo = rs.getString("cultivo");
                    l.induccion = rs.getInt("UsaInduccionFloral") == 1;
                    l.subdivide = rs.getInt("SeSubdivideEnMelgas") == 1;
                    l.densidadPrograma = rs.getDouble("densProg");
                    lotes.put(l.id, l);
                }
            }
        }
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT idEstacionClimatica, NombreEstacion, latitud, longitud, predeterminada FROM estaciones_climaticas");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Estacion e = new Estacion();
                e.id = rs.getInt(1);
                e.nombre = rs.getString(2);
                e.lat = dbl(rs, "latitud");
                e.lon = dbl(rs, "longitud");
                e.predeterminada = rs.getInt(5) == 1;
                estaciones.put(e.id, e);
            }
        }
        String sqlMelgas = "SELECT m.idMelga, m.idLote, m.Identificacion, m.Superficie, m.NoPlantas, m.fechaSiembra, "
                + "m.FechaInduccionObjetivo, m.FechaCosechaObjetivo, m.cosechada, m.Implicita, m.distribuible "
                + "FROM melgas m JOIN lotes l ON l.idLote = m.idLote JOIN predios p ON p.idPredio = l.idPredio "
                + "WHERE p.idEmpresa = ?";
        try (PreparedStatement ps = con.prepareStatement(sqlMelgas)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Melga m = new Melga();
                    m.id = rs.getInt("idMelga");
                    m.idLote = rs.getInt("idLote");
                    m.ident = rs.getString("Identificacion");
                    m.superficie = rs.getDouble("Superficie");
                    m.noPlantas = rs.getInt("NoPlantas");
                    m.siembra = rs.getDate("fechaSiembra");
                    m.induccionObj = rs.getDate("FechaInduccionObjetivo");
                    m.cosechaObj = rs.getDate("FechaCosechaObjetivo");
                    m.cosechada = rs.getInt("cosechada") == 1;
                    m.implicita = rs.getInt("Implicita") == 1;
                    // Melga "a distribuir": marcador para repartir gastos, no superficie plantada real.
                    m.distribuible = rs.getInt("distribuible") == 1;
                    melgas.add(m);
                }
            }
        }
    }

    // =============================================================================================
    // Clima y georreferencia
    // =============================================================================================

    /** G1: estación lejos de sus lotes. Si está lejos de TODOS, el error es de la estación. */
    private void estacionLejosDeLotes() {
        Map<Integer, List<Lote>> porEstacion = new LinkedHashMap<>();
        for (Lote l : lotes.values()) {
            if (l.activo && l.idEstacion > 0 && l.lat != null && l.lon != null) {
                porEstacion.computeIfAbsent(l.idEstacion, k -> new ArrayList<>()).add(l);
            }
        }
        for (Map.Entry<Integer, List<Lote>> e : porEstacion.entrySet()) {
            Estacion est = estaciones.get(e.getKey());
            if (est == null || est.lat == null || est.lon == null) continue; // lo cubre G4
            List<Lote> lejos = new ArrayList<>();
            double maxKm = 0;
            for (Lote l : e.getValue()) {
                double km = km(est.lat, est.lon, l.lat, l.lon);
                if (km > UMBRAL_KM) { lejos.add(l); maxKm = Math.max(maxKm, km); }
            }
            if (lejos.isEmpty()) continue;
            if (lejos.size() == e.getValue().size()) {
                hallazgos.add(new Hallazgo(Severidad.CRITICO, CLIMA, "G1", estTxt(est),
                        "Está a " + fmtKm(maxKm) + " de sus lotes (" + nombres(lejos) + "); el umbral es "
                        + fmtKm(UMBRAL_KM) + ". Revise latitud, longitud y hemisferio: el pronóstico de "
                        + "esos lotes viene de este punto.", Destino.ESTACION).estacion(est.id));
            } else {
                for (Lote l : lejos) {
                    hallazgos.add(new Hallazgo(Severidad.CRITICO, CLIMA, "G1", "Lote " + l.nombre,
                            "Está a " + fmtKm(km(est.lat, est.lon, l.lat, l.lon)) + " de su estación "
                            + est.nombre + " (umbral " + fmtKm(UMBRAL_KM) + "). Revise las coordenadas "
                            + "del lote o asígnele una estación más cercana.", Destino.LOTE).lote(l.idPredio, l.id));
                }
            }
        }
    }

    /** G2: lote muy lejos del centro (mediana) de los lotes de la empresa: dígito o hemisferio mal. */
    private void loteAlejadoDelResto() {
        List<Lote> con = new ArrayList<>();
        for (Lote l : lotes.values()) if (l.lat != null && l.lon != null) con.add(l);
        if (con.size() < 3) return;
        double latM = ReglasSalud.mediana(con.stream().mapToDouble(l -> l.lat).toArray());
        double lonM = ReglasSalud.mediana(con.stream().mapToDouble(l -> l.lon).toArray());
        for (Lote l : con) {
            if (!l.activo) continue;
            double km = km(latM, lonM, l.lat, l.lon);
            if (km > UMBRAL_KM) {
                hallazgos.add(new Hallazgo(Severidad.AVISO, CLIMA, "G2", "Lote " + l.nombre,
                        "Sus coordenadas quedan a " + fmtKm(km) + " del resto de los lotes de la empresa. "
                        + "Si el lote sí está lejos, ignore este aviso; si no, revise un dígito o el hemisferio.",
                        Destino.LOTE).lote(l.idPredio, l.id));
            }
        }
    }

    /** G3: lote activo sin estación, habiendo estaciones con coordenadas. */
    private void lotesSinEstacion() {
        boolean hayEstacion = estaciones.values().stream().anyMatch(e -> e.lat != null && e.lon != null);
        if (!hayEstacion) return;
        for (Lote l : lotes.values()) {
            if (l.activo && l.idEstacion <= 0) {
                hallazgos.add(new Hallazgo(Severidad.AVISO, CLIMA, "G3", "Lote " + l.nombre,
                        "No tiene estación climática asignada: queda fuera del pronóstico y de las alertas de clima.",
                        Destino.LOTE).lote(l.idPredio, l.id));
            }
        }
    }

    /** G4: estación predeterminada o usada por lotes activos, sin coordenadas. */
    private void estacionesSinCoordenadas() {
        java.util.Set<Integer> usadas = new java.util.HashSet<>();
        for (Lote l : lotes.values()) if (l.activo && l.idEstacion > 0) usadas.add(l.idEstacion);
        for (Estacion e : estaciones.values()) {
            if ((e.predeterminada || usadas.contains(e.id)) && (e.lat == null || e.lon == null)) {
                // Predeterminada sin coordenadas deja al Dashboard sin pronóstico (crítico); una usada solo
                // por algunos lotes (p. ej. la histórica sintética) los deja fuera del pronóstico (aviso).
                hallazgos.add(new Hallazgo(e.predeterminada ? Severidad.CRITICO : Severidad.AVISO, CLIMA, "G4", estTxt(e),
                        "No tiene coordenadas y " + (e.predeterminada ? "es la predeterminada" : "la usan lotes activos")
                        + ": no se le puede descargar pronóstico.", Destino.ESTACION).estacion(e.id));
            }
        }
    }

    /** G5: pronóstico guardado con más de N días (solo si el monitoreo de clima está encendido). */
    private void pronosticoViejo() throws SQLException {
        // Mismo interruptor que Configuración → Clima (configuracion_sistema) y la misma tabla del pronóstico.
        boolean monitoreo;
        try (PreparedStatement ps = con.prepareStatement(
                "SELECT parametro_value FROM configuracion_sistema WHERE parametro_key = 'clima_monitoreo_habilitado'");
             ResultSet rs = ps.executeQuery()) {
            monitoreo = rs.next() && "1".equals(rs.getString(1));
        } catch (SQLException e) {
            return;
        }
        if (!monitoreo) return;
        LocalDate ultima = null;
        try (PreparedStatement ps = con.prepareStatement("SELECT MAX(DATE(fecha_consulta)) FROM clima_pronostico_cache");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next() && rs.getDate(1) != null) ultima = rs.getDate(1).toLocalDate();
        }
        if (ReglasSalud.pronosticoViejo(ultima, LocalDate.now())) {
            hallazgos.add(new Hallazgo(Severidad.AVISO, CLIMA, "G5", "Pronóstico del clima",
                    (ultima == null ? "No hay pronóstico guardado" : "El último pronóstico es del "
                    + ultima.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                    + ": las alertas trabajan con datos viejos. Actualícelo en Configuración → Clima.",
                    Destino.NINGUNO));
        }
    }

    /** G6: lote activo sin coordenadas. */
    private void lotesSinCoordenadas() {
        for (Lote l : lotes.values()) {
            if (l.activo && (l.lat == null || l.lon == null)) {
                hallazgos.add(new Hallazgo(Severidad.INFO, CLIMA, "G6", "Lote " + l.nombre,
                        "No tiene coordenadas: no se puede verificar la distancia a su estación.",
                        Destino.LOTE).lote(l.idPredio, l.id));
            }
        }
    }

    // =============================================================================================
    // Lotes y melgas
    // =============================================================================================

    /**
     * L1: superficie del lote vs suma de sus melgas (solo cultivos que se subdividen en melgas; sin las
     * melgas "a distribuir"). Melgas que suman MÁS que el lote es imposible → crítico. Que sumen MENOS es
     * lo normal cuando el lote se captura en superficie bruta (caminos, cabeceras) o aún no se termina de
     * plantar → solo informativo.
     */
    private void superficieLoteVsMelgas() {
        Map<Integer, Double> suma = new HashMap<>();
        for (Melga m : melgas) if (!m.implicita && !m.distribuible) suma.merge(m.idLote, m.superficie, Double::sum);
        for (Lote l : lotes.values()) {
            if (!l.activo || !l.subdivide || !suma.containsKey(l.id) || l.superficie <= 0) continue;
            double s = suma.get(l.id);
            double dif = (s - l.superficie) / l.superficie;
            Severidad sev = ReglasSalud.superficie(s, l.superficie);
            if (sev == Severidad.CRITICO) {
                hallazgos.add(new Hallazgo(Severidad.CRITICO, LOTES, "L1", "Lote " + l.nombre,
                        String.format(Locale.US, "Sus melgas suman %.2f ha, más que la superficie del lote (%.2f ha; "
                        + "%.1f %% de exceso, tolerancia %.0f %%). Afecta dosis por hectárea, costos y rendimiento.",
                        s, l.superficie, 100 * dif, 100 * ReglasSalud.TOLERANCIA_SUPERFICIE),
                        Destino.LOTE).lote(l.idPredio, l.id));
            } else if (sev == Severidad.INFO) {
                hallazgos.add(new Hallazgo(Severidad.INFO, LOTES, "L1", "Lote " + l.nombre,
                        String.format(Locale.US, "Las melgas cubren %.2f de %.2f ha (%.0f %%); quedan %.2f ha sin melga. "
                        + "Normal si el lote está en superficie bruta (caminos, cabeceras) o falta plantar.",
                        s, l.superficie, 100 * s / l.superficie, l.superficie - s),
                        Destino.LOTE).lote(l.idPredio, l.id));
            }
        }
    }

    /** L2: melga en curso sin fecha de siembra o sin plantas. */
    private void melgasIncompletas() {
        for (Melga m : melgas) {
            Lote l = lotes.get(m.idLote);
            if (l == null || !l.activo || m.cosechada || m.implicita || m.distribuible) continue;
            if (m.siembra == null) {
                hallazgos.add(new Hallazgo(Severidad.AVISO, LOTES, "L2", melgaTxt(l, m),
                        "No tiene fecha de siembra: no se puede calcular su edad ni su etapa.",
                        Destino.MELGA).melga(l.idPredio, l.id, m.id).variante("siembra"));
            }
            if (l.subdivide && m.noPlantas <= 0) {
                hallazgos.add(new Hallazgo(Severidad.AVISO, LOTES, "L2", melgaTxt(l, m),
                        "No tiene número de plantas: la densidad y el rendimiento quedan en cero.",
                        Destino.MELGA).melga(l.idPredio, l.id, m.id).variante("plantas"));
            }
        }
    }

    /**
     * L3: densidad atípica. Referencia: la mediana real del mismo cultivo en la empresa (al menos 4
     * melgas); si no hay suficientes, la densidad del programa del lote. Se prefiere la mediana porque
     * la densidad del programa suele ser un valor genérico. Nada asume piña. Crítico si es el doble o
     * la mitad de la referencia (casi seguro error de captura); informativo si solo sale de ±35 %.
     */
    private void densidadAtipica() {
        Map<Integer, List<Double>> porCultivo = new HashMap<>();
        for (Melga m : melgas) {
            Lote l = lotes.get(m.idLote);
            if (l == null || !l.activo || m.cosechada || m.implicita || m.distribuible
                    || m.superficie <= 0 || m.noPlantas <= 0) continue;
            porCultivo.computeIfAbsent(l.idCultivo, k -> new ArrayList<>()).add(ReglasLotes.densidad(m.noPlantas, m.superficie));
        }
        Map<Integer, Double> medianas = new HashMap<>();
        for (Map.Entry<Integer, List<Double>> e : porCultivo.entrySet()) {
            if (e.getValue().size() >= ReglasSalud.MIN_MELGAS_MEDIANA) {
                medianas.put(e.getKey(), ReglasSalud.mediana(e.getValue().stream().mapToDouble(Double::doubleValue).toArray()));
            }
        }
        for (Melga m : melgas) {
            Lote l = lotes.get(m.idLote);
            if (l == null || !l.activo || m.cosechada || m.implicita || m.distribuible
                    || m.superficie <= 0 || m.noPlantas <= 0) continue;
            double d = ReglasLotes.densidad(m.noPlantas, m.superficie);
            double ref;
            String origen;
            if (medianas.containsKey(l.idCultivo)) {
                ref = medianas.get(l.idCultivo);
                origen = "la mediana de " + (l.cultivo == null ? "su cultivo" : l.cultivo) + " en la empresa";
            } else if (l.densidadPrograma > 0) {
                ref = l.densidadPrograma; origen = "la del programa del lote";
            } else {
                continue;
            }
            Severidad sev = ReglasSalud.densidad(d, ref);
            if (sev != null) {
                hallazgos.add(new Hallazgo(sev, LOTES, "L3", melgaTxt(l, m),
                        String.format(Locale.US, "Densidad de %,.0f plantas/ha contra %,.0f de referencia (%s). "
                        + "Revise el número de plantas o la superficie de la melga.", d, ref, origen),
                        Destino.MELGA).melga(l.idPredio, l.id, m.id));
            }
        }
    }

    /** L4: fechas que no cuadran. Inducción solo en cultivos que la manejan. */
    private void fechasIncoherentes() {
        for (Melga m : melgas) {
            Lote l = lotes.get(m.idLote);
            if (l == null || !l.activo || m.cosechada) continue;
            if (l.induccion && m.siembra != null && m.induccionObj != null && m.induccionObj.before(m.siembra)) {
                hallazgos.add(new Hallazgo(Severidad.CRITICO, LOTES, "L4", melgaTxt(l, m),
                        "La inducción objetivo (" + fmt(m.induccionObj) + ") es anterior a la siembra ("
                        + fmt(m.siembra) + ").", Destino.MELGA).melga(l.idPredio, l.id, m.id).variante("induccion-siembra"));
            }
            if (l.induccion && m.induccionObj != null && m.cosechaObj != null && m.cosechaObj.before(m.induccionObj)) {
                hallazgos.add(new Hallazgo(Severidad.CRITICO, LOTES, "L4", melgaTxt(l, m),
                        "La cosecha objetivo (" + fmt(m.cosechaObj) + ") es anterior a la inducción objetivo ("
                        + fmt(m.induccionObj) + ").", Destino.MELGA).melga(l.idPredio, l.id, m.id).variante("cosecha-induccion"));
            }
            if (m.siembra != null && m.cosechaObj != null && m.cosechaObj.before(m.siembra)) {
                hallazgos.add(new Hallazgo(Severidad.CRITICO, LOTES, "L4", melgaTxt(l, m),
                        "La cosecha objetivo (" + fmt(m.cosechaObj) + ") es anterior a la siembra ("
                        + fmt(m.siembra) + ").", Destino.MELGA).melga(l.idPredio, l.id, m.id).variante("cosecha-siembra"));
            }
        }
        for (Lote l : lotes.values()) {
            if (l.activo && l.induccion && l.induccionObj != null && l.cosechaObj != null
                    && l.cosechaObj.before(l.induccionObj)) {
                hallazgos.add(new Hallazgo(Severidad.CRITICO, LOTES, "L4", "Lote " + l.nombre,
                        "La cosecha objetivo (" + fmt(l.cosechaObj) + ") es anterior a la inducción objetivo ("
                        + fmt(l.induccionObj) + ").", Destino.LOTE).lote(l.idPredio, l.id));
            }
        }
    }

    /** L5: lote activo sin cultivo (crítico), sin programa nutricional (aviso) o sin protocolo (info). */
    private void lotesIncompletos() {
        for (Lote l : lotes.values()) {
            if (!l.activo) continue;
            if (l.idCultivo <= 0) {
                hallazgos.add(new Hallazgo(Severidad.CRITICO, LOTES, "L5", "Lote " + l.nombre,
                        "No tiene cultivo: los cálculos por cultivo (demanda, referencias, etapas) no lo consideran.",
                        Destino.LOTE).lote(l.idPredio, l.id).variante("cultivo"));
            }
            if (l.idProgNut <= 0) {
                hallazgos.add(new Hallazgo(Severidad.AVISO, LOTES, "L5", "Lote " + l.nombre,
                        "No tiene programa nutricional asignado.", Destino.LOTE).lote(l.idPredio, l.id).variante("programa"));
            }
            if (l.idProtocolo <= 0) {
                hallazgos.add(new Hallazgo(Severidad.INFO, LOTES, "L5", "Lote " + l.nombre,
                        "No tiene plantilla de protocolo: el Flujo de Efectivo y el seguimiento usan el del escenario.",
                        Destino.LOTE).lote(l.idPredio, l.id).variante("protocolo"));
            }
        }
    }

    /** L6: lote cerrado con melgas sin marcar como cosechadas. */
    private void loteCerradoConMelgas() {
        Map<Integer, Integer> abiertas = new HashMap<>();
        for (Melga m : melgas) if (!m.cosechada && !m.implicita && !m.distribuible) abiertas.merge(m.idLote, 1, Integer::sum);
        for (Lote l : lotes.values()) {
            Integer n = abiertas.get(l.id);
            if (!l.activo && n != null) {
                hallazgos.add(new Hallazgo(Severidad.INFO, LOTES, "L6", "Lote " + l.nombre,
                        "Está cerrado pero tiene " + n + " melga(s) sin marcar como cosechadas: aparecen en "
                        + "seguimiento y alertas como si siguieran en campo.", Destino.LOTE).lote(l.idPredio, l.id));
            }
        }
    }

    // =============================================================================================
    // Gastos distribuibles
    // =============================================================================================

    /**
     * D1: gasto con renglones capturados y ningún reparto a lotes (núcleo {@code ActividadesServicio}, la misma lista y
     * total que la pantalla). Con importe: CRÍTICO (ese costo no llega a ningún lote); en cero: captura sin terminar.
     */
    private void gastosSinRepartir() throws SQLException {
        java.text.DecimalFormat dos = new java.text.DecimalFormat("$#,##0.00");
        for (var a : new mx.sicra.core.gastos.ActividadesServicio().actividades(idEmpresa, null, null)) {
            if (!a.sinRepartir()) continue;
            String registro = "Gasto " + (a.folio().isEmpty() ? "#" + a.id() : a.folio()) + " · " + a.concepto()
                    + " (" + (a.fecha() == null ? "sin fecha" : fmt(java.sql.Date.valueOf(a.fecha()))) + ")";
            String desc;
            Severidad sev;
            if (a.total() > 0) {
                sev = Severidad.CRITICO;
                desc = "Tiene " + dos.format(a.total()) + " capturados que no se repartieron a ningún lote: no aparecen en "
                        + "el costo de los lotes.";
            } else {
                sev = Severidad.AVISO;
                desc = "Tiene renglones con importe en cero (captura sin terminar): capture la cantidad o el costo "
                        + "real, o elimine el gasto.";
            }
            if (a.deMaquinaria()) {
                desc += " Es el costo de una orden de servicio: se corrige guardándola en Maquinaria.";
            } else if (a.total() > 0) {
                desc += " Con «Repartir de nuevo» (o al guardarlo) se reparte a los lotes de esa fecha.";
            }
            hallazgos.add(new Hallazgo(sev, GASTOS, "D1", registro, desc, Destino.GASTO).gasto(a.id()));
        }
    }

    // =============================================================================================
    // Almacén
    // =============================================================================================

    /**
     * AL1: devolución a proveedor activa sin entrada ligada (anterior a V251). Una devolución devuelve parte de UNA
     * compra; sin ella no se sabe qué se devolvió ni se pueden cuidar los topes.
     */
    private void devolucionesSinEntrada() throws SQLException {
        String sql = "SELECT d.idDevolucion, d.FechaMov, p.RazonSocial, a.Nombre FROM devolucionproveedor d "
                + "JOIN proveedor p ON p.idProveedor = d.idProveedor JOIN almacenes a ON a.idAlmacen = d.idAlmacen "
                + "WHERE d.idEmpresa = ? AND d.Estado = 1 AND d.idEntradaAlmacen IS NULL ORDER BY d.FechaMov";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hallazgos.add(new Hallazgo(Severidad.AVISO, ALMACEN, "AL1",
                            "Devolución " + rs.getInt(1) + " (" + fmt(rs.getDate(2)) + ")",
                            "La devolución a «" + rs.getString(3) + "» desde «" + rs.getString(4) + "» no está "
                            + "ligada a ninguna entrada (compra). Ábrala en Almacén → Devoluciones y elija la entrada "
                            + "de la que se devolvió, o cancélela y regístrela de nuevo.",
                            Destino.DEVOLUCION).documento(rs.getInt(1)));
                }
            }
        }
    }

    /**
     * AL2: sobrante de campo activo sin salida ligada, o que regresó más de lo que salió en su salida. Un sobrante
     * sobró de UNA salida; sin ella (o pasado de ella) no cuadra el consumo real del lote.
     */
    private void sobrantesSinSalida() throws SQLException {
        String sql = "SELECT s.idSobrante, s.FechaMov, a.Nombre, IFNULL(s.idSalidaAlmacen,0), "
                + "(SELECT COUNT(*) FROM detallesobrantecampo x WHERE x.idSobrante = s.idSobrante AND x.Estado = 1 "
                + "   AND x.Cantidad > IFNULL((SELECT SUM(d.Cantidad) FROM detallesalidas d WHERE d.idSalidaAlmacen = "
                + "   s.idSalidaAlmacen AND d.idInsumos = x.idInsumos AND d.Estado = 1),0) + 0.0001) "
                + "FROM sobrantecampo s JOIN almacenes a ON a.idAlmacen = s.idAlmacen "
                + "WHERE s.idEmpresa = ? AND s.Estado = 1 ORDER BY s.FechaMov";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String reg = "Sobrante " + rs.getInt(1) + " (" + fmt(rs.getDate(2)) + ")";
                    if (rs.getInt(4) == 0) {
                        hallazgos.add(new Hallazgo(Severidad.AVISO, ALMACEN, "AL2", reg,
                                "El sobrante que regresó a «" + rs.getString(3) + "» no está ligado a ninguna salida a "
                                + "campo: no se sabe de qué aplicación sobró. Cancélelo y regístrelo de nuevo desde su "
                                + "salida.", Destino.SOBRANTE).documento(rs.getInt(1)).variante("sin-salida"));
                    } else if (rs.getInt(5) > 0) {
                        hallazgos.add(new Hallazgo(Severidad.AVISO, ALMACEN, "AL2", reg,
                                "Regresó más de lo que salió en la salida " + rs.getInt(4) + " en " + rs.getInt(5)
                                + (rs.getInt(5) == 1 ? " insumo" : " insumos") + ". Corrija el sobrante (o la salida).",
                                Destino.SOBRANTE).documento(rs.getInt(1)).variante("excede"));
                    }
                }
            }
        }
    }

    // =============================================================================================
    // Aplicaciones
    // =============================================================================================

    /** A1: aplicación programada (hoy en adelante) en un programa que ningún lote activo usa. */
    private void aplicacionesSinLoteActivo() throws SQLException {
        String sql = "SELECT a.idAplicaciones, a.idPrograma, a.Descripcion, a.Fecha, pn.NombrePrograma "
                + "FROM aplicaciones a JOIN prognut pn ON pn.idProgNut = a.idPrograma "
                + "WHERE a.idEmpresa = ? AND a.Fecha >= CURDATE() "
                + "AND NOT EXISTS (SELECT 1 FROM lotes l WHERE l.idProgNut = a.idPrograma AND l.StatusActivo = 1) "
                + "ORDER BY a.Fecha";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hallazgos.add(new Hallazgo(Severidad.AVISO, APLIC, "A1",
                            "Aplicación " + rs.getInt(1) + " (" + fmt(rs.getDate(4)) + ")",
                            "Está programada en «" + rs.getString(5) + "», que no tiene ningún lote activo: "
                            + "no se va a realizar o el programa no está asignado al lote.",
                            Destino.APLICACION).aplicacion(rs.getInt(2), rs.getInt(1)));
                }
            }
        }
    }

    /** A2: aplicación del último año sin destino definido (o "algunas melgas" sin melgas). */
    private void aplicacionesSinDestino() throws SQLException {
        String sql = "SELECT a.idAplicaciones, a.idPrograma, a.Fecha, a.DestinoModo FROM aplicaciones a "
                + "WHERE a.idEmpresa = ? AND a.Fecha >= DATE_SUB(CURDATE(), INTERVAL 365 DAY) "
                + "AND (a.DestinoModo = 'SIN_DEFINIR' OR (a.DestinoModo = 'ALGUNAS_MELGAS' AND NOT EXISTS "
                + "(SELECT 1 FROM aplicacion_destino_melga d WHERE d.idAplicaciones = a.idAplicaciones))) "
                + "ORDER BY a.Fecha";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    boolean sinDefinir = "SIN_DEFINIR".equals(rs.getString(4));
                    hallazgos.add(new Hallazgo(Severidad.AVISO, APLIC, "A2",
                            "Aplicación " + rs.getInt(1) + " (" + fmt(rs.getDate(3)) + ")",
                            sinDefinir ? "No tiene definido a qué melgas va: los reportes por melga no la cuentan."
                                       : "Va a «algunas melgas» pero no tiene ninguna elegida.",
                            Destino.APLICACION).aplicacion(rs.getInt(2), rs.getInt(1)));
                }
            }
        }
    }

    // =============================================================================================
    // Capturas de campo
    // =============================================================================================

    /**
     * C1: actividad de NUTRICIÓN registrada con fecha anterior a la siembra (decisión del usuario 21-dic-2026:
     * provocar su revisión para corregir la captura). La regla de «aplicación nutricional» (V247) no la cuenta,
     * así que el 101, el 113 y la alerta la ignoran; casi siempre es una fecha mal capturada (de la actividad o
     * de la siembra) o una actividad registrada en la melga equivocada. Mismo criterio que V247: actividad de
     * la categoría de inversión NUTRIENTES con un insumo que aporta, salvo aplicación sin objetivo nutrimental.
     * El encamado (fertilización de fondo) no entra: es antes de la siembra por definición. En la melga «a
     * distribuir» se compara contra la primera siembra de las melgas reales del lote (nadie sembrado aún).
     * Aviso en lotes activos; informativo en lotes cerrados (afecta sus reportes históricos).
     */
    /**
     * C2-C8 (decisión del usuario 22-dic-2026, migraciones de Eventos y Aplicación Múltiple): capturas de campo incompletas o raras que la
     * captura nueva ya no permite (un solo Guardar con las reglas de {@code mx.sicra.core.eventos.EventosServicio}).
     * Se señalan para corregirlas en Eventos; no se cambia nada automáticamente. Aviso en lotes activos;
     * informativo en lotes cerrados.
     */
    private void capturasDeCampoIncompletas() throws SQLException {
        String vacia = "NOT EXISTS (SELECT 1 FROM manoobraactividad x WHERE x.idActividadMelga = am.idActividadMelga) "
                + "AND NOT EXISTS (SELECT 1 FROM insumosactividad x WHERE x.idActividadMelga = am.idActividadMelga) "
                + "AND NOT EXISTS (SELECT 1 FROM aplicacionesactividades x WHERE x.idActividadMelga = am.idActividadMelga)";
        capturaCampo("C2", "''", vacia,
                "no tiene mano de obra, insumos ni aplicaciones: complétela o elimínela.");
        capturaCampo("C3", "(SELECT GROUP_CONCAT(pe.Nombre ORDER BY pe.Nombre SEPARATOR ', ') FROM manoobraactividad x "
                + "JOIN personal pe ON pe.idEmpleado = x.idEmpleado WHERE x.idActividadMelga = am.idActividadMelga "
                + "AND IFNULL(x.UnidadesRealizadas, 0) <= 0)", null,
                "tiene mano de obra con unidades en 0 (%s): no suma su costo. Capture las unidades reales o quite a "
                + "la persona.");
        capturaCampo("C4", "(SELECT GROUP_CONCAT(i.Nombre ORDER BY i.Nombre SEPARATOR ', ') FROM insumosactividad x "
                + "JOIN insumos i ON i.idInsumos = x.idInsumos WHERE x.idActividadMelga = am.idActividadMelga "
                + "AND IFNULL(x.IdAplicacion, 0) = 0 AND IFNULL(x.Cantidad, 0) <= 0)", null,
                "tiene insumos con cantidad 0 (%s): no suman costo ni aporte. Capture la cantidad o quítelos.");
        capturaCampo("C5", "(SELECT GROUP_CONCAT(DISTINCT pe.Nombre ORDER BY pe.Nombre SEPARATOR ', ') "
                + "FROM manoobraactividad x JOIN personal pe ON pe.idEmpleado = x.idEmpleado "
                + "WHERE x.idActividadMelga = am.idActividadMelga AND EXISTS (SELECT 1 FROM manoobraactividad y "
                + "WHERE y.idActividadMelga = x.idActividadMelga AND y.idEmpleado = x.idEmpleado "
                + "AND y.idInsumos = x.idInsumos AND y.idManoObraActividad <> x.idManoObraActividad))", null,
                "tiene a %s más de una vez con el mismo salario (no se permite). Si es el mismo trabajo repetido, "
                + "quite el sobrante (hoy su costo se cuenta de más); si fueron trabajos distintos, déjelo en un "
                + "renglón con las unidades sumadas, o cambie el salario del que corresponda (p. ej. remolque / "
                + "camión).");
        capturaCampo("C6", "(SELECT GROUP_CONCAT(ap.Descripcion SEPARATOR ', ') FROM aplicacionesactividades x "
                + "JOIN aplicaciones ap ON ap.idAplicaciones = x.idAplicaciones "
                + "WHERE x.idActividadMelga = am.idActividadMelga AND NOT EXISTS (SELECT 1 FROM insumosactividad i "
                + "WHERE i.idActividadMelga = x.idActividadMelga AND i.IdAplicacion = x.idAplicaciones))", null,
                "tiene la aplicación «%s» sin sus insumos: no aporta nutrientes ni costo de insumos. Quítela y "
                + "vuelva a agregarla.");
        capturaCampo("C7", "''", "am.FechaActividad > CURDATE()",
                "tiene fecha posterior a hoy: corrija la fecha (se registra lo que ya se hizo en campo).");
        // C8 (decisión del usuario 22-dic-2026, migración de Aplicación Múltiple): la DISTRIBUIBLE va SOLA. Si la
        // misma boleta repartió la actividad entre la DISTRIBUIBLE y melgas reales del lote, esas melgas reciben su
        // parte directa y además la de la DISTRIBUIBLE (que se reparte a todo el lote por plantas).
        capturaCampo("C8", "(SELECT GROUP_CONCAT(DISTINCT r.Identificacion ORDER BY r.Identificacion SEPARATOR ', ') "
                + "FROM actividadmelgas o JOIN melgas r ON r.idMelga = o.idMelga WHERE r.idLote = m.idLote "
                + "AND IFNULL(r.distribuible, 0) = 0 AND o.Boleta = am.Boleta AND o.idActividades = am.idActividades "
                + "AND DATE(o.FechaActividad) = DATE(am.FechaActividad))",
                "IFNULL(m.distribuible, 0) = 1 AND IFNULL(am.Boleta, 0) > 0 AND EXISTS (SELECT 1 FROM actividadmelgas o "
                + "JOIN melgas r ON r.idMelga = o.idMelga WHERE r.idLote = m.idLote AND IFNULL(r.distribuible, 0) = 0 "
                + "AND o.Boleta = am.Boleta AND o.idActividades = am.idActividades "
                + "AND DATE(o.FechaActividad) = DATE(am.FechaActividad))",
                "se repartió en la misma boleta entre la DISTRIBUIBLE y las melgas %s: la DISTRIBUIBLE ya se reparte a "
                + "todo el lote, así que esas melgas reciben su parte dos veces. Deje la actividad solo en la "
                + "DISTRIBUIBLE o solo en las melgas reales.");
    }

    /**
     * Una regla de captura de campo. {@code detalle}: expresión SQL por actividad (null = no aplica); {@code condicion}:
     * filtro extra (null = la actividad aplica si {@code detalle} no es null). {@code texto} lleva %s para el detalle.
     */
    private void capturaCampo(String codigo, String detalle, String condicion, String texto) throws SQLException {
        String sql = "SELECT * FROM (SELECT am.idActividadMelga, m.idMelga, m.Identificacion, l.idLote, l.idPredio, "
                + "l.NombreLote, l.StatusActivo, DATE(am.FechaActividad) AS fAct, a.NombreActividad, "
                + "IFNULL(am.Boleta, 0) AS Boleta, " + detalle + " AS det "
                + "FROM actividadmelgas am JOIN melgas m ON m.idMelga = am.idMelga "
                + "JOIN lotes l ON l.idLote = m.idLote JOIN predios p ON p.idPredio = l.idPredio "
                + "JOIN actividades a ON a.idActividades = am.idActividades "
                + "WHERE p.idEmpresa = ?" + (condicion == null ? "" : " AND " + condicion) + ") t "
                + (condicion == null ? "WHERE t.det IS NOT NULL " : "")
                + "ORDER BY t.StatusActivo DESC, t.NombreLote, t.Identificacion, t.fAct";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    boolean activo = rs.getInt("StatusActivo") == 1;
                    Date fAct = rs.getDate("fAct");
                    int boleta = rs.getInt("Boleta");
                    String registro = "Lote " + rs.getString("NombreLote") + " · Melga " + rs.getString("Identificacion")
                            + " (" + fmt(fAct) + ")";
                    String desc = "«" + rs.getString("NombreActividad") + "» del " + fmt(fAct)
                            + (boleta > 0 ? " (boleta " + boleta + ") " : " ")
                            + String.format(texto, rs.getString("det")) + (activo ? "" : " Lote cerrado.");
                    hallazgos.add(new Hallazgo(activo ? Severidad.AVISO : Severidad.INFO, CAMPO, codigo, registro, desc,
                            Destino.ACTIVIDAD).actividad(rs.getInt("idPredio"), rs.getInt("idLote"),
                            rs.getInt("idMelga"), rs.getInt("idActividadMelga")));
                }
            }
        }
    }

    private void nutricionAntesDeSiembra() throws SQLException {
        String sql = "SELECT * FROM (SELECT am.idActividadMelga, m.idMelga, m.Identificacion, m.distribuible, "
                + "l.idLote, l.idPredio, l.NombreLote, l.StatusActivo, DATE(am.FechaActividad) AS fAct, a.NombreActividad, "
                + "CASE WHEN m.distribuible = 1 THEN (SELECT MIN(r.fechaSiembra) FROM melgas r "
                + "  WHERE r.idLote = m.idLote AND r.distribuible = 0) ELSE m.fechaSiembra END AS siembraRef "
                + "FROM actividadmelgas am "
                + "JOIN melgas m ON m.idMelga = am.idMelga "
                + "JOIN lotes l ON l.idLote = m.idLote "
                + "JOIN predios p ON p.idPredio = l.idPredio "
                + "JOIN actividades a ON a.idActividades = am.idActividades "
                + "JOIN catinversion ci ON ci.idCatInversion = a.idCatInversion "
                + "WHERE p.idEmpresa = ? AND ci.NombreCat = 'NUTRIENTES' "
                + "AND EXISTS (SELECT 1 FROM insumosactividad ia JOIN nutrientes n ON n.idInsumos = ia.idInsumos "
                + "  LEFT JOIN aplicaciones ap ON ap.idAplicaciones = ia.IdAplicacion "
                + "  WHERE ia.idActividadMelga = am.idActividadMelga AND IFNULL(ap.objetivo_nutrimental, 1) <> 0)"
                + ") t WHERE t.siembraRef IS NOT NULL AND t.fAct < t.siembraRef "
                + "ORDER BY t.StatusActivo DESC, t.NombreLote, t.Identificacion, t.fAct";
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    boolean activo = rs.getInt("StatusActivo") == 1;
                    boolean distribuible = rs.getInt("distribuible") == 1;
                    Date fAct = rs.getDate("fAct"), siembra = rs.getDate("siembraRef");
                    long dias = java.time.temporal.ChronoUnit.DAYS.between(fAct.toLocalDate(), siembra.toLocalDate());
                    String registro = "Lote " + rs.getString("NombreLote") + " · Melga " + rs.getString("Identificacion")
                            + " (" + fmt(fAct) + ")";
                    String desc = "«" + rs.getString("NombreActividad") + "» del " + fmt(fAct) + " está " + dias
                            + (dias == 1 ? " día" : " días") + " antes de la "
                            + (distribuible ? "primera siembra del lote (" : "siembra de la melga (") + fmt(siembra)
                            + "): no cuenta como nutrición después de la siembra (101, 113, alerta). Revise la fecha "
                            + "de la actividad, la melga en que se registró o la fecha de siembra."
                            + (activo ? "" : " Lote cerrado.");
                    hallazgos.add(new Hallazgo(activo ? Severidad.AVISO : Severidad.INFO, CAMPO, "C1", registro, desc,
                            Destino.ACTIVIDAD).actividad(rs.getInt("idPredio"), rs.getInt("idLote"),
                            rs.getInt("idMelga"), rs.getInt("idActividadMelga")));
                }
            }
        }
    }

    // =============================================================================================
    // Insumos (catálogo común; se revisan los usados por la empresa en el último año)
    // =============================================================================================

    private static final String USADOS_EMPRESA =
            "SELECT DISTINCT ad.idInsumos FROM aplicaciones_detalles ad "
            + "JOIN aplicaciones a ON a.idAplicaciones = ad.idAplicaciones "
            + "WHERE a.idEmpresa = ? AND a.Fecha >= DATE_SUB(CURDATE(), INTERVAL 365 DAY)";

    /** I1: insumo usado sin ningún precio registrado. */
    private void insumosSinPrecio() throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre FROM insumos i WHERE i.Status = 1 "
                + "AND i.idInsumos IN (" + USADOS_EMPRESA + ") "
                + "AND NOT EXISTS (SELECT 1 FROM precioinsumos p WHERE p.idInsumos = i.idInsumos AND p.precio > 0) "
                + "ORDER BY i.Nombre";
        porInsumo(sql, Severidad.AVISO, "I1", Destino.PRECIO,
                "Se usó en aplicaciones del último año pero no tiene precio: su costo cuenta como cero.");
    }

    /** I2: fertilizante (NUTRIENTE) usado sin composición nutrimental. */
    private void fertilizantesSinComposicion() throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre FROM insumos i "
                + "LEFT JOIN nutrientes n ON n.idInsumos = i.idInsumos "
                + "WHERE i.Status = 1 AND i.Categoria = 'NUTRIENTE' AND i.idInsumos IN (" + USADOS_EMPRESA + ") "
                + "AND COALESCE(n.N,0)+COALESCE(n.P,0)+COALESCE(n.K,0)+COALESCE(n.Ca,0)+COALESCE(n.Mg,0)"
                + "+COALESCE(n.S,0)+COALESCE(n.Zn,0)+COALESCE(n.B,0)+COALESCE(n.Fe,0)+COALESCE(n.Cu,0)"
                + "+COALESCE(n.Mn,0)+COALESCE(n.Mo,0)+COALESCE(n.Si,0)+COALESCE(n.Humicos,0)"
                + "+COALESCE(n.Fulvicos,0) = 0 ORDER BY i.Nombre";
        porInsumo(sql, Severidad.CRITICO, "I2", Destino.INSUMO,
                "Es fertilizante y se usó en el último año, pero no tiene composición: no aporta nada al balance nutrimental.");
    }

    /** I3: agroquímico usado sin ingrediente activo (inocuidad, intervalos de seguridad). */
    private void agroquimicosSinIngrediente() throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre FROM insumos i WHERE i.Status = 1 "
                + "AND i.Categoria IN ('FUNGICIDA','INSECTICIDA','HERBICIDA','NEMATICIDA','RODENTICIDA') "
                + "AND i.idInsumos IN (" + USADOS_EMPRESA + ") "
                + "AND NOT EXISTS (SELECT 1 FROM insumo_ingrediente_activo x WHERE x.idInsumos = i.idInsumos) "
                + "ORDER BY i.Nombre";
        porInsumo(sql, Severidad.INFO, "I3", Destino.INSUMO,
                "Es agroquímico y se usó en el último año, pero no tiene ingrediente activo registrado.");
    }

    /** I4: nutriente/bioestimulante líquido sin densidad (necesaria para convertir litros a kilos en el balance). */
    private void liquidosSinDensidad() throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre FROM insumos i WHERE i.Status = 1 "
                + "AND i.estado_fisico = 'LIQUIDO' AND COALESCE(i.Densidad, 0) <= 0 "
                + "AND i.Categoria IN ('NUTRIENTE','BIOESTIMULANTE VEGETAL','ENRAIZADOR','MEJORADOR DE SUELOS','ENMIENDA') "
                + "AND i.idInsumos IN (" + USADOS_EMPRESA + ") ORDER BY i.Nombre";
        porInsumo(sql, Severidad.AVISO, "I4", Destino.INSUMO,
                "Es líquido y no tiene densidad: no se puede convertir de litros a kilos en balances y mezclas.");
    }

    /**
     * I5: dos o más precios del mismo insumo con la misma fecha. No se sabe cuál vale: los costos toman el último
     * registrado, pero consultas anteriores sumaban la dosis una vez por cada precio (costo de aplicación hasta 3×).
     * Crítico si son DISTINTOS en la fecha más reciente del insumo (el costo de hoy puede estar mal); aviso si son
     * iguales (registro duplicado) o de una fecha anterior. Catálogo común: todos los insumos, no solo los de la
     * empresa.
     */
    private void preciosRepetidosMismaFecha() throws SQLException {
        String sql = "SELECT i.idInsumos, i.Nombre, p.fecha, COUNT(*), "
                + "GROUP_CONCAT(p.precio ORDER BY p.idPrecioInsumos SEPARATOR '|'), "
                + "p.fecha = (SELECT MAX(y.fecha) FROM precioinsumos y WHERE y.idInsumos = p.idInsumos) "
                + "FROM precioinsumos p JOIN insumos i ON i.idInsumos = p.idInsumos "
                + "GROUP BY i.idInsumos, i.Nombre, p.fecha HAVING COUNT(*) > 1 ORDER BY i.Nombre, p.fecha";
        java.text.NumberFormat dinero = java.text.NumberFormat.getCurrencyInstance(java.util.Locale.forLanguageTag("es-MX"));
        dinero.setMinimumFractionDigits(2);
        dinero.setMaximumFractionDigits(2);
        try (PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                List<String> precios = new ArrayList<>();
                for (String x : rs.getString(5).split("\\|")) {
                    try { precios.add(dinero.format(Double.parseDouble(x))); } catch (NumberFormatException e) { precios.add(x); }
                }
                boolean ultima = rs.getInt(6) == 1;
                String lista = ReglasSalud.listaY(precios);
                boolean iguales = precios.stream().distinct().count() == 1;
                String texto = "Tiene " + rs.getInt(4) + " precios el " + fmt(rs.getDate(3)) + ": " + lista + ". ";
                if (iguales) {
                    texto += "Son el mismo precio capturado más de una vez: borre los sobrantes.";
                } else if (ultima) {
                    texto += "Es su precio más reciente y no se sabe cuál es el correcto: los costos toman el último "
                            + "registrado. Deje solo el correcto.";
                } else {
                    texto += "Deje solo el correcto para que los reportes de ese periodo no lo cuenten doble.";
                }
                // Distintos en la fecha más reciente = el costo de hoy puede estar mal: crítico.
                hallazgos.add(new Hallazgo(ReglasSalud.preciosRepetidos(iguales, ultima), INSUMOS, "I5",
                        rs.getString(2), texto, Destino.PRECIO).insumo(rs.getInt(1), rs.getString(2))
                        .variante(String.valueOf(rs.getDate(3))));
            }
        }
    }

    private void porInsumo(String sql, Severidad sev, String regla, Destino destino, String texto) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, idEmpresa);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hallazgos.add(new Hallazgo(sev, INSUMOS, regla, rs.getString(2), texto, destino)
                            .insumo(rs.getInt(1), rs.getString(2)));
                }
            }
        }
    }

    // =============================================================================================
    // Utilidades
    // =============================================================================================

    private static Double dbl(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }

    private static double km(double lat1, double lon1, double lat2, double lon2) {
        return Distancia.km(lat1, lon1, lat2, lon2);
    }

    private static String fmtKm(double km) { return String.format(Locale.US, "%,.0f km", km); }

    private static String fmt(java.util.Date d) {
        return d == null ? "—" : new java.text.SimpleDateFormat("dd/MM/yyyy").format(d);
    }

    private static String estTxt(Estacion e) {
        return e.nombre != null && e.nombre.toLowerCase(Locale.ROOT).startsWith("estación") ? e.nombre : "Estación " + e.nombre;
    }

    private static String melgaTxt(Lote l, Melga m) { return "Lote " + l.nombre + " · melga " + m.ident; }

    private static String nombres(List<Lote> ls) {
        List<String> v = new ArrayList<>();
        for (Lote l : ls) v.add(l.nombre);
        return ReglasSalud.primeros(v);
    }
}
