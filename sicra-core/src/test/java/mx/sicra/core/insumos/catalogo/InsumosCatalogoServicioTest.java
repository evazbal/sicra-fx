package mx.sicra.core.insumos.catalogo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class InsumosCatalogoServicioTest {

    static DatosInsumo datos(String categoria, Nutrientes n) {
        return new DatosInsumo("  Sulfato   de zinc ", " Marca X ", categoria, 7, "", 1, "", 0, 0, 6.5, 0, "", 0, n,
                List.of(), false, List.of());
    }

    static Nutrientes conN(double nn, double no3, double nh4, double urea) {
        double[] v = new double[22];
        v[0] = nn;
        v[16] = no3;
        v[17] = nh4;
        v[18] = urea;
        return Nutrientes.de(v);
    }

    static String error(Runnable r) {
        return assertThrows(ErrorNegocio.class, r::run).getMessage();
    }

    @Test
    void obligatoriosYNormalizacion() {
        DatosInsumo v = InsumosCatalogoServicio.validar(datos("FUNGICIDA", Nutrientes.VACIOS), null);
        assertEquals("Sulfato de zinc", v.nombre());
        assertEquals("Marca X", v.fabricante());
        assertNull(v.estadoFisico());
        assertNull(v.ingredienteActivoTexto());
        DatosInsumo d = datos("FUNGICIDA", Nutrientes.VACIOS);
        assertTrue(error(() -> InsumosCatalogoServicio.validar(new DatosInsumo(" ", "m", "FUNGICIDA", 1, null, 0, null,
                0, 0, 0, 0, "", 0, null, null, false, null), null)).contains("nombre"));
        assertTrue(error(() -> InsumosCatalogoServicio.validar(new DatosInsumo("x", "", "FUNGICIDA", 1, null, 0, null,
                0, 0, 0, 0, "", 0, null, null, false, null), null)).contains("marca"));
        assertTrue(error(() -> InsumosCatalogoServicio.validar(new DatosInsumo("x", "m", "", 1, null, 0, null,
                0, 0, 0, 0, "", 0, null, null, false, null), null)).contains("categoría"));
        assertTrue(error(() -> InsumosCatalogoServicio.validar(new DatosInsumo("x", "m", "FUNGICIDA", 0, null, 0, null,
                0, 0, 0, 0, "", 0, null, null, false, null), null)).contains("formulación"));
        assertTrue(error(() -> InsumosCatalogoServicio.validar(new DatosInsumo("x", "m", "FUNGICIDA", 1, null, 0, null,
                0, 0, 15, 0, "", 0, null, null, false, null), null)).contains("pH"));
        assertTrue(error(() -> InsumosCatalogoServicio.validar(new DatosInsumo("x".repeat(61), "m", "FUNGICIDA", 1, null,
                0, null, 0, 0, 0, 0, "", 0, null, null, false, null), null)).contains("60"));
        assertEquals("FUNGICIDA", InsumosCatalogoServicio.validar(d, "FUNGICIDA").categoria());
    }

    @Test
    void bloqueoDeNutriente() {
        assertTrue(error(() -> InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, conN(10, 0, 0, 0)),
                "FUNGICIDA")).contains("no puede cambiar a NUTRIENTE"));
        assertTrue(error(() -> InsumosCatalogoServicio.validar(datos("FUNGICIDA", Nutrientes.VACIOS),
                CatalogoInsumos.NUTRIENTE)).contains("no puede cambiar de categoría"));
        // Alta como NUTRIENTE y edición sin cambiar: sí.
        InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, conN(10, 0, 0, 0)), null);
        InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, conN(10, 0, 0, 0)), CatalogoInsumos.NUTRIENTE);
        // Otras categorías sí se reclasifican.
        assertEquals(CatalogoInsumos.ENMIENDA, InsumosCatalogoServicio.validar(datos(CatalogoInsumos.ENMIENDA,
                Nutrientes.VACIOS), "MEJORADOR DE SUELOS").categoria());
    }

    @Test
    void composicion() {
        assertTrue(error(() -> InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, Nutrientes.VACIOS),
                null)).contains("al menos un valor"));
        // La enmienda puede ir sin composición; otras categorías no guardan composición.
        InsumosCatalogoServicio.validar(datos(CatalogoInsumos.ENMIENDA, Nutrientes.VACIOS), null);
        assertEquals(Nutrientes.VACIOS, InsumosCatalogoServicio.validar(datos("HERBICIDA", conN(10, 0, 0, 0)), null)
                .nutrientes());
        // Formas de N: ~100 ±2 o todas en 0.
        InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, conN(15, 60, 39, 0)), null);
        InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, conN(15, 0, 0, 0)), null);
        assertTrue(error(() -> InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, conN(15, 13, 2, 0)),
                null)).contains("suman 15.0 %"));
        assertTrue(error(() -> InsumosCatalogoServicio.validar(datos(CatalogoInsumos.NUTRIENTE, conN(150, 0, 0, 0)),
                null)).contains("entre 0 y 100"));
    }

    @Test
    void ingredientesRecetaYPrecio() {
        var auxina = new ContenidoIA(3, "AUXINA", new BigDecimal("10"), UnidadIA.PPM);
        assertTrue(error(() -> InsumosCatalogoServicio.validarIngredientes(List.of(auxina, auxina))).contains("repetido"));
        var c = new ComponenteMezcla(5, "UREA", 2, 1, "KG");
        assertTrue(error(() -> InsumosCatalogoServicio.validarReceta(List.of())).contains("al menos un componente"));
        assertTrue(error(() -> InsumosCatalogoServicio.validarReceta(List.of(c, c))).contains("repetido"));
        assertTrue(error(() -> InsumosCatalogoServicio.validarReceta(List.of(new ComponenteMezcla(5, "UREA", 0, 1, "KG"))))
                .contains("mayor a cero"));
        assertTrue(error(() -> InsumosCatalogoServicio.validarPrecio(0, LocalDate.now())).contains("precio"));
        assertTrue(error(() -> InsumosCatalogoServicio.validarPrecio(10, null)).contains("fecha"));
    }

    /** Repositorio en memoria para probar crear/actualizar sin base. */
    static class Falso implements InsumosCatalogoRepositorio {
        final List<String> llamadas = new ArrayList<>();
        DatosInsumo ultimo;
        PrecioInsumo precio;
        String categoriaGuardada = "FUNGICIDA";

        @Override public List<InsumoListado> listar(boolean i) { return List.of(); }
        @Override public Optional<FichaInsumo> buscar(int id) {
            return Optional.of(new FichaInsumo(id, datos(categoriaGuardada, Nutrientes.VACIOS), null, true, null));
        }
        @Override public List<UnidadMedida> unidades() { return List.of(); }
        @Override public List<IngredienteActivo> ingredientesActivos() { return List.of(); }
        @Override public List<CandidatoComponente> candidatosComponente(int i) { return List.of(); }
        @Override public List<CalculadoraMezcla.Componente> resolver(List<ComponenteMezcla> receta) {
            return receta.stream().map(r -> new CalculadoraMezcla.Componente(r.idInsumo(), r.nombre(), r.cantidad(),
                    "KG", 0, Nutrientes.VACIOS, List.of(), 8)).toList();
        }
        @Override public int insertar(DatosInsumo d, PrecioInsumo p) { ultimo = d; precio = p; llamadas.add("insertar"); return 99; }
        @Override public void actualizar(int id, DatosInsumo d) { ultimo = d; llamadas.add("actualizar"); }
        @Override public int propagarAMezclas(int id) { llamadas.add("propagar"); return 2; }
        @Override public void cambiarActivo(int id, boolean a) { llamadas.add(a ? "activar" : "baja"); }
        @Override public List<String> mezclasActivasQueUsan(int id) { return List.of(); }
        @Override public void guardarFichaTecnica(int id, String a) { }
        @Override public int idUnidad(String clave) { return "KG".equals(clave) ? 1 : 0; }
        @Override public List<InsumoIncompleto> incompletos() { return List.of(); }
    }

    @Test
    void crearYActualizar() throws Exception {
        Falso f = new Falso();
        var s = new InsumosCatalogoServicio(f);
        assertTrue(error(() -> { try { s.crear(datos("FUNGICIDA", null), 0, LocalDate.now()); }
            catch (java.sql.SQLException e) { throw new RuntimeException(e); } }).contains("precio"));
        assertEquals(99, s.crear(datos("FUNGICIDA", null), 150, LocalDate.of(2026, 12, 1)).id());
        assertEquals(150, f.precio.precio());

        // Editar un insumo simple propaga a sus mezclas; una mezcla no.
        assertEquals(2, s.actualizar(5, datos("FUNGICIDA", null)).mezclasActualizadas());
        assertEquals(List.of("insertar", "actualizar", "propagar"), f.llamadas);

        var mezcla = new DatosInsumo("MEZCLA", "PROPIA", CatalogoInsumos.NUTRIENTE, 7, null, 3, null, 0, 0, 0, 0, "", 0,
                null, List.of(), true, List.of(new ComponenteMezcla(5, "UREA", 2, 1, "KG"),
                        new ComponenteMezcla(6, "KCL", 2, 1, "KG")));
        var g = s.crear(mezcla, 0, null);   // sin precio: se deriva
        assertEquals(8.0, g.mezcla().precioPorKg(), 1e-9);
        assertNull(f.precio);
        assertEquals(1, f.ultimo.idUnidad());          // kg
        assertEquals("SOLIDO", f.ultimo.estadoFisico());
        f.llamadas.clear();
        f.categoriaGuardada = CatalogoInsumos.NUTRIENTE;
        assertEquals(0, s.actualizar(9, mezcla).mezclasActualizadas());
        assertEquals(List.of("actualizar"), f.llamadas);
    }
}
