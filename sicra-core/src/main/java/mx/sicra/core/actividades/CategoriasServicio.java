package mx.sicra.core.actividades;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas de Categorías de inversión y actividades (PLAN_MIGRACION_JAVAFX «Diseño de Categorías de inversión y
 * actividades», 20-dic-2026). Las pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Nombres en MAYÚSCULAS sin espacios de más; categoría única; actividad única dentro de su categoría.
 *       Descripción opcional.</li>
 *   <li>Baja/Reactivar. La baja de una categoría da de baja también sus actividades (el selector y la app
 *       móvil filtran por actividad). Una actividad no se reactiva si su categoría está de baja.</li>
 *   <li>Eliminar: categoría sin actividades; actividad nunca usada (eventos, gastos distribuibles, reportes
 *       móviles).</li>
 *   <li>«Distribuible» fijo si alguna actividad de la categoría ya se usó.</li>
 *   <li>Mover actividad de categoría: si ya se usó, solo a una categoría con el mismo «Distribuible».</li>
 * </ul>
 */
public class CategoriasServicio {

    static final int MAX_NOMBRE = 60, MAX_DESCRIPCION = 150;

    private final CategoriasRepositorio repo;

    public CategoriasServicio() {
        this(new CategoriasDAO());
    }

    public CategoriasServicio(CategoriasRepositorio repo) {
        this.repo = repo;
    }

    // ------------------------------------------------------------------ normalizar y validar (sin base)

