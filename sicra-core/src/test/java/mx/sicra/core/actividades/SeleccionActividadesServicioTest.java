package mx.sicra.core.actividades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Qué ofrece el selector de actividades en cada pantalla y el alta rápida. */
class SeleccionActividadesServicioTest {

    CategoriasServicioTest.EnMemoria repo;
    CategoriasServicio cat;
    SeleccionActividadesServicio s;
    Categoria riego, oficina, viejos;
    Actividad goteo, aspersion, papeleria, luz, antigua;

    @BeforeEach
    void preparar() throws Exception {
        repo = new CategoriasServicioTest.EnMemoria();
        cat = new CategoriasServicio(repo);
        s = new SeleccionActividadesServicio(cat);
        riego = cat.crearCategoria(new DatosCategoria("RIEGO", "", false));
        oficina = cat.crearCategoria(new DatosCategoria("GASTOS DE OFICINA", "", true));
        viejos = cat.crearCategoria(new DatosCategoria("GASTOS VIEJOS", "", true));
        cat.crearCategoria(new DatosCategoria("VACIA", "", false));
        goteo = cat.crearActividad(new DatosActividad("RIEGO POR GOTEO", "", riego.id()));
        aspersion = cat.crearActividad(new DatosActividad("ASPERSION", "", riego.id()));
        papeleria = cat.crearActividad(new DatosActividad("PAPELERIA", "", oficina.id()));
        luz = cat.crearActividad(new DatosActividad("ENERGIA ELECTRICA", "", oficina.id()));
        antigua = cat.crearActividad(new DatosActividad("RENTA BODEGA", "", viejos.id()));
        cat.darDeBajaActividad(aspersion.id());
        cat.darDeBajaCategoria(viejos.id());          // en cascada: RENTA BODEGA también
    }

    static List<String> nombres(List<Actividad> l) {
        return l.stream().map(Actividad::nombre).toList();
    }

    static List<String> cats(List<Categoria> l) {
        return l.stream().map(Categoria::nombre).toList();
    }

    @Test
    void capturaOfreceActivasDeTodasLasCategorias() throws Exception {
        ConsultaActividades q = s.consultar(AlcanceActividades.CAPTURA);
        assertEquals(List.of("ENERGIA ELECTRICA", "PAPELERIA", "RIEGO POR GOTEO"), nombres(q.actividades()));
        assertEquals(List.of("GASTOS DE OFICINA", "RIEGO"), cats(q.categorias()));   // sin VACIA ni las de baja
        assertEquals(List.of("GASTOS DE OFICINA", "RIEGO", "VACIA"), cats(q.paraAlta()));  // VACIA sí admite alta
        assertEquals("RIEGO", q.categoriaDe(goteo).nombre());
    }

    @Test
    void distribuiblesSoloDeCategoriasDistribuibles() throws Exception {
        ConsultaActividades q = s.consultar(AlcanceActividades.DISTRIBUIBLES);
        assertEquals(List.of("ENERGIA ELECTRICA", "PAPELERIA"), nombres(q.actividades()));
        assertEquals(List.of("GASTOS DE OFICINA"), cats(q.paraAlta()));
    }

    @Test
    void informesIncluyeBajasYNoPermiteAlta() throws Exception {
        ConsultaActividades q = s.consultar(AlcanceActividades.INFORMES);
        assertEquals(List.of("ASPERSION", "ENERGIA ELECTRICA", "PAPELERIA", "RENTA BODEGA", "RIEGO POR GOTEO"),
                nombres(q.actividades()));
        assertEquals(List.of("GASTOS DE OFICINA", "GASTOS VIEJOS", "RIEGO"), cats(q.categorias()));
        assertTrue(q.paraAlta().isEmpty());
        assertFalse(AlcanceActividades.INFORMES.permiteAlta());
        assertThrows(ErrorNegocio.class,
                () -> s.crear(AlcanceActividades.INFORMES, new DatosActividad("X", "", riego.id())));
    }

    @Test
    void altaRapidaConLasReglasDelCatalogo() throws Exception {
        Actividad nueva = s.crear(AlcanceActividades.DISTRIBUIBLES, new DatosActividad(" telefono  e internet ", null, oficina.id()));
        assertEquals("TELEFONO E INTERNET", nueva.nombre());
        assertTrue(s.consultar(AlcanceActividades.DISTRIBUIBLES).actividades().stream().anyMatch(a -> a.id() == nueva.id()));
        assertEquals("Aquí solo se usan actividades de categorías distribuibles; RIEGO no lo es.",
                assertThrows(ErrorNegocio.class, () -> s.crear(AlcanceActividades.DISTRIBUIBLES,
                        new DatosActividad("BOMBEO", "", riego.id()))).getMessage());
        assertEquals("Ya existe la actividad PAPELERIA en GASTOS DE OFICINA.",
                assertThrows(ErrorNegocio.class, () -> s.crear(AlcanceActividades.CAPTURA,
                        new DatosActividad("papeleria", "", oficina.id()))).getMessage());
        assertTrue(assertThrows(ErrorNegocio.class, () -> s.crear(AlcanceActividades.CAPTURA,
                new DatosActividad("OTRA", "", viejos.id()))).getMessage().contains("está de baja"));
    }
}
