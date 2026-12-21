package mx.sicra.core.programas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.nutricion.CalculadoraAplicacion;
import mx.sicra.core.nutricion.Composicion;
import mx.sicra.core.nutricion.RangosBalance;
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
    }

    final ProgramasServicio srv = new ProgramasServicio(new Falso());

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
}
