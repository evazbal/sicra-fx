package mx.sicra.core.biobalance.suelo;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Análisis de suelo (tabla {@code bio_analisis_suelo}). Fuente única para la pantalla JavaFX, la Swing de respaldo y
 * el reporte PDF. Reglas: lote y fecha obligatorios, fecha no futura, ningún valor negativo ni fuera de lo que cabe
 * en su columna (pH 0-14); los derivados se recalculan aquí al guardar; el ciclo del análisis es el del lote; no se
 * elimina un análisis que usa un seguimiento nutricional o un protocolo. Cada cambio se audita.
 */
public class SueloServicio {

    public static final String TABLA = "bio_analisis_suelo";

    /** Clases texturales del triángulo USDA (combo de la pantalla). */
    public static final List<String> TEXTURAS = List.of("Arena", "Arena franca", "Franco arenoso", "Franco",
            "Franco limoso", "Limo", "Franco arcillo arenoso", "Franco arcilloso", "Franco arcillo limoso",
            "Arcillo arenoso", "Arcillo limoso", "Arcilloso");

    /** Un renglón de la lista. */
    public record Resumen(int id, LocalDate fecha, int idLote, String lote, String ciclo, String cultivo, double ph,
            double pBray, double mo, String textura) {
    }

    /** Un lote (en su ciclo) donde se puede registrar un análisis. */
    public record LoteCiclo(int idLote, int idCiclo, String lote, String ciclo, String cultivo) {

        public String etiqueta() {
            return lote + " (" + ciclo + ")";
        }

        @Override
        public String toString() {
            return etiqueta();
        }
    }

    private final ProveedorConexion conexiones;
    private final RegistroCambios cambios;

    public SueloServicio(RegistroCambios cambios) {
        this(ProveedorConexion.POOL, cambios);
    }

    public SueloServicio(ProveedorConexion conexiones, RegistroCambios cambios) {
        this.conexiones = conexiones;
        this.cambios = cambios == null ? RegistroCambios.NINGUNO : cambios;
    }

