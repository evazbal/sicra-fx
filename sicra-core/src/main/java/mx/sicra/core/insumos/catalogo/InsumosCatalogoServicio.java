package mx.sicra.core.insumos.catalogo;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import mx.sicra.core.servicio.ErrorNegocio;

/**
 * Reglas del catálogo de insumos (PLAN_MIGRACION_JAVAFX «Diseño del catálogo de Insumos», 20-dic-2026). Las
 * pantallas llaman SOLO a esta clase.
 *
 * <ul>
 *   <li>Nombre, marca, categoría y formulación obligatorios.</li>
 *   <li>NUTRIENTE exige composición; las formas de N (NO3+NH4+Urea, % del N) suman ~100 (±2) o todas en 0.</li>
 *   <li>Un insumo existente no cambia A NUTRIENTE, y un NUTRIENTE no cambia de categoría.</li>
 *   <li>Alta: precio inicial &gt; 0 con su fecha (salvo la mezcla, cuyo precio se deriva).</li>
 *   <li>Ingrediente activo y componente sin repetir; cantidad de componente &gt; 0.</li>
 *   <li>Mezcla: en kg (sólida si no se dijo), composición, ingredientes y precio derivados de la receta.</li>
 *   <li>Al editar un insumo simple se vuelven a derivar las mezclas que lo usan.</li>
 * </ul>
 */
public class InsumosCatalogoServicio {

    static final int MAX_NOMBRE = 60, MAX_MARCA = 60, MAX_IA_TEXTO = 100, MAX_FAMILIA = 100;
    static final double TOLERANCIA_FORMAS_N = 2.0;
    private static final String[] NOMBRES_N = {"N", "P₂O₅", "K₂O", "CaO", "MgO", "S", "Zn", "B", "Fe", "Cu", "Mn",
        "Mo", "Co", "Si", "Ác. húmicos", "Ác. fúlvicos", "NO3", "NH4", "Urea", "Cl", "Na", "HCO3"};

    /** Resultado de guardar: id, la derivación (si es mezcla) y cuántas mezclas se re-derivaron por el cambio. */
    public record Guardado(int id, ResultadoMezcla mezcla, int mezclasActualizadas) {
    }

    private final InsumosCatalogoRepositorio repo;

    public InsumosCatalogoServicio() {
        this(new InsumosCatalogoDAO());
    }

    public InsumosCatalogoServicio(InsumosCatalogoRepositorio repo) {
        this.repo = repo;
    }

    // ------------------------------------------------------------------ validar (sin base)

