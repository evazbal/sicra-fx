package mx.sicra.core.ciclos;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas de los ciclos de cultivo. Las pantallas (Swing o JavaFX) llaman SOLO a esta clase; ella
 * valida y usa el {@link CicloRepositorio}. Una regla incumplida lanza {@link ErrorNegocio} con el
 * mensaje para el usuario.
 *
 * <p>Nombre: {@code AAAA-BBBB} con BBBB = AAAA + 1 o AAAA + 2 (los ciclos de piña abarcan uno o dos años
 * naturales, p. ej. 2026-2027 o 2025-2027), sin repetir.</p>
 */
public class CicloServicio {

    private static final Pattern FORMATO = Pattern.compile("(\\d{4})-(\\d{4})");
    static final int ANIO_MIN = 2000;
    static final int ANIO_MAX = 2099;

    private final CicloRepositorio repositorio;

    /** Con la base de datos de SiCRA. */
    public CicloServicio() {
        this(new CicloDAO());
    }

    public CicloServicio(CicloRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    /** Quita espacios (al inicio, al final e intermedios: "2025 - 2027" → "2025-2027"). */
    public static String normalizar(String nombre) {
        return nombre == null ? "" : nombre.replaceAll("\\s+", "");
    }

    /** Valida el formato y los años; devuelve el nombre normalizado. */
    public static String validarNombre(String nombre) {
        String n = normalizar(nombre);
        if (n.isEmpty()) {
            throw new ErrorNegocio("Escriba el ciclo, por ejemplo 2026-2027.");
        }
        Matcher m = FORMATO.matcher(n);
        if (!m.matches()) {
            throw new ErrorNegocio("El ciclo debe tener la forma AAAA-AAAA, por ejemplo 2026-2027 o 2025-2027.");
        }
        int inicio = Integer.parseInt(m.group(1));
        int fin = Integer.parseInt(m.group(2));
        if (inicio < ANIO_MIN || inicio > ANIO_MAX) {
            throw new ErrorNegocio("El año inicial debe estar entre " + ANIO_MIN + " y " + ANIO_MAX + ".");
        }
        if (fin != inicio + 1 && fin != inicio + 2) {
            throw new ErrorNegocio("El año final debe ser el siguiente o el subsiguiente al inicial: "
                    + inicio + "-" + (inicio + 1) + " o " + inicio + "-" + (inicio + 2) + ".");
        }
        return n;
    }

    public List<Ciclo> listar() throws SQLException {
        return repositorio.listar();
    }

    public UsosCiclo usos(int id) throws SQLException {
        return repositorio.usos(id);
    }

    /** Crea el ciclo y lo devuelve. */
    public Ciclo crear(String nombre) throws SQLException {
        String n = validarNombre(nombre);
        exigirNombreLibre(n, 0);
        int id = repositorio.insertar(n);
        return repositorio.buscar(id).orElse(Ciclo.nuevo(id, n));
    }

    /**
     * Corrige el nombre de un ciclo; también cambian las copias del nombre en lotes y programas
     * nutricionales (en la misma transacción). Devuelve el ciclo actualizado.
     */
    public Ciclo renombrar(int id, String nombre) throws SQLException {
        String n = validarNombre(nombre);
        Ciclo actual = repositorio.buscar(id)
                .orElseThrow(() -> new ErrorNegocio("El ciclo ya no existe; otro usuario pudo haberlo borrado."));
        if (actual.nombre().equals(n)) {
            return actual;
        }
        exigirNombreLibre(n, id);
        repositorio.renombrar(id, n);
        return repositorio.buscar(id).orElse(actual);
    }

    /** Borra el ciclo si nadie lo usa; si no, explica quién lo usa. */
    public void borrar(int id) throws SQLException {
        Optional<Ciclo> ciclo = repositorio.buscar(id);
        if (ciclo.isEmpty()) {
            return; // ya no existe: nada que borrar
        }
        UsosCiclo usos = repositorio.usos(id);
        if (usos.enUso()) {
            throw new ErrorNegocio("No se puede borrar el ciclo " + ciclo.get().nombre() + ": lo usan "
                    + usos.descripcion() + ".");
        }
        repositorio.borrar(id);
    }

    private void exigirNombreLibre(String nombre, int idPropio) throws SQLException {
        Optional<Ciclo> otro = repositorio.buscarPorNombre(nombre);
        if (otro.isPresent() && otro.get().id() != idPropio) {
            throw new ErrorNegocio("El ciclo " + nombre + " ya existe.");
        }
    }
}
