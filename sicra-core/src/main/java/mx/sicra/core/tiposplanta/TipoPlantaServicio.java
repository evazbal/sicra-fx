package mx.sicra.core.tiposplanta;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del catálogo de tipos de planta (material de siembra), acordadas el 19-dic-2026 (ver
 * PLAN_MIGRACION_JAVAFX "Diseño de Tipo de planta"). Las pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Nombre obligatorio, en MAYÚSCULAS, máx. {@value #MAX_NOMBRE}, único dentro del cultivo.</li>
 *   <li>Peso medio opcional, en gramos, mayor que 0 (hasta {@value #PESO_MAX}), con 2 decimales.</li>
 *   <li>El cultivo debe estar activo y requerir tipo de planta ({@code cat_cultivo.RequiereTipoPlanta}).</li>
 *   <li>El cultivo solo cambia, y el material solo se borra, si ninguna melga lo usa.</li>
 * </ul>
 */
public class TipoPlantaServicio {

    static final int MAX_NOMBRE = 45;
    static final double PESO_MAX = 99_999.99;

    private final TipoPlantaRepositorio repositorio;

    public TipoPlantaServicio() {
        this(new TipoPlantaDAO());
    }

    public TipoPlantaServicio(TipoPlantaRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    /** Espacios de más fuera y en MAYÚSCULAS ("  clavo   chico " → "CLAVO CHICO"). */
    public static String normalizarNombre(String nombre) {
        return nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /**
     * Valida y normaliza lo capturado (sin consultar la base): para validar en vivo en la pantalla y antes
     * de guardar.
     */
    public static DatosTipoPlanta validar(DatosTipoPlanta d) {
        String nombre = normalizarNombre(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del material de siembra.");
        }
        if (nombre.length() > MAX_NOMBRE) {
            throw new ErrorNegocio("El nombre admite hasta " + MAX_NOMBRE + " caracteres.");
        }
        if (d.idCultivo() <= 0) {
            throw new ErrorNegocio("Elija el cultivo del material de siembra.");
        }
        Double peso = d.pesoMedio();
        if (peso != null) {
            if (peso.isNaN() || peso <= 0 || peso > PESO_MAX) {
                throw new ErrorNegocio("El peso medio debe ser mayor que 0 g y de hasta 99,999.99 g "
                        + "(o déjelo vacío si no se conoce).");
            }
            peso = Math.round(peso * 100.0) / 100.0;
        }
        return new DatosTipoPlanta(nombre, d.idCultivo(), peso);
    }

    /** Tipos de planta de un cultivo ({@code null} = todos), por cultivo y nombre. */
    public List<TipoPlanta> listar(Integer idCultivo) throws SQLException {
        return repositorio.listar(idCultivo);
    }

    /** Melgas sembradas con este material. */
    public int melgas(int id) throws SQLException {
        return repositorio.melgas(id);
    }

    public TipoPlanta crear(DatosTipoPlanta datos) throws SQLException {
        DatosTipoPlanta d = validar(datos);
        exigirCultivo(d.idCultivo());
        exigirNombreLibre(d, 0);
        int id = repositorio.insertar(d);
        return repositorio.buscar(id)
                .orElseThrow(() -> new SQLException("No se encontró el tipo de planta recién creado"));
    }

    public TipoPlanta actualizar(int id, DatosTipoPlanta datos) throws SQLException {
        DatosTipoPlanta d = validar(datos);
        TipoPlanta actual = repositorio.buscar(id).orElseThrow(() -> new ErrorNegocio(
                "El material de siembra ya no existe; otro usuario pudo haberlo borrado."));
        if (actual.datos().equals(d)) {
            return actual;   // sin cambios
        }
        if (d.idCultivo() != actual.idCultivo()) {
            exigirCultivo(d.idCultivo());
            int melgas = repositorio.melgas(id);
            if (melgas > 0) {
                throw new ErrorNegocio("No se puede cambiar el cultivo de " + actual.nombre() + ": lo usan "
                        + textoMelgas(melgas) + ".");
            }
        }
        exigirNombreLibre(d, id);
        repositorio.actualizar(id, d);
        return repositorio.buscar(id).orElse(actual);
    }

    public void borrar(int id) throws SQLException {
        Optional<TipoPlanta> t = repositorio.buscar(id);
        if (t.isEmpty()) {
            return;
        }
        int melgas = repositorio.melgas(id);
        if (melgas > 0) {
            throw new ErrorNegocio("No se puede borrar " + t.get().nombre() + ": lo usan " + textoMelgas(melgas) + ".");
        }
        repositorio.borrar(id);
    }

    /** "1 melga" / "26 melgas". */
    public static String textoMelgas(int n) {
        return n + (n == 1 ? " melga" : " melgas");
    }

    private void exigirCultivo(int idCultivo) throws SQLException {
        if (!repositorio.cultivoAdmiteTipoPlanta(idCultivo)) {
            throw new ErrorNegocio("El cultivo elegido no está activo o no usa tipo de planta "
                    + "(revise «Requiere tipo de planta» en el catálogo de cultivos).");
        }
    }

    private void exigirNombreLibre(DatosTipoPlanta d, int idPropio) throws SQLException {
        Optional<TipoPlanta> otro = repositorio.buscarPorNombre(d.idCultivo(), d.nombre());
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe el material " + otro.get().nombre() + " en "
                    + (otro.get().cultivo() == null ? "ese cultivo" : otro.get().cultivo()) + ".");
        }
    }
}