    /** Los análisis de la empresa (0 = todos), del más reciente al más antiguo. */
    public List<Resumen> listar(int idEmpresa) throws SQLException {
        String sql = "SELECT s.id, s.fecha, s.idLote, IFNULL(l.NombreLote,''), IFNULL(c.NombreCiclo,''), "
                + "IFNULL(cc.Nombre,''), IFNULL(s.ph,0), IFNULL(s.p_bray,0), IFNULL(s.mo,0), IFNULL(s.clase_textural,'') "
                + "FROM bio_analisis_suelo s LEFT JOIN lotes l ON l.idLote = s.idLote "
                + "LEFT JOIN predios p ON p.idPredio = l.idPredio LEFT JOIN ciclos c ON c.idCiclos = l.idCiclo "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = l.idCultivo "
                + (idEmpresa > 0 ? "WHERE p.idEmpresa = ? " : "") + "ORDER BY s.fecha DESC, s.id DESC";
        List<Resumen> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(sql)) {
            if (idEmpresa > 0) {
                p.setInt(1, idEmpresa);
            }
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    Date f = rs.getDate(2);
                    l.add(new Resumen(rs.getInt(1), f == null ? null : f.toLocalDate(), rs.getInt(3), rs.getString(4),
                            rs.getString(5), rs.getString(6), rs.getDouble(7), rs.getDouble(8), rs.getDouble(9),
                            rs.getString(10)));
                }
            }
        }
        return l;
    }

    /** Lotes (con su ciclo) de la empresa, por lote y ciclo. */
    public List<LoteCiclo> lotes(int idEmpresa) throws SQLException {
        List<LoteCiclo> l = new ArrayList<>();
        try (Connection c = conexiones.abrir(); PreparedStatement p = c.prepareStatement(
                "SELECT l.idLote, l.idCiclo, l.NombreLote, c.NombreCiclo, IFNULL(cc.Nombre,'') FROM lotes l "
                + "JOIN predios p ON p.idPredio = l.idPredio JOIN ciclos c ON c.idCiclos = l.idCiclo "
                + "LEFT JOIN cat_cultivo cc ON cc.idCultivo = l.idCultivo "
                + "WHERE p.idEmpresa = ? ORDER BY l.NombreLote, c.NombreCiclo")) {
            p.setInt(1, idEmpresa);
            try (ResultSet rs = p.executeQuery()) {
                while (rs.next()) {
                    l.add(new LoteCiclo(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4), rs.getString(5)));
                }
            }
        }
        return l;
    }

    /** El análisis completo, o null si ya no existe. */
    public AnalisisSuelo leer(int id) throws SQLException {
        try (Connection c = conexiones.abrir();
                PreparedStatement p = c.prepareStatement("SELECT * FROM bio_analisis_suelo WHERE id = ?")) {
            p.setInt(1, id);
            try (ResultSet rs = p.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                Map<CampoSuelo, Double> v = new EnumMap<>(CampoSuelo.class);
                for (CampoSuelo cs : CampoSuelo.values()) {
                    v.put(cs, rs.getDouble(cs.columna()));
                }
                Date f = rs.getDate("fecha");
                return new AnalisisSuelo(rs.getInt("id"), rs.getInt("idLote"), rs.getInt("id_ciclo"),
                        f == null ? null : f.toLocalDate(), rs.getString("clase_textural"),
                        rs.getString("observaciones"), v);
            }
        }
    }

    /**
     * Revisa el análisis antes de guardarlo (sin tocar la base): lote, fecha, valores capturados y derivados.
     *
     * @throws ErrorNegocio con el primer problema, explicado para el usuario
     */
    public static void validar(AnalisisSuelo a, LocalDate hoy) {
        if (a.idLote() <= 0) {
            throw new ErrorNegocio("Elija el lote al que corresponde el análisis.");
        }
        if (a.fecha() == null) {
            throw new ErrorNegocio("Capture la fecha del análisis.");
        }
        if (a.fecha().isAfter(hoy)) {
            throw new ErrorNegocio("La fecha del análisis no puede ser futura.");
        }
        if (a.claseTextural().length() > 50) {
            throw new ErrorNegocio("La clase textural admite hasta 50 caracteres.");
        }
        AnalisisSuelo d = a.conDerivados();
        for (CampoSuelo c : CampoSuelo.values()) {
            double v = d.valor(c);
            if (Double.isNaN(v) || Double.isInfinite(v)) {
                throw new ErrorNegocio(c.rotulo() + ": valor no válido.");
            }
            if (!c.derivado() && v < 0) {
                throw new ErrorNegocio(c.rotulo() + " no puede ser negativo.");
            }
            if (v > c.maximo() + 0.004) {
                if (c.derivado()) {
                    throw new ErrorNegocio(c.rotulo() + " calculada da " + String.format(Locale.US, "%,.2f", v)
                            + ", más de lo que admite (" + String.format(Locale.US, "%,.2f", c.maximo())
                            + "). Revise los cationes en meq/100g (un K o Mg casi en cero dispara las relaciones).");
                }
                throw new ErrorNegocio(c.rotulo() + " admite hasta " + String.format(Locale.US, "%,.2f", c.maximo())
                        + ".");
            }
        }
    }

    /**
     * Da de alta ({@code id} = 0) o actualiza el análisis. Recalcula los derivados y toma el ciclo del lote.
     *
     * @return el análisis guardado (con id, ciclo y derivados)
     * @throws ErrorNegocio si no pasa {@link #validar} o el lote ya no existe
     */
    public AnalisisSuelo guardar(AnalisisSuelo a) throws SQLException {
        validar(a, LocalDate.now());
        AnalisisSuelo d = a.conDerivados();
        StringBuilder cols = new StringBuilder("idLote, id_ciclo, fecha, clase_textural, observaciones");
        for (CampoSuelo c : CampoSuelo.values()) {
            cols.append(", ").append(c.columna());
        }
        try (Connection c = conexiones.abrir()) {
            int ciclo;
            try (PreparedStatement p = c.prepareStatement("SELECT idCiclo FROM lotes WHERE idLote = ?")) {
                p.setInt(1, d.idLote());
                try (ResultSet rs = p.executeQuery()) {
                    if (!rs.next()) {
                        throw new ErrorNegocio("El lote del análisis ya no existe.");
                    }
                    ciclo = rs.getInt(1);
                }
            }
            String sql;
            if (d.id() <= 0) {
                sql = "INSERT INTO bio_analisis_suelo (" + cols + ") VALUES ("
                        + "?,".repeat(CampoSuelo.values().length + 4) + "?)";
            } else {
                sql = "UPDATE bio_analisis_suelo SET " + cols.toString().replace(", ", "=?, ") + "=? WHERE id = ?";
            }
            try (PreparedStatement p = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                int i = 1;
                p.setInt(i++, d.idLote());
                p.setInt(i++, ciclo);
                p.setDate(i++, Date.valueOf(d.fecha()));
                p.setString(i++, d.claseTextural().isBlank() ? null : d.claseTextural().trim());
                p.setString(i++, d.observaciones());
                for (CampoSuelo cs : CampoSuelo.values()) {
                    p.setDouble(i++, Math.round(d.valor(cs) * 100) / 100.0);
                }
                int id = d.id();
                if (id > 0) {
                    p.setInt(i, id);
                    if (p.executeUpdate() == 0) {
                        throw new ErrorNegocio("El análisis " + id + " ya no existe (¿lo eliminó otra persona?).");
                    }
                    cambios.registrar(TABLA, "UPDATE", id);
                } else {
                    p.executeUpdate();
                    try (ResultSet rs = p.getGeneratedKeys()) {
                        rs.next();
                        id = rs.getInt(1);
                    }
                    cambios.registrar(TABLA, "INSERT", id);
                }
                return d.conIds(id, ciclo);
            }
        }
    }

    /**
     * Elimina el análisis.
     *
     * @throws ErrorNegocio si es el análisis inicial de un seguimiento nutricional o está ligado a un protocolo
     */
    public void eliminar(int id) throws SQLException {
        try (Connection c = conexiones.abrir()) {
            String uso = usadoPor(c, id);
            if (uso != null) {
                throw new ErrorNegocio("No se puede eliminar el análisis " + id + ": " + uso + ".");
            }
            try (PreparedStatement p = c.prepareStatement("DELETE FROM bio_analisis_suelo WHERE id = ?")) {
                p.setInt(1, id);
                if (p.executeUpdate() > 0) {
                    cambios.registrar(TABLA, "DELETE", id);
                }
            }
        }
    }

    /** Qué lo usa (para explicar por qué no se elimina), o null si nada. */
    static String usadoPor(Connection c, int id) throws SQLException {
        try (PreparedStatement p = c.prepareStatement("SELECT COUNT(*) FROM bio_seguimiento_nutricional "
                + "WHERE id_analisis_suelo_inicial = ?")) {
            p.setInt(1, id);
            try (ResultSet rs = p.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0) {
                    return "es el análisis inicial de " + rs.getInt(1) + (rs.getInt(1) == 1
                            ? " seguimiento nutricional" : " seguimientos nutricionales");
                }
            }
        }
        try (PreparedStatement p = c.prepareStatement("SELECT nombre FROM cat_protocolos_nutricion "
                + "WHERE id_analisis_suelo = ? LIMIT 1")) {
            p.setInt(1, id);
            try (ResultSet rs = p.executeQuery()) {
                if (rs.next()) {
                    return "está ligado al protocolo «" + rs.getString(1) + "»";
                }
            }
        }
        return null;
    }
}
