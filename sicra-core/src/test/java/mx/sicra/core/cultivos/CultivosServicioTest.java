package mx.sicra.core.cultivos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Reglas del Catálogo de cultivos, con un repositorio en memoria. */
class CultivosServicioTest {

    static final GrupoCultivo PINA = new GrupoCultivo(1, "PINA", "Piña", true, false, true, true);
    static final GrupoCultivo GRANOS = new GrupoCultivo(2, "GRANOS", "Granos", false, false, false, true);
    static final GrupoCultivo VIEJO = new GrupoCultivo(9, "VIEJO", "Viejo", false, false, true, false);

    /** Repositorio en memoria: activo y usos por id. */
    static class EnMemoria implements CultivosRepositorio {
        final Map<Integer, DatosCultivo> datos = new LinkedHashMap<>();
        final Map<Integer, Boolean> activos = new LinkedHashMap<>();
        final Map<Integer, List<UsoCultivo>> usos = new LinkedHashMap<>();
        int escrituras;
        int siguiente = 1;

        @Override public List<GrupoCultivo> grupos() { return List.of(PINA, GRANOS, VIEJO); }
        @Override public List<FichaCultivo> listar() {
            List<FichaCultivo> l = new ArrayList<>();
            datos.keySet().forEach(id -> l.add(ficha(id)));
            return l;
        }
        FichaCultivo ficha(int id) {
            DatosCultivo d = datos.get(id);
            GrupoCultivo g = grupos().stream().filter(x -> x.id() == d.idGrupo()).findFirst().orElseThrow();
            return new FichaCultivo(id, d, g, activos.get(id), usos.getOrDefault(id, List.of()));
        }
        @Override public Optional<FichaCultivo> buscar(int id) { return datos.containsKey(id) ? Optional.of(ficha(id)) : Optional.empty(); }
        @Override public Optional<FichaCultivo> buscarPorNombre(String n) {
            return datos.entrySet().stream().filter(e -> e.getValue().nombre().equalsIgnoreCase(n.trim()))
                    .map(e -> ficha(e.getKey())).findFirst();
        }
        @Override public int insertar(DatosCultivo d) { escrituras++; datos.put(siguiente, d); activos.put(siguiente, true); return siguiente++; }
        @Override public void actualizar(int id, DatosCultivo d) { escrituras++; datos.put(id, d); }
        @Override public void cambiarActivo(int id, boolean a) { escrituras++; activos.put(id, a); }
        @Override public void borrar(int id) { escrituras++; datos.remove(id); activos.remove(id); }
    }

    EnMemoria repo;
    CultivosServicio s;

    static DatosCultivo d(String nombre, int grupo) {
        return new DatosCultivo(nombre, null, grupo, false, ReferenciaCE.VACIA);
    }

    static ReferenciaCE ce(String fMin, String fMax, String fMaxima) {
        return new ReferenciaCE(n(fMin), n(fMax), n(fMaxima), null, null, null, null, null, null, null);
    }

    static BigDecimal n(String s) {
        return s == null ? null : new BigDecimal(s);
    }

    @BeforeEach
    void preparar() {
        repo = new EnMemoria();
        s = new CultivosServicio(repo);
    }

    @Test
    void validarNormalizaYExigeNombreYGrupo() {
        DatosCultivo v = CultivosServicio.validar(new DatosCultivo("  maíz   dulce ", "  Zea   mays ", 2, true,
                new ReferenciaCE(null, null, null, null, null, null, "  ", "", null, null)));
        assertEquals("MAÍZ DULCE", v.nombre());
        assertEquals("Zea mays", v.nombreCientifico());
        assertSame(ReferenciaCE.VACIA, v.ce());                 // solo blancos → sin referencia
        assertEquals("Escriba el nombre del cultivo.", assertThrows(ErrorNegocio.class,
                () -> CultivosServicio.validar(d("  ", 2))).getMessage());
        assertEquals("Elija el grupo del cultivo.", assertThrows(ErrorNegocio.class,
                () -> CultivosServicio.validar(d("CHILE", 0))).getMessage());
    }

