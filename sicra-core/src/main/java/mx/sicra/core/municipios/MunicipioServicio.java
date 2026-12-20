package mx.sicra.core.municipios;

import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del catálogo de municipios, acordadas el 19-dic-2026 (ver PLAN_MIGRACION_JAVAFX "Diseño de
 * Municipios"). Las pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Nombre obligatorio, en MAYÚSCULAS, máx. {@value #MAX_NOMBRE}, sin el estado.</li>
 *   <li>Estado obligatorio (los anteriores a V237 pueden no tenerlo hasta que se editan).</li>
 *   <li>Único por nombre + estado: hay municipios homónimos en estados distintos.</li>
 *   <li>Solo se borra si no lo usan predios, personal, contratos de renta ni estaciones climáticas.</li>
 * </ul>
 */
public class MunicipioServicio {

    static final int MAX_NOMBRE = 80;

    private final MunicipioRepositorio repositorio;

    public MunicipioServicio() {
        this(new MunicipioDAO());
    }

    public MunicipioServicio(MunicipioRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    /** Espacios de más fuera y en MAYÚSCULAS ("  san andrés   tuxtla " → "SAN ANDRÉS TUXTLA"). */
    public static String normalizarNombre(String nombre) {
        return nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /**
     * Valida y normaliza lo capturado (sin consultar la base): para validar en vivo en la pantalla y antes
     * de guardar.
     */
    public static DatosMunicipio validar(DatosMunicipio d) {
        String nombre = normalizarNombre(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del municipio.");
        }
        if (nombre.length() > MAX_NOMBRE) {
            throw new ErrorNegocio("El nombre admite hasta " + MAX_NOMBRE + " caracteres.");
        }
        if (d.idEstado() <= 0) {
            throw new ErrorNegocio("Elija el estado del municipio.");
        }
        return new DatosMunicipio(nombre, d.idEstado());
    }

    /** Todos, por nombre y estado. */
    public List<Municipio> listar() throws SQLException {
        return repositorio.listar();
    }

    public List<Estado> estados() throws SQLException {
        return repositorio.estados();
    }

    public UsosMunicipio usos(int id) throws SQLException {
        return repositorio.usos(id);
    }

    public Municipio crear(DatosMunicipio datos) throws SQLException {
        DatosMunicipio d = validar(datos);
        exigirEstado(d.idEstado());
        exigirNombreLibre(d, 0);
        int id = repositorio.insertar(d);
        return repositorio.buscar(id).orElseThrow(() -> new SQLException("No se encontró el municipio recién creado"));
    }

    public Municipio actualizar(int id, DatosMunicipio datos) throws SQLException {
        DatosMunicipio d = validar(datos);
        Municipio actual = repositorio.buscar(id).orElseThrow(() -> new ErrorNegocio(
                "El municipio ya no existe; otro usuario pudo haberlo borrado."));
        if (actual.datos().equals(d)) {
            return actual;   // sin cambios
        }
        exigirEstado(d.idEstado());
        exigirNombreLibre(d, id);
        repositorio.actualizar(id, d);
        return repositorio.buscar(id).orElse(actual);
    }

    public void borrar(int id) throws SQLException {
        Optional<Municipio> m = repositorio.buscar(id);
        if (m.isEmpty()) {
            return;
        }
        UsosMunicipio u = repositorio.usos(id);
        if (u.enUso()) {
            throw new ErrorNegocio("No se puede borrar " + m.get().nombreCompleto() + ": lo usan "
                    + u.descripcion() + ".");
        }
        repositorio.borrar(id);
    }

    private void exigirEstado(int idEstado) throws SQLException {
        if (!repositorio.existeEstado(idEstado)) {
            throw new ErrorNegocio("El estado elegido no existe en el catálogo.");
        }
    }

    private void exigirNombreLibre(DatosMunicipio d, int idPropio) throws SQLException {
        Optional<Municipio> otro = repositorio.buscarPorNombre(d.idEstado(), d.nombre());
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("Ya existe el municipio " + otro.get().nombre() + " en "
                    + (otro.get().estado() == null ? "ese estado" : otro.get().estado()) + ".");
        }
    }
}