    /** «  sulfato   de  zinc » → «sulfato de zinc» (no cambia mayúsculas: el catálogo las respeta). */
    public static String limpiar(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    /**
     * Valida y normaliza lo capturado.
     *
     * @param categoriaOriginal la categoría guardada (edición) o {@code null} (alta)
     */
    public static DatosInsumo validar(DatosInsumo d, String categoriaOriginal) {
        String nombre = limpiar(d.nombre());
        if (nombre.isEmpty()) {
            throw new ErrorNegocio("Escriba el nombre del insumo.");
        }
        largo(nombre, MAX_NOMBRE, "El nombre");
        String marca = limpiar(d.fabricante());
        if (marca.isEmpty()) {
            throw new ErrorNegocio("Escriba la marca (fabricante) del insumo.");
        }
        largo(marca, MAX_MARCA, "La marca");
        String cat = d.categoria() == null ? "" : d.categoria().trim();
        if (!CatalogoInsumos.CATEGORIAS.contains(cat)) {
            throw new ErrorNegocio("Elija la categoría del insumo.");
        }
        if (categoriaOriginal != null && !categoriaOriginal.equals(cat)) {
            if (CatalogoInsumos.NUTRIENTE.equals(categoriaOriginal)) {
                throw new ErrorNegocio("Un insumo NUTRIENTE no puede cambiar de categoría.");
            }
            if (CatalogoInsumos.NUTRIENTE.equals(cat)) {
                throw new ErrorNegocio("Un insumo ya registrado no puede cambiar a NUTRIENTE: dé de alta uno nuevo "
                        + "con esa categoría.");
            }
        }
        if (d.formulacion() <= 0 || d.formulacion() >= CatalogoInsumos.FORMULACIONES.size()) {
            throw new ErrorNegocio("Elija la formulación del insumo.");
        }
        String estado = d.estadoFisico() == null || d.estadoFisico().isBlank() ? null : d.estadoFisico().trim();
        if (estado != null && !CatalogoInsumos.ESTADOS_FISICOS.contains(estado)) {
            throw new ErrorNegocio("Estado físico no válido: " + estado + ".");
        }
        String iaTexto = limpiar(d.ingredienteActivoTexto());
        largo(iaTexto, MAX_IA_TEXTO, "El ingrediente activo");
        String familia = limpiar(d.familia());
        largo(familia, MAX_FAMILIA, "La familia química");
        noNegativo(d.ce(), "La C.E.");
        noNegativo(d.solubilidad(), "La solubilidad");
        noNegativo(d.densidad(), "La densidad");
        if (d.ph() < 0 || d.ph() > 14) {
            throw new ErrorNegocio("El pH debe estar entre 0 y 14.");
        }
        if (d.proteccion() < 0 || d.proteccion() >= CatalogoInsumos.GRADOS_PROTECCION.size()) {
            throw new ErrorNegocio("Grado de protección no válido.");
        }

        Nutrientes n = Nutrientes.VACIOS;
        List<ContenidoIA> ia = List.of();
        List<ComponenteMezcla> receta = List.of();
        int idUnidad = d.idUnidad();
        if (d.mezcla()) {
            receta = validarReceta(d.componentes());
            estado = estado == null ? "SOLIDO" : estado;
        } else {
            if (CatalogoInsumos.llevaComposicion(cat)) {
                n = validarNutrientes(d.nutrientes(), CatalogoInsumos.NUTRIENTE.equals(cat));
            }
            ia = validarIngredientes(d.ingredientes());
        }
        return new DatosInsumo(nombre, marca, cat, d.formulacion(), estado, idUnidad, iaTexto.isEmpty() ? null : iaTexto,
                d.ce(), d.solubilidad(), d.ph(), d.densidad(), familia, d.proteccion(), n, ia, d.mezcla(), receta);
    }

    /** Composición: cada valor entre 0 y 100; NUTRIENTE con al menos uno; formas de N ~100 o en 0. */
    public static Nutrientes validarNutrientes(Nutrientes n, boolean exigeComposicion) {
        double[] v = n.valores();
        for (int i = 0; i < v.length; i++) {
            if (v[i] < 0 || v[i] > 100) {
                throw new ErrorNegocio(NOMBRES_N[i] + " debe estar entre 0 y 100 %.");
            }
        }
        if (exigeComposicion && !n.tieneComposicion()) {
            throw new ErrorNegocio("Un NUTRIENTE debe tener al menos un valor de composición (N, P₂O₅, K₂O, CaO, MgO, "
                    + "S, micros, Co, Si o ácidos húmicos/fúlvicos).");
        }
        double suma = n.sumaFormasN();
        if (exigeComposicion && n.n() > 0 && suma > 0 && Math.abs(suma - 100) > TOLERANCIA_FORMAS_N) {
            throw new ErrorNegocio(String.format(Locale.US, "Las formas de nitrógeno (NO3 %.1f %% + NH4 %.1f %% + "
                    + "Urea %.1f %%) suman %.1f %%: son el %% del N total y deben sumar ~100 %%. Corríjalas o déjelas "
                    + "en 0 si no las conoce.", n.nNo3(), n.nNh4(), n.nUreico(), suma));
        }
        return n;
    }

    public static List<ContenidoIA> validarIngredientes(List<ContenidoIA> l) {
        Set<Integer> vistos = new HashSet<>();
        List<ContenidoIA> r = new ArrayList<>();
        for (ContenidoIA ia : l) {
            if (ia.idIngrediente() <= 0) {
                throw new ErrorNegocio("Elija el ingrediente activo de cada renglón.");
            }
            if (!vistos.add(ia.idIngrediente())) {
                throw new ErrorNegocio("El ingrediente activo «" + ia.nombre() + "» está repetido: cada uno va una "
                        + "sola vez.");
            }
            if (ia.concentracion().signum() < 0) {
                throw new ErrorNegocio("La concentración de «" + ia.nombre() + "» no puede ser negativa.");
            }
            if (ia.concentracion().compareTo(new BigDecimal("99999999.9999")) > 0) {
                throw new ErrorNegocio("La concentración de «" + ia.nombre() + "» es demasiado grande.");
            }
            r.add(ia);
        }
        return List.copyOf(r);
    }

    public static List<ComponenteMezcla> validarReceta(List<ComponenteMezcla> l) {
        if (l == null || l.isEmpty()) {
            throw new ErrorNegocio("Agregue al menos un componente a la mezcla.");
        }
        Set<Integer> vistos = new HashSet<>();
        for (ComponenteMezcla c : l) {
            if (c.idInsumo() <= 0) {
                throw new ErrorNegocio("Elija el insumo de cada componente.");
            }
            if (!vistos.add(c.idInsumo())) {
                throw new ErrorNegocio("El componente «" + c.nombre() + "» está repetido: cada uno va una sola vez.");
            }
            if (!(c.cantidad() > 0)) {
                throw new ErrorNegocio("La cantidad de «" + c.nombre() + "» debe ser mayor a cero.");
            }
        }
        return List.copyOf(l);
    }

    /** Precio inicial del alta: mayor a cero y con fecha. */
    public static PrecioInsumo validarPrecio(double precio, LocalDate fecha) {
        if (!(precio > 0)) {
            throw new ErrorNegocio("Escriba el precio de adquisición (mayor a cero).");
        }
        if (fecha == null) {
            throw new ErrorNegocio("Elija la fecha del precio.");
        }
        return new PrecioInsumo(precio, fecha);
    }

    private static void largo(String s, int max, String que) {
        if (s.length() > max) {
            throw new ErrorNegocio(que + " admite hasta " + max + " caracteres (tiene " + s.length() + ").");
        }
    }

    private static void noNegativo(double v, String que) {
        if (v < 0) {
            throw new ErrorNegocio(que + " no puede ser negativa.");
        }
    }

    // ------------------------------------------------------------------ con base

    public List<InsumoListado> listar(boolean incluirInactivos) throws SQLException {
        return repo.listar(incluirInactivos);
    }

    public FichaInsumo buscar(int id) throws SQLException {
        return repo.buscar(id).orElseThrow(() -> new ErrorNegocio("El insumo ya no existe."));
    }

    public List<UnidadMedida> unidades() throws SQLException {
        return repo.unidades();
    }

    public List<IngredienteActivo> ingredientesActivos() throws SQLException {
        return repo.ingredientesActivos();
    }

    /** Insumos que pueden ser componente de la mezcla {@code idMezcla} (0 en el alta). */
    public List<CandidatoComponente> candidatosComponente(int idMezcla) throws SQLException {
        return repo.candidatosComponente(idMezcla);
    }

    /** Vista previa de la mezcla (no guarda nada). */
    public ResultadoMezcla derivar(List<ComponenteMezcla> receta) throws SQLException {
        return CalculadoraMezcla.derivar(repo.resolver(validarReceta(receta)));
    }

    public Guardado crear(DatosInsumo d, double precio, LocalDate fecha) throws SQLException {
        DatosInsumo v = conUnidadDeMezcla(validar(d, null));
        ResultadoMezcla m = v.mezcla() ? derivar(v.componentes()) : null;
        PrecioInsumo p = v.mezcla() ? null : validarPrecio(precio, fecha);
        return new Guardado(repo.insertar(v, p), m, 0);
    }

    public Guardado actualizar(int id, DatosInsumo d) throws SQLException {
        FichaInsumo actual = buscar(id);
        DatosInsumo v = conUnidadDeMezcla(validar(d, actual.datos().categoria()));
        ResultadoMezcla m = v.mezcla() ? derivar(v.componentes()) : null;
        repo.actualizar(id, v);
        int propagadas = v.mezcla() ? 0 : repo.propagarAMezclas(id);
        return new Guardado(id, m, propagadas);
    }

    /** La mezcla se maneja en kg (su costo es $/kg). */
    private DatosInsumo conUnidadDeMezcla(DatosInsumo v) throws SQLException {
        if (!v.mezcla()) {
            return v;
        }
        int kg = repo.idUnidad("KG");
        return new DatosInsumo(v.nombre(), v.fabricante(), v.categoria(), v.formulacion(), v.estadoFisico(),
                kg > 0 ? kg : v.idUnidad(), v.ingredienteActivoTexto(), v.ce(), v.solubilidad(), v.ph(), v.densidad(),
                v.familia(), v.proteccion(), v.nutrientes(), v.ingredientes(), true, v.componentes());
    }

    /** Mezclas activas que lo usan (para avisar antes de dar de baja). */
    public List<String> mezclasQueLoUsan(int id) throws SQLException {
        return repo.mezclasActivasQueUsan(id);
    }

    public void darDeBaja(int id) throws SQLException {
        repo.cambiarActivo(id, false);
    }

    public void reactivar(int id) throws SQLException {
        repo.cambiarActivo(id, true);
    }

    /** Nombre del archivo ya copiado a la carpeta de fichas técnicas; {@code null} la quita. */
    public void guardarFichaTecnica(int id, String archivo) throws SQLException {
        if (archivo != null && archivo.length() > 255) {
            throw new ErrorNegocio("El nombre del archivo es demasiado largo (máximo 255 caracteres).");
        }
        repo.guardarFichaTecnica(id, archivo);
    }

    public List<InsumoIncompleto> incompletos() throws SQLException {
        return repo.incompletos();
    }
}
