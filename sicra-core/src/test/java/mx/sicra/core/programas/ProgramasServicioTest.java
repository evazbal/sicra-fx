package mx.sicra.core.programas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.nutricion.CalculadoraAplicacion;
import mx.sicra.core.nutricion.Composicion;
import mx.sicra.core.nutricion.RangosBalance;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class ProgramasServicioTest {

    static final Composicion KNO3 = new Composicion(13.8f, 0, 46.6f, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 100, 0, 0,
            0, 0, 0);

    static RenglonDiseno renglon(int id, String cat, float dosis, Composicion c) {
        return new RenglonDiseno(id, "I" + id, cat, "kg", dosis, 0, c, 0, 1.3f, 0, 0, 0, 0, 0);
    }

    /** Repositorio en memoria: dos insumos (1 nutriente, 2 adherente) y precio solo del 1. */
    static class Falso implements ProgramasRepositorio {
        public List<ProgramaListado> programas(int e) { return List.of(); }
        public List<ZonaProduccion> zonas(int c) { return List.of(); }
        public List<AplicacionListado> aplicaciones(int p) { return List.of(); }
        public Optional<EncabezadoAplicacion> encabezado(int a) { return Optional.empty(); }
        public List<RenglonDiseno> diseno(int a) {
            return List.of(renglon(1, "NUTRIENTE", 10, KNO3), renglon(2, "ADHERENTE", 1, null));
        }
        public Optional<RenglonDiseno> insumoParaDiseno(int id) {
            return id == 1 ? Optional.of(renglon(1, "NUTRIENTE", 0, KNO3))
                    : id == 2 ? Optional.of(renglon(2, "ADHERENTE", 0, null)) : Optional.empty();
        }
        public Map<Integer, Float> ultimosPrecios() { return Map.of(1, 25f); }
        public List<CalculadoraAplicacion.AporteRenglon> aportesPrograma(int p) { return List.of(); }
        public List<CalculadoraAplicacion.AporteFechado> aportesFechadosPrograma(int p) { return List.of(); }
        public LinkedHashMap<String, String> etapasObjetivo(int c) { return new LinkedHashMap<>(); }
        DatosPrograma guardado;
        boolean propago, propagoDensidad, eliminado;
        UsosPrograma usos = new UsosPrograma(0, 0, 0, 0, 0, 3);
        public int crear(int e, DatosPrograma d) { guardado = d; return 50; }
        public int actualizar(int id, DatosPrograma d, boolean z, boolean den) {
            guardado = d; propago = z; propagoDensidad = den; return z || den ? 4 : 0;
        }
        public int clonar(int id) { return 51; }
        public UsosPrograma usos(int id) { return usos; }
        public void eliminar(int id) { eliminado = true; }
        public List<PlantillaProtocolo> plantillas(int c) { return List.of(); }
    }

    final Falso falso = new Falso();
    final ProgramasServicio srv = new ProgramasServicio(falso);

    @Test
    void disenoConElUltimoPrecio() throws Exception {
        List<RenglonDiseno> d = srv.diseno(7);
        assertEquals(25f, d.get(0).costo());
        assertEquals(0f, d.get(1).costo());   // sin precio
    }

    @Test
    void paraAnadirEnOrdenConDosisCeroYOmiteInexistentes() throws Exception {
        List<RenglonDiseno> l = srv.paraAnadir(List.of(2, 99, 1));
        assertEquals(List.of(2, 1), l.stream().map(RenglonDiseno::idInsumo).toList());
        assertEquals(0f, l.get(1).dosis());
        assertEquals(25f, l.get(1).costo());
    }

    @Test
    void analizarUsaSoloLosNutrientesEnLaSolucion() throws Exception {
        List<RenglonDiseno> d = srv.diseno(7);
        RangosBalance zona = new RangosBalance(0.8f, 1.2f, 0.1f, 0.3f, 0.2f, 0.6f, 0.1f, 0.3f, 0.1f, 0.3f);
        AnalisisAplicacion a = ProgramasServicio.analizar(d, 1000, zona);
        assertEquals(250f, a.totales().costo(), 1e-3);
        assertEquals(11f, a.totales().unidadesInsumos());
        assertEquals(1.0f, a.totales().sat(), 1e-5);       // 10 kg de nutriente en 1000 L
        assertEquals(13.0f, a.solucion().ce(), 1e-4);       // el adherente (CE 1.3) no entra en la solución
        assertNotNull(a.semaforo());
        assertNull(ProgramasServicio.analizar(d, 1000, null).semaforo());
        assertTrue(d.get(0).conDosis(3).dosis() == 3f && d.get(0).dosis() == 10f);
    }

    static DatosPrograma datos(String nombre, int zona, String ciclo, int densidad) {
        return new DatosPrograma(nombre, 1, zona, " md2  dorada ", ciclo, null, densidad);
    }

    @Test
    void validarNormalizaYExigeLoObligatorio() {
        DatosPrograma v = ProgramasServicio.validar(datos("  plan   lote 5 ", 3, " 2025-2027 ", 60000));
        assertEquals("PLAN LOTE 5", v.nombre());
        assertEquals("MD2 DORADA", v.variedad());
        assertEquals("", v.destino());
        assertEquals("2025-2027", v.ciclo());
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validar(datos("  ", 3, "2025-2027", 1)));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validar(datos("A", 0, "2025-2027", 1)));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validar(datos("A", 3, "2025", 1)));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validar(datos("A", 3, "    -    ", 1)));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validar(datos("A", 3, "2025-2027", 0)));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validar(datos("X".repeat(81), 3, "2025-2027", 1)));
    }

    @Test
    void actualizarPropagaZonaYDensidadSoloSiCambian() throws Exception {
        ProgramaListado antes = new ProgramaListado(7, "A", 1, "PIÑA", "2025-2027", 3, "Z3", "", "", 60000);
        assertEquals(0, srv.actualizar(antes, datos("B", 3, "2025-2027", 60000)).aplicacionesActualizadas());
        assertFalse(falso.propago);
        assertFalse(falso.propagoDensidad);
        var g = srv.actualizar(antes, datos("A", 3, "2025-2027", 65000));
        assertEquals(4, g.aplicacionesActualizadas());
        assertTrue(g.densidad() && !g.zona());
        assertTrue(falso.propagoDensidad && !falso.propago);
        g = srv.actualizar(antes, datos("A", 9, "2025-2027", 60000));
        assertTrue(g.zona() && !g.densidad());
        assertTrue(falso.propago && !falso.propagoDensidad);
    }

    @Test
    void eliminarSoloSiNoEstaEnUso() throws Exception {
        srv.eliminar(7);
        assertTrue(falso.eliminado);
        falso.eliminado = false;
        falso.usos = new UsosPrograma(1, 3, 0, 0, 0, 5);
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> srv.eliminar(7));
        assertFalse(falso.eliminado);
        assertEquals("No se puede eliminar: lo sigue 1 lote y 3 actividades de campo registran sus aplicaciones. "
                + "Puede clonarlo para hacer uno nuevo.", e.getMessage());
    }
}
