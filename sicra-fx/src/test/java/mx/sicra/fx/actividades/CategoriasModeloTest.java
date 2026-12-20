package mx.sicra.fx.actividades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.actividades.Actividad;
import mx.sicra.core.actividades.Categoria;
import mx.sicra.core.actividades.DatosActividad;
import mx.sicra.core.actividades.DatosCategoria;
import org.junit.jupiter.api.Test;

/** Formularios y estado de Categorías de inversión, sin pantalla. */
class CategoriasModeloTest {

    final Categoria riego = new Categoria(1, new DatosCategoria("RIEGO", "", false), true, 2, 2, 7);
    final Categoria malezas = new Categoria(2, new DatosCategoria("CONTROL DE MALEZAS", "", false), true, 0, 0, 0);
    final Categoria oficina = new Categoria(3, new DatosCategoria("GASTOS DE OFICINA", "", true), true, 0, 0, 0);
    final Actividad goteo = new Actividad(10, new DatosActividad("GOTEO", "", 1), "RIEGO", true, 5, 0, 2, LocalDate.of(2026, 3, 12));
    final Actividad pipa = new Actividad(11, new DatosActividad("PIPA", "", 1), "RIEGO", false, 0, 0, 0, null);

    CategoriasModelo modelo() {
        CategoriasModelo m = new CategoriasModelo();
        m.formCategoria().existentes().setAll(riego, malezas, oficina);
        m.formActividad().existentes().setAll(goteo, pipa);
        m.formActividad().categorias().setAll(riego, malezas, oficina);
        return m;
    }

    @Test
    void categoriaDistribuibleFijoYRepetidos() {
        CategoriasModelo m = modelo();
        m.categoriaProperty().set(riego);
        assertFalse(m.formCategoria().distribuibleEditableProperty().get());
        assertEquals("Ya no se cambia: sus actividades se usaron 7 veces.", m.formCategoria().ayudaDistribuibleProperty().get());
        assertFalse(m.puedeGuardarCategoriaProperty().get());
        m.formCategoria().nombreProperty().set("control de malezas");
        assertEquals("Ya existe la categoría CONTROL DE MALEZAS.", m.formCategoria().mensajeProperty().get());
        assertFalse(m.puedeEliminarCategoriaProperty().get());
        assertTrue(m.usoCategoriaProperty().get().startsWith("2 actividades (2 activas), usadas 7 veces."));
        m.categoriaProperty().set(malezas);
        assertTrue(m.formCategoria().distribuibleEditableProperty().get());
        assertTrue(m.puedeEliminarCategoriaProperty().get());
    }

    @Test
    void actividadMoverSoloAlMismoTipo() {
        CategoriasModelo m = modelo();
        m.categoriaProperty().set(riego);
        m.actividadProperty().set(goteo);
        assertEquals("RIEGO", m.formActividad().categoriaProperty().get().nombre());
        assertFalse(m.puedeGuardarActividadProperty().get());
        m.formActividad().categoriaProperty().set(oficina);
        assertTrue(m.formActividad().seMueveProperty().get());
        assertEquals("GOTEO ya tiene 5 eventos y 2 reportes de campo: solo se mueve a una categoría NO distribuible "
                + "como RIEGO.", m.formActividad().mensajeProperty().get());
        m.formActividad().categoriaProperty().set(malezas);
        assertEquals("", m.formActividad().mensajeProperty().get());
        assertTrue(m.puedeGuardarActividadProperty().get());
        assertEquals("Tiene 5 eventos y 2 reportes de campo; la última el 12/03/2026. No se puede eliminar: si ya no "
                + "se hace, dele de baja.", m.usoActividadProperty().get());
    }

    @Test
    void nuevaActividadEnLaCategoriaYRepetida() {
        CategoriasModelo m = modelo();
        m.categoriaProperty().set(riego);
        m.formActividad().cargar(null, riego);
        assertTrue(m.puedeNuevaActividadProperty().get());
        m.formActividad().nombreProperty().set("pipa");
        assertEquals("Ya existe la actividad PIPA en RIEGO (dada de baja: puede reactivarla).", m.formActividad().mensajeProperty().get());
        m.formActividad().nombreProperty().set("aspersion");
        assertTrue(m.puedeGuardarActividadProperty().get());
        assertFalse(m.pasaFiltro(pipa));                     // filtro «Activas»
        m.filtroEstadoProperty().set(CategoriasModelo.FiltroEstado.TODAS);
        assertTrue(m.pasaFiltro(pipa));
        assertFalse(m.pasaFiltro(new Actividad(12, new DatosActividad("X", "", 2), "CONTROL DE MALEZAS", true, 0, 0, 0, null)));
    }
}
