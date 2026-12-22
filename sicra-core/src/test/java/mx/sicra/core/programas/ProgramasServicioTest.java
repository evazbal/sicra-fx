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
        int actividades;
        boolean quitada, movida;
        public int crearAplicacion(int e, DatosAplicacion d, List<RenglonDiseno> i) { return 60; }
        public boolean actualizarAplicacion(int id, DatosAplicacion d, List<RenglonDiseno> i) { return actividades == 0; }
        public int clonarAplicacion(int id, int e) { return 61; }
        public int actividadesDeAplicacion(int id) { return actividades; }
        int melgas;
        public int melgasAsignadas(int id) { return melgas; }
        public boolean quitarAplicacionDelPrograma(int id) { quitada = true; return true; }
        public boolean moverAplicacion(int id, int p, int z, int d) { movida = true; return true; }
        public Optional<LotePrograma> loteDelPrograma(int p) { return Optional.empty(); }
        public List<MelgaDestino> melgasDestino(int l, int a) { return List.of(); }
        public void guardarDestino(int a, DestinoAplicacion m, List<Integer> ids) { }
        public List<AplicacionParaReporte> aplicacionesParaReporte(int e) { return List.of(); }
        public List<AreaAplicacion> areasDelPrograma(int p) {
            return List.of(new AreaAplicacion(1, "A", null, DestinoAplicacion.TODO_LOTE, 0),
                    new AreaAplicacion(2, "B", null, DestinoAplicacion.ALGUNAS_MELGAS, 2),
                    new AreaAplicacion(3, "C", null, DestinoAplicacion.ALGUNAS_MELGAS, 0),
                    new AreaAplicacion(4, "D", null, DestinoAplicacion.SIN_DEFINIR, 5));
        }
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

    static DatosAplicacion app(String desc, int zona, java.time.LocalDate fecha, String obs) {
        return new DatosAplicacion(7, zona, desc, fecha, 200, 60000, true, " ", obs);
    }

    @Test
    void validarAplicacionNormalizaYExige() {
        var hoy = java.time.LocalDate.of(2026, 12, 21);
        List<RenglonDiseno> uno = List.of(renglon(1, "NUTRIENTE", 10, KNO3));
        DatosAplicacion v = ProgramasServicio.validarAplicacion(app("  drench   arranque ", 3, hoy, "  "), uno);
        assertEquals("DRENCH ARRANQUE", v.descripcion());
        assertNull(v.observaciones());
        assertNull(v.etapaObjetivo());
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validarAplicacion(app(" ", 3, hoy, null), uno));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validarAplicacion(app("A", 0, hoy, null), uno));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validarAplicacion(app("A", 3, null, null), uno));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validarAplicacion(app("A", 3, hoy, null), List.of()));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validarAplicacion(app("A", 3, hoy, null),
                List.of(renglon(1, "NUTRIENTE", 0, KNO3))));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validarAplicacion(app("A", 3, hoy, null),
                List.of(renglon(1, "NUTRIENTE", 1, KNO3), renglon(1, "NUTRIENTE", 2, KNO3))));
        assertThrows(ErrorNegocio.class, () -> ProgramasServicio.validarAplicacion(app("A", 3, hoy, "x".repeat(301)),
                uno));
    }

    @Test
    void usadaEnCampoNoSeQuitaNiSeMueveYSoloGuardaEncabezado() throws Exception {
        var hoy = java.time.LocalDate.of(2026, 12, 21);
        List<RenglonDiseno> uno = List.of(renglon(1, "NUTRIENTE", 10, KNO3));
        ProgramaListado otro = new ProgramaListado(9, "B", 1, "PIÑA", "2025-2027", 4, "Z4", "", "", 50000);
        assertTrue(srv.actualizarAplicacion(5, app("A", 3, hoy, null), uno).insumosGuardados());
        falso.actividades = 2;
        assertFalse(srv.actualizarAplicacion(5, app("A", 3, hoy, null), uno).insumosGuardados());
        assertThrows(ErrorNegocio.class, () -> srv.quitarAplicacionDelPrograma(5));
        assertThrows(ErrorNegocio.class, () -> srv.moverAplicacion(5, 7, otro));
        assertFalse(falso.quitada || falso.movida);
        falso.actividades = 0;
        assertThrows(ErrorNegocio.class, () -> srv.moverAplicacion(5, 9, otro));   // mismo programa
        srv.moverAplicacion(5, 7, otro);
        srv.quitarAplicacionDelPrograma(5);
        assertTrue(falso.quitada && falso.movida);
        assertThrows(ErrorNegocio.class, () -> srv.guardarDestino(5, DestinoAplicacion.ALGUNAS_MELGAS, List.of()));
        // asignada a melgas concretas: tampoco sale del programa
        falso.quitada = falso.movida = false;
        falso.melgas = 3;
        assertThrows(ErrorNegocio.class, () -> srv.quitarAplicacionDelPrograma(5));
        assertThrows(ErrorNegocio.class, () -> srv.moverAplicacion(5, 7, otro));
        assertFalse(falso.quitada || falso.movida);
    }

    @Test
    void areaSinDefinirComoProgNutUI() throws Exception {
        // Sin definir = SIN_DEFINIR, o ALGUNAS_MELGAS sin ninguna marcada; TODO_LOTE siempre definida.
        assertEquals(List.of(3, 4), srv.sinArea(9).stream().map(AreaAplicacion::idAplicacion).toList());
        assertEquals("2 melgas", srv.areasDelPrograma(9).get(1).texto());
        assertEquals("Sin definir", srv.areasDelPrograma(9).get(3).texto());
    }
}
