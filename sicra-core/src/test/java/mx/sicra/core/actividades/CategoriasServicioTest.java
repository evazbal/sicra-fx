package mx.sicra.core.actividades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Reglas de Categorías de inversión y actividades, con un repositorio en memoria. */
class CategoriasServicioTest {

    /** Repositorio en memoria; los usos de cada actividad se fijan a mano. */
    static class EnMemoria implements CategoriasRepositorio {
        final Map<Integer, DatosCategoria> cats = new LinkedHashMap<>();
        final Map<Integer, Boolean> catActiva = new LinkedHashMap<>();
        final Map<Integer, DatosActividad> acts = new LinkedHashMap<>();
        final Map<Integer, Boolean> actActiva = new LinkedHashMap<>();
        final Map<Integer, int[]> usos = new LinkedHashMap<>();
        int sig = 1, escrituras;

        Actividad act(int id) {
            DatosActividad d = acts.get(id);
            int[] u = usos.getOrDefault(id, new int[3]);
            return new Actividad(id, d, cats.get(d.idCategoria()).nombre(), actActiva.get(id), u[0], u[1], u[2], null);
        }
        Categoria cat(int id) {
            List<Actividad> mias = actividades().stream().filter(a -> a.idCategoria() == id).toList();
            return new Categoria(id, cats.get(id), catActiva.get(id), mias.size(),
                    (int) mias.stream().filter(Actividad::activo).count(), mias.stream().mapToInt(Actividad::usos).sum());
        }
        @Override public List<Categoria> categorias() { List<Categoria> l = new ArrayList<>(); cats.keySet().forEach(i -> l.add(cat(i))); return l; }
        @Override public List<Actividad> actividades() { List<Actividad> l = new ArrayList<>(); acts.keySet().forEach(i -> l.add(act(i))); return l; }
        @Override public Optional<Categoria> buscarCategoria(int id) { return cats.containsKey(id) ? Optional.of(cat(id)) : Optional.empty(); }
        @Override public Optional<Actividad> buscarActividad(int id) { return acts.containsKey(id) ? Optional.of(act(id)) : Optional.empty(); }
        @Override public int insertarCategoria(DatosCategoria d) { escrituras++; cats.put(sig, d); catActiva.put(sig, true); return sig++; }
        @Override public void actualizarCategoria(int id, DatosCategoria d) { escrituras++; cats.put(id, d); }
        @Override public void cambiarActivoCategoria(int id, boolean a, boolean conActs) {
            escrituras++; catActiva.put(id, a);
            if (conActs) acts.forEach((k, v) -> { if (v.idCategoria() == id) actActiva.put(k, a); });
        }
        @Override public void borrarCategoria(int id) { escrituras++; cats.remove(id); }
        @Override public int insertarActividad(DatosActividad d) { escrituras++; acts.put(sig, d); actActiva.put(sig, true); return sig++; }
        @Override public void actualizarActividad(int id, DatosActividad d) { escrituras++; acts.put(id, d); }
        @Override public void cambiarActivoActividad(int id, boolean a) { escrituras++; actActiva.put(id, a); }
        @Override public void borrarActividad(int id) { escrituras++; acts.remove(id); }
    }

    EnMemoria repo;
    CategoriasServicio s;
    Categoria riego, control, oficina;

    @BeforeEach
    void preparar() throws Exception {
        repo = new EnMemoria();
        s = new CategoriasServicio(repo);
        riego = s.crearCategoria(new DatosCategoria("riego", null, false));
        control = s.crearCategoria(new DatosCategoria("control de malezas", "Herbicidas", false));
        oficina = s.crearCategoria(new DatosCategoria("gastos de oficina", "", true));
    }

    DatosActividad act(String n, Categoria c) {
        return new DatosActividad(n, "", c.id());
    }

    @Test
    void validarNormalizaYDescripcionOpcional() {
        DatosCategoria d = CategoriasServicio.validar(new DatosCategoria("  control   de plagas ", null, false));
        assertEquals("CONTROL DE PLAGAS", d.nombre());
        assertEquals("", d.descripcion());
        assertEquals("Elija la categoría de la actividad.", assertThrows(ErrorNegocio.class,
                () -> CategoriasServicio.validar(new DatosActividad("RIEGO", "", 0))).getMessage());
        assertEquals("116 eventos, 1 gasto distribuible y 2 reportes de campo", CategoriasServicio.usos(116, 1, 2));
    }

