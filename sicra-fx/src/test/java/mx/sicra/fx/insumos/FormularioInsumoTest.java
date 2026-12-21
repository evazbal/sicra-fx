package mx.sicra.fx.insumos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.insumos.catalogo.CandidatoComponente;
import mx.sicra.core.insumos.catalogo.CatalogoInsumos;
import mx.sicra.core.insumos.catalogo.ComponenteMezcla;
import mx.sicra.core.insumos.catalogo.ContenidoIA;
import mx.sicra.core.insumos.catalogo.DatosInsumo;
import mx.sicra.core.insumos.catalogo.FichaInsumo;
import mx.sicra.core.insumos.catalogo.IngredienteActivo;
import mx.sicra.core.insumos.catalogo.Nutrientes;
import mx.sicra.core.insumos.catalogo.PrecioInsumo;
import mx.sicra.core.insumos.catalogo.ResultadoMezcla;
import mx.sicra.core.insumos.catalogo.UnidadIA;
import mx.sicra.core.insumos.catalogo.UnidadMedida;
import org.junit.jupiter.api.Test;

/** Formulario del catálogo de Insumos, sin pantalla. */
class FormularioInsumoTest {

    static final UnidadMedida KG = new UnidadMedida(1, "KG", "Kilogramo", "kg");
    static final IngredienteActivo AUXINA = new IngredienteActivo(4, "AUXINA", null, "HORMONAL", true);

    static FormularioInsumo nuevo() {
        FormularioInsumo f = new FormularioInsumo();
        f.unidades().setAll(UnidadMedida.SIN_ESPECIFICAR, KG);
        f.catalogoIA().setAll(AUXINA);
        f.candidatos().setAll(new CandidatoComponente(10, "UREA", 1, "KG"));
        f.cargar(null);
        return f;
    }

    static FichaInsumo nitrato() {
        double[] v = new double[22];
        v[0] = 15.5f;
        v[16] = 100;
        DatosInsumo d = new DatosInsumo("NITRATO DE CALCIO", "YARA", CatalogoInsumos.NUTRIENTE, 7, "SOLIDO", 1, null,
                1.2f, 1200, 6, 0, "Nitratos", 0, Nutrientes.de(v),
                List.of(new ContenidoIA(4, "AUXINA", new BigDecimal("2.5000"), UnidadIA.PORCENTAJE)), false, List.of());
        return new FichaInsumo(33, d, "nitrato.pdf", true, new PrecioInsumo(17.24, LocalDate.of(2026, 11, 25)));
    }

    @Test
    void altaValidaEnVivoYExigePrecio() {
        FormularioInsumo f = nuevo();
        assertEquals("", f.mensajeProperty().get());
        assertFalse(f.sucioProperty().get());
        assertTrue(f.altaProperty().get());
        assertTrue(f.precioEditableProperty().get());
        f.nombreProperty().set("Sulfato de zinc");
        assertEquals("Escriba la marca (fabricante) del insumo.", f.mensajeProperty().get());
        f.marcaProperty().set("X");
        f.categoriaProperty().set(CatalogoInsumos.NUTRIENTE);
        f.formulacionProperty().set(CatalogoInsumos.FORMULACIONES.get(7));
        assertTrue(f.mensajeProperty().get().contains("al menos un valor"));
        assertTrue(f.composicionEditableProperty().get());
        f.nutriente(6).set("35");
        assertTrue(f.mensajeProperty().get().contains("precio"));
        f.precioProperty().set("42.5");
        assertEquals("", f.mensajeProperty().get());
        assertTrue(f.sucioProperty().get());
        DatosInsumo d = f.datos().orElseThrow();
        assertEquals(35, d.nutrientes().zn());
        assertEquals(7, d.formulacion());
        assertEquals(42.5, f.precioCapturado());
        f.nutriente(16).set("40");
        assertTrue(f.mensajeProperty().get().contains("formas de nitrógeno") || f.mensajeProperty().get().isEmpty());
    }

    @Test
    void editarMuestraUltimoPrecioYBloqueaNutriente() {
        FormularioInsumo f = nuevo();
        f.cargar(nitrato());
        assertFalse(f.sucioProperty().get());
        assertEquals("", f.mensajeProperty().get());
        assertEquals("15.5", f.nutriente(0).get());
        assertEquals("1.2", f.ceProperty().get());
        assertEquals("17.24", f.precioProperty().get());
        assertFalse(f.precioEditableProperty().get());
        assertFalse(f.categoriaEditableProperty().get());
        assertEquals(KG, f.unidadProperty().get());
        assertEquals(1, f.ingredientes().size());
        assertEquals("2.5", f.ingredientes().get(0).concentracionProperty().get());
        assertEquals(AUXINA, f.ingredientes().get(0).ingredienteProperty().get());
        f.ceProperty().set("1.3");
        assertTrue(f.sucioProperty().get());

        // Un insumo que no es NUTRIENTE no ofrece NUTRIENTE.
        DatosInsumo h = new DatosInsumo("GLIFOSATO", "M", "HERBICIDA", 7, null, 0, null, 0, 0, 0, 0, "", 0, null, null,
                false, null);
        f.cargar(new FichaInsumo(5, h, null, true, null));
        assertFalse(f.categorias().contains(CatalogoInsumos.NUTRIENTE));
        assertTrue(f.categoriaEditableProperty().get());
        assertFalse(f.composicionEditableProperty().get());
        assertEquals("", f.precioProperty().get());
    }

    @Test
    void mezclaEnKgConRecetaYDerivado() {
        FormularioInsumo f = nuevo();
        f.nombreProperty().set("MEZCLA");
        f.marcaProperty().set("PROPIA");
        f.categoriaProperty().set(CatalogoInsumos.NUTRIENTE);
        f.formulacionProperty().set(CatalogoInsumos.FORMULACIONES.get(7));
        f.mezclaProperty().set(true);
        assertEquals(KG, f.unidadProperty().get());
        assertEquals("SOLIDO", f.estadoProperty().get());
        assertFalse(f.precioEditableProperty().get());
        assertFalse(f.composicionEditableProperty().get());
        assertTrue(f.mensajeProperty().get().contains("al menos un componente"));
        var c = f.agregarComponente();
        c.componenteProperty().set(f.candidatos().get(0));
        assertTrue(f.mensajeProperty().get().contains("mayor a cero"));
        c.cantidadProperty().set("10");
        assertEquals("", f.mensajeProperty().get());
        assertEquals(List.of(new ComponenteMezcla(10, "UREA", 10, 1, "KG")), f.receta());
        double[] v = new double[22];
        v[0] = 46;
        f.aplicarDerivado(new ResultadoMezcla(Nutrientes.de(v), List.of(), 12.5, 10));
        assertEquals("46", f.nutriente(0).get());
        assertEquals("12.50", f.precioProperty().get());
        assertTrue(f.resumenMezclaProperty().get().contains("/kg"));
    }

    @Test
    void numeroSinDecimalesBasura() {
        assertEquals("", FormularioInsumo.numero(0));
        assertEquals("17.24", FormularioInsumo.numero(17.24f));
        assertEquals("0.0001", FormularioInsumo.numero(0.0001f));
    }
}
