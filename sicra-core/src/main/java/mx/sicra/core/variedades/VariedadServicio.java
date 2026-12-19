package mx.sicra.core.variedades;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del catálogo de variedades (acordadas el 18-dic-2026, ver PLAN_MIGRACION_JAVAFX "Diseño de
 * Variedades"). Las pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Nombre obligatorio, en MAYÚSCULAS, máx. {@value #MAX_NOMBRE}, único dentro del cultivo.</li>
 *   <li>Tipo obligatorio; obtentor opcional (máx. {@value #MAX_OBTENTOR}); días a madurez opcional
 *       ({@value #DIAS_MIN}–{@value #DIAS_MAX}).</li>
 *   <li>Corregir el nombre actualiza también los programas nutricionales con exactamente el nombre anterior.</li>
 *   <li>El cultivo solo cambia si ninguna melga ni etapa usa la variedad.</li>
 *   <li>Solo se borra si no la usan melgas, etapas ni programas.</li>
 * </ul>
 */
public class VariedadServicio {

    static final int MAX_NOMBRE = 45;
    static final int MAX_OBTENTOR = 80;
    static final int DIAS_MIN = 1;
    static final int DIAS_MAX = 2000;

    private final VariedadRepositorio repositorio;

    public VariedadServicio() {
        this(new VariedadDAO());
    }

    public VariedadServicio(VariedadRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    /** Espacios de más fuera y en MAYÚSCULAS ("  md 2 " → "MD 2"). */
    public static String normalizarNombre(String nombre) {
        return nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /**
     * Valida y normaliza lo capturado (sin consultar la base): para validar en vivo en la pantalla y antes
     * de guardar.
     */
    public static DatosVariedad validar(DatosVariedad d) {
        String nombre = normalizarNombre(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre de la variedad.");
        }
        if (nombre.length() > MAX_NOMBRE) {
            throw new ErrorNegocio("El nombre admite hasta " + MAX_NOMBRE + " caracteres.");
        }
        if (d.idCultivo() <= 0) {
            throw new ErrorNegocio("Elija el cultivo de la variedad.");
        }
        if (d.tipo() == null) {
            throw new ErrorNegocio("Elija el tipo: variedad, híbrido o clon.");
        }
        String obtentor = d.obtentor() == null ? null : d.obtentor().trim().replaceAll("\\s+", " ");
        if (obtentor != null && obtentor.isEmpty()) {
            obtentor = null;
        }
        if (obtentor != null && obtentor.length() > MAX_OBTENTOR) {
            throw new ErrorNegocio("El obtentor admite hasta " + MAX_OBTENTOR + " caracteres.");
        }
        Integer dias = d.diasAMadurez();
        if (dias != null && (dias < DIAS_MIN || dias > DIAS_MAX)) {
            throw new ErrorNegocio("Los días a madurez deben estar entre " + DIAS_MIN + " y " + DIAS_MAX
                    + " (o déjelos vacíos si no aplica).");
        }
        return new DatosVariedad(nombre, d.idCultivo(), d.tipo(), obtentor, dias);
    }

    /** Variedades de un cultivo ({@code null} = todas), por cultivo y nombre. */
    public List<Variedad> listar(Integer idCultivo) throws SQLException {
        return repositorio.listar(idCultivo);
    }

    public UsosVariedad usos(int id) throws SQLException {
        return repositorio.usos(id);
    }

    public Variedad crear(DatosVariedad datos) throws SQLException {
        DatosVariedad d = validar(datos);
        exigirCultivo(d.idCultivo());
        exigirNombreLibre(d, 0);
        int id = repositorio.insertar(d);
        return repositorio.buscar(id).orElseThrow(() -> new SQLException("No se encontró la variedad recién creada"));
    }

    public Variedad actualizar(int id, DatosVariedad datos) throws SQLException {
        DatosVariedad d = validar(datos);
        Variedad actual = repositorio.buscar(id)
                .orElseThrow(() -> new ErrorNegocio("La variedad ya no existe; otro usuario pudo haberla borrado."));
        if (actual.datos().equals(d)) {
            return actual;   // sin cambios
        }
        if (d.idCultivo() != actual.idCultivo()) {
            exigirCultivo(d.idCultivo());
            UsosVariedad u = repositorio.usos(id);
            if (u.fijaCultivo()) {
                throw new ErrorNegocio("No se puede cambiar el cultivo de " + actual.nombre() + ": la usan "
                        + u.descripcionCultivo() + ".");
            }
        }
        exigirNombreLibre(d, id);
        repositorio.actualizar(id, d);
        return repositorio.buscar(id).orElse(actual);
    }

    public void borrar(int id) throws SQLException {
        Optional<Variedad> v = repositorio.buscar(id);
        if (v.isEmpty()) {
            return;
        }
        UsosVariedad u = repositorio.usos(id);
        if (u.enUso()) {
            throw new ErrorNegocio("No se puede borrar la variedad " + v.get().nombre() + ": la usan "
                    + u.descripcion() + ".");
        }
        repositorio.borrar(id);
    }

    private void exigirCultivo(int idCultivo) throws SQLException {
        if (!repositorio.existeCultivo(idCultivo)) {
            throw new ErrorNegocio("El cultivo elegido no existe en el catálogo.");
        }
    }

    private void exigirNombreLibre(DatosVariedad d, int idPropio) throws SQLException {
        Optional<Variedad> otra = repositorio.buscarPorNombre(d.idCultivo(), d.nombre());
        if (otra.isPresent() && otra.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe la variedad " + otra.get().nombre() + " en "
                    + (otra.get().cultivo() == null ? "ese cultivo" : otra.get().cultivo()) + ".");
        }
    }
}