    @Test
    void referenciaCeExigeRangoCoherente() {
        ReferenciaCE r = CultivosServicio.validarCE(ce("10", "15.005", "30"));
        assertEquals(new BigDecimal("15.01"), r.foliarMax());
        assertEquals("CE foliar: capture el rango óptimo completo (mínimo y máximo).",
                assertThrows(ErrorNegocio.class, () -> CultivosServicio.validarCE(ce("10", null, null))).getMessage());
        assertEquals("CE foliar: el óptimo mínimo (16.00) no puede ser mayor que el óptimo máximo (15.00).",
                assertThrows(ErrorNegocio.class, () -> CultivosServicio.validarCE(ce("16", "15", null))).getMessage());
        assertEquals("CE foliar: la máxima tolerable (12.00) no puede ser menor que el óptimo máximo (15.00).",
                assertThrows(ErrorNegocio.class, () -> CultivosServicio.validarCE(ce("10", "15", "12"))).getMessage());
        assertTrue(assertThrows(ErrorNegocio.class, () -> CultivosServicio.validarCE(ce("-1", "2", null)))
                .getMessage().contains("entre 0 y 9,999.99"));
        assertNull(CultivosServicio.validarCE(ce(null, null, "30")).foliarMin());   // solo la máxima: válido
    }

    @Test
    void crearUnicoYGrupoActivo() throws Exception {
        FichaCultivo m = s.crear(d("maíz", 2));
        assertEquals("MAÍZ", m.nombre());
        assertEquals("Ya existe el cultivo MAÍZ.", assertThrows(ErrorNegocio.class, () -> s.crear(d(" MAÍZ ", 1))).getMessage());
        s.darDeBaja(m.id());
        assertEquals("Ya existe el cultivo MAÍZ (dado de baja: puede reactivarlo).",
                assertThrows(ErrorNegocio.class, () -> s.crear(d("maíz", 2))).getMessage());
        assertEquals("El grupo Viejo está inactivo: elija otro.",
                assertThrows(ErrorNegocio.class, () -> s.crear(d("SORGO", 9))).getMessage());
    }

    @Test
    void actualizarGrupoFijoYSinCambiosNoEscribe() throws Exception {
        FichaCultivo m = s.crear(d("MAIZ", 2));
        int antes = repo.escrituras;
        s.actualizar(m.id(), d(" maiz ", 2));
        assertEquals(antes, repo.escrituras);
        assertTrue(assertThrows(ErrorNegocio.class, () -> s.actualizar(m.id(), d("MAIZ", 1)))
                .getMessage().startsWith("El grupo de MAIZ no se cambia"));
        FichaCultivo c = s.actualizar(m.id(), new DatosCultivo("MAIZ", "Zea mays", 2, false, ce("1", "2", "3")));
        assertEquals("Zea mays", c.datos().nombreCientifico());
        assertEquals(new BigDecimal("3.00"), c.datos().ce().foliarMaxima());
    }

    @Test
    void eliminarSoloSinUsosYDiceCuales() throws Exception {
        FichaCultivo m = s.crear(d("MAIZ", 2));
        FichaCultivo l = s.crear(d("LIMON", 1));
        repo.usos.put(m.id(), List.of(new UsoCultivo("lotes", "lote", "lotes", 3), new UsoCultivo("variedades", "variedad", "variedades", 2),
                new UsoCultivo("cat_protocolos_nutricion", "protocolo nutricional", "protocolos nutricionales", 1)));
        assertEquals("No se puede eliminar MAIZ: lo usan 3 lotes, 2 variedades y 1 protocolo nutricional. "
                + "Dele de baja: deja de ofrecerse al registrar lotes y conserva su información.",
                assertThrows(ErrorNegocio.class, () -> s.eliminar(m.id())).getMessage());
        s.eliminar(l.id());
        assertFalse(repo.datos.containsKey(l.id()));
        assertFalse(s.darDeBaja(m.id()).activo());
        assertTrue(s.reactivar(m.id()).activo());
    }
}