    public static String normalizarNombre(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    public static DatosCategoria validar(DatosCategoria d) {
        String nombre = nombre(d.nombre(), "Escriba el nombre de la categoría.");
        return new DatosCategoria(nombre, descripcion(d.descripcion()), d.distribuible());
    }

    public static DatosActividad validar(DatosActividad d) {
        String nombre = nombre(d.nombre(), "Escriba el nombre de la actividad.");
        if (d.idCategoria() <= 0) {
            throw new ErrorNegocio("Elija la categoría de la actividad.");
        }
        return new DatosActividad(nombre, descripcion(d.descripcion()), d.idCategoria());
    }

    private static String nombre(String s, String siVacio) {
        String n = normalizarNombre(s);
        if (n.isEmpty()) {
            throw new ErrorNegocio(siVacio);
        }
        if (n.length() > MAX_NOMBRE) {
            throw new ErrorNegocio("El nombre admite hasta " + MAX_NOMBRE + " caracteres (tiene " + n.length() + ").");
        }
        return n;
    }

    private static String descripcion(String s) {
        String t = s == null ? "" : s.strip().replaceAll("\\s+", " ");
        if (t.length() > MAX_DESCRIPCION) {
            throw new ErrorNegocio("La descripción admite hasta " + MAX_DESCRIPCION + " caracteres (tiene " + t.length() + ").");
        }
        return t;
    }

    /** «116 eventos, 23 gastos distribuibles y 2 reportes de campo»; '' si nunca se usó. */
    public static String usos(int eventos, int distribuibles, int moviles) {
        List<String> p = new ArrayList<>();
        if (eventos > 0) {
            p.add(eventos + (eventos == 1 ? " evento" : " eventos"));
        }
        if (distribuibles > 0) {
            p.add(distribuibles + (distribuibles == 1 ? " gasto distribuible" : " gastos distribuibles"));
        }
        if (moviles > 0) {
            p.add(moviles + (moviles == 1 ? " reporte de campo" : " reportes de campo"));
        }
        if (p.size() <= 1) {
            return p.isEmpty() ? "" : p.get(0);
        }
        return String.join(", ", p.subList(0, p.size() - 1)) + " y " + p.get(p.size() - 1);
    }

    public static String usos(Actividad a) {
        return usos(a.eventos(), a.distribuibles(), a.reportesMoviles());
    }

    // ------------------------------------------------------------------ consultas

    public List<Categoria> categorias() throws SQLException {
        return repo.categorias();
    }

    public List<Actividad> actividades() throws SQLException {
        return repo.actividades();
    }

    // ------------------------------------------------------------------ categorías

    public Categoria crearCategoria(DatosCategoria capturado) throws SQLException {
        DatosCategoria d = validar(capturado);
        categoriaUnica(d.nombre(), 0);
        return categoria(repo.insertarCategoria(d));
    }

    /** Guarda nombre, descripción y «Distribuible» (este solo si sus actividades nunca se usaron). */
    public Categoria actualizarCategoria(int id, DatosCategoria capturado) throws SQLException {
        Categoria actual = categoria(id);
        DatosCategoria d = validar(capturado);
        if (d.equals(validar(actual.datos()))) {
            return actual;
        }
        if (d.distribuible() != actual.distribuible() && actual.usos() > 0) {
            throw new ErrorNegocio("«Distribuible» de " + actual.nombre() + " ya no se cambia: sus actividades se "
                    + "usaron " + actual.usos() + (actual.usos() == 1 ? " vez" : " veces") + " y esos registros "
                    + "quedarían en el lugar equivocado. Cree otra categoría.");
        }
        categoriaUnica(d.nombre(), id);
        repo.actualizarCategoria(id, d);
        return categoria(id);
    }

    /** Da de baja la categoría y sus actividades. */
    public Categoria darDeBajaCategoria(int id) throws SQLException {
        categoria(id);
        repo.cambiarActivoCategoria(id, false, true);
        return categoria(id);
    }

    /** Reactiva solo la categoría (sus actividades se reactivan una por una). */
    public Categoria reactivarCategoria(int id) throws SQLException {
        categoria(id);
        repo.cambiarActivoCategoria(id, true, false);
        return categoria(id);
    }

    public void eliminarCategoria(int id) throws SQLException {
        Categoria c = categoria(id);
        if (c.actividades() > 0) {
            throw new ErrorNegocio("No se puede eliminar " + c.nombre() + ": tiene " + c.actividades()
                    + (c.actividades() == 1 ? " actividad" : " actividades") + ". Elimínelas o muévalas a otra "
                    + "categoría, o dé de baja la categoría.");
        }
        repo.borrarCategoria(id);
    }

    // ------------------------------------------------------------------ actividades

    public Actividad crearActividad(DatosActividad capturado) throws SQLException {
        DatosActividad d = validar(capturado);
        Categoria c = categoria(d.idCategoria());
        if (!c.activo()) {
            throw new ErrorNegocio("La categoría " + c.nombre() + " está de baja: reactívela para agregarle actividades.");
        }
        actividadUnica(d, 0);
        return actividad(repo.insertarActividad(d));
    }

    /** Guarda nombre, descripción y categoría (mover: ver reglas de la clase). */
    public Actividad actualizarActividad(int id, DatosActividad capturado) throws SQLException {
        Actividad actual = actividad(id);
        DatosActividad d = validar(capturado);
        if (d.equals(validar(actual.datos()))) {
            return actual;
        }
        if (d.idCategoria() != actual.idCategoria()) {
            Categoria origen = categoria(actual.idCategoria());
            Categoria destino = categoria(d.idCategoria());
            if (!destino.activo()) {
                throw new ErrorNegocio("La categoría " + destino.nombre() + " está de baja: elija otra.");
            }
            if (actual.usos() > 0 && origen.distribuible() != destino.distribuible()) {
                throw new ErrorNegocio(actual.nombre() + " ya tiene " + usos(actual) + ": solo se mueve a una "
                        + "categoría " + (origen.distribuible() ? "distribuible" : "NO distribuible")
                        + " como " + origen.nombre() + ".");
            }
        }
        actividadUnica(d, id);
        repo.actualizarActividad(id, d);
        return actividad(id);
    }

    public Actividad darDeBajaActividad(int id) throws SQLException {
        actividad(id);
        repo.cambiarActivoActividad(id, false);
        return actividad(id);
    }

    public Actividad reactivarActividad(int id) throws SQLException {
        Actividad a = actividad(id);
        Categoria c = categoria(a.idCategoria());
        if (!c.activo()) {
            throw new ErrorNegocio("La categoría " + c.nombre() + " está de baja: reactívela primero.");
        }
        repo.cambiarActivoActividad(id, true);
        return actividad(id);
    }

    public void eliminarActividad(int id) throws SQLException {
        Actividad a = actividad(id);
        if (a.usos() > 0) {
            throw new ErrorNegocio("No se puede eliminar " + a.nombre() + ": tiene " + usos(a) + ". Dele de baja: "
                    + "deja de ofrecerse al capturar y conserva sus registros.");
        }
        repo.borrarActividad(id);
    }

    // ------------------------------------------------------------------ apoyo

    private Categoria categoria(int id) throws SQLException {
        return repo.buscarCategoria(id).orElseThrow(() -> new ErrorNegocio("La categoría ya no existe (id " + id + ")."));
    }

    private Actividad actividad(int id) throws SQLException {
        return repo.buscarActividad(id).orElseThrow(() -> new ErrorNegocio("La actividad ya no existe (id " + id + ")."));
    }

    private void categoriaUnica(String nombre, int idPropio) throws SQLException {
        for (Categoria c : repo.categorias()) {
            if (c.id() != idPropio && c.nombre().equalsIgnoreCase(nombre)) {
                throw new ErrorNegocio("Ya existe la categoría " + c.nombre()
                        + (c.activo() ? "." : " (dada de baja: puede reactivarla)."));
            }
        }
    }

    private void actividadUnica(DatosActividad d, int idPropio) throws SQLException {
        for (Actividad a : repo.actividades()) {
            if (a.id() != idPropio && a.idCategoria() == d.idCategoria() && a.nombre().equalsIgnoreCase(d.nombre())) {
                throw new ErrorNegocio("Ya existe la actividad " + a.nombre() + " en " + a.categoria()
                        + (a.activo() ? "." : " (dada de baja: puede reactivarla)."));
            }
        }
    }
}