    @Test
    void nombresUnicos() throws Exception {
        assertEquals("Ya existe la categoría RIEGO.", assertThrows(ErrorNegocio.class,
                () -> s.crearCategoria(new DatosCategoria(" Riego ", "", false))).getMessage());
        s.crearActividad(act("riego por goteo", riego));
        assertEquals("Ya existe la actividad RIEGO POR GOTEO en RIEGO.", assertThrows(ErrorNegocio.class,
                () -> s.crearActividad(act("RIEGO POR GOTEO", riego))).getMessage());
        s.crearActividad(act("RIEGO POR GOTEO", control));        // en otra categoría sí se puede
    }

    @Test
    void distribuibleFijoSiYaSeUso() throws Exception {
        Actividad a = s.crearActividad(act("PAPELERIA", oficina));
        s.actualizarCategoria(oficina.id(), new DatosCategoria("GASTOS DE OFICINA", "", false));   // sin usos: se puede
        s.actualizarCategoria(oficina.id(), new DatosCategoria("GASTOS DE OFICINA", "", true));
        repo.usos.put(a.id(), new int[]{0, 5, 0});
        assertTrue(assertThrows(ErrorNegocio.class, () -> s.actualizarCategoria(oficina.id(),
                new DatosCategoria("GASTOS DE OFICINA", "", false))).getMessage()
                .startsWith("«Distribuible» de GASTOS DE OFICINA ya no se cambia: sus actividades se usaron 5 veces"));
        int antes = repo.escrituras;
        s.actualizarCategoria(oficina.id(), new DatosCategoria(" gastos de oficina ", null, true));   // sin cambios
        assertEquals(antes, repo.escrituras);
    }

    @Test
    void moverActividadUsadaSoloAlMismoTipo() throws Exception {
        Actividad a = s.crearActividad(act("CHAPEO", riego));
        s.actualizarActividad(a.id(), act("CHAPEO", oficina));        // sin usos: a cualquiera
        s.actualizarActividad(a.id(), act("CHAPEO", riego));
        repo.usos.put(a.id(), new int[]{3, 0, 1});
        assertEquals("CHAPEO ya tiene 3 eventos y 1 reporte de campo: solo se mueve a una categoría NO distribuible "
                + "como RIEGO.", assertThrows(ErrorNegocio.class, () -> s.actualizarActividad(a.id(), act("CHAPEO", oficina))).getMessage());
        assertEquals("CONTROL DE MALEZAS", s.actualizarActividad(a.id(), act("CHAPEO", control)).categoria());
    }

    @Test
    void bajaEnCascadaYReactivar() throws Exception {
        Actividad a = s.crearActividad(act("GOTEO", riego));
        Actividad b = s.crearActividad(act("ASPERSION", riego));
        s.darDeBajaCategoria(riego.id());
        assertFalse(repo.actActiva.get(a.id()) || repo.actActiva.get(b.id()));
        assertEquals("La categoría RIEGO está de baja: reactívela primero.",
                assertThrows(ErrorNegocio.class, () -> s.reactivarActividad(a.id())).getMessage());
        assertEquals("La categoría RIEGO está de baja: reactívela para agregarle actividades.",
                assertThrows(ErrorNegocio.class, () -> s.crearActividad(act("NUEVA", riego))).getMessage());
        s.reactivarCategoria(riego.id());
        assertFalse(repo.actActiva.get(a.id()));                       // las actividades siguen de baja
        assertTrue(s.reactivarActividad(a.id()).activo());
    }

    @Test
    void eliminarSoloSinUsoNiActividades() throws Exception {
        Actividad a = s.crearActividad(act("GOTEO", riego));
        assertEquals("No se puede eliminar RIEGO: tiene 1 actividad. Elimínelas o muévalas a otra categoría, o dé "
                + "de baja la categoría.", assertThrows(ErrorNegocio.class, () -> s.eliminarCategoria(riego.id())).getMessage());
        repo.usos.put(a.id(), new int[]{2, 0, 0});
        assertTrue(assertThrows(ErrorNegocio.class, () -> s.eliminarActividad(a.id())).getMessage()
                .startsWith("No se puede eliminar GOTEO: tiene 2 eventos. Dele de baja"));
        repo.usos.remove(a.id());
        s.eliminarActividad(a.id());
        s.eliminarCategoria(riego.id());
        assertFalse(repo.cats.containsKey(riego.id()));
    }
}
