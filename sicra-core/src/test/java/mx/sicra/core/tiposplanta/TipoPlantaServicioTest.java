package mx.sicra.core.tiposplanta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TipoPlantaServicioTest {

    static final int PINA = 1;
    static final int MAIZ = 2;      // existe, pero NO requiere tipo de planta
    static final int BANANO = 3;

    /** Repositorio en memoria: PIÑA y Banano requieren tipo de planta; Maíz no. */
    static class EnMemoria implements TipoPlantaRepositorio {
        final Map<Integer, DatosTipoPlanta> datos = new HashMap<>();
        final Map<Integer, Integer> melgas = new HashMap<>();
        final Map<Integer, String> cultivos = Map.of(PINA, "PIÑA", MAIZ, "Maíz", BANANO, "Banano");
        final Set<Integer> conTipoPlanta = Set.of(PINA, BANANO);
        int siguiente = 1;
        int actualizaciones;

        TipoPlanta aTipo(int id) {
            DatosTipoPlanta d = datos.get(id);
            return new TipoPlanta(id, d.nombre(), d.idCultivo(), cultivos.get(d.idCultivo()), d.pesoMedio(),
                    melgas.getOrDefault(id, 0));
        }

        @Override public List<TipoPlanta> listar(Integer idCultivo) {
            return datos.keySet().stream().map(this::aTipo)
                    .filter(t -> idCultivo == null || t.idCultivo() == idCultivo).toList();
        }
        @Override public Optional<TipoPlanta> buscar(int id) {
            return datos.containsKey(id) ? Optional.of(aTipo(id)) : Optional.empty();
        }
        @Override public Optional<TipoPlanta> buscarPorNombre(int idCultivo, String nombre) {
            return listar(idCultivo).stream().filter(t -> t.nombre().equalsIgnoreCase(nombre)).findFirst();
        }
        @Override public boolean cultivoAdmiteTipoPlanta(int idCultivo) { return conTipoPlanta.contains(idCultivo); }
        @Override public int insertar(DatosTipoPlanta d) { datos.put(siguiente, d); return siguiente++; }
        @Override public void actualizar(int id, DatosTipoPlanta d) { datos.put(id, d); actualizaciones++; }
        @Override public int melgas(int id) { return melgas.getOrDefault(id, 0); }
        @Override public void borrar(int id) { datos.remove(id); }
    }

    EnMemoria repo;
    TipoPlantaServicio servicio;

    @BeforeEach
    void preparar() {
        repo = new EnMemoria();
        servicio = new TipoPlantaServicio(repo);
    }

    static DatosTipoPlanta d(String nombre, int cultivo, Double peso) {
        return new DatosTipoPlanta(nombre, cultivo, peso);
    }

    @Test
    void normalizaNombreYRedondeaPeso() {
        DatosTipoPlanta t = TipoPlantaServicio.validar(d("  clavo   chico ", PINA, 412.346));
        assertEquals("CLAVO CHICO", t.nombre());
        assertEquals(412.35, t.pesoMedio());
        assertEquals("PLÁNTULA DE VIVERO", TipoPlantaServicio.normalizarNombre("Plántula de vivero"));
    }

    @Test
    void pesoVacioEsValido() {
        assertNull(TipoPlantaServicio.validar(d("CORONA", PINA, null)).pesoMedio());
    }

    @Test
    void rechazaPesoCeroNegativoOEnorme() {
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d("CORONA", PINA, 0.0)));
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d("CORONA", PINA, -5.0)));
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d("CORONA", PINA, 100_000.0)));
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d("CORONA", PINA, Double.NaN)));
        assertEquals(99_999.99, TipoPlantaServicio.validar(d("CORONA", PINA, 99_999.99)).pesoMedio());
    }

    @Test
    void rechazaNombreVacioLargoOSinCultivo() {
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d("   ", PINA, null)));
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d(null, PINA, null)));
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d("X".repeat(46), PINA, null)));
        assertEquals(45, TipoPlantaServicio.validar(d("X".repeat(45), PINA, null)).nombre().length());
        assertThrows(ErrorNegocio.class, () -> TipoPlantaServicio.validar(d("CORONA", 0, null)));
    }

    @Test
    void creaEnMayusculas() throws Exception {
        TipoPlanta t = servicio.crear(d("hijo de agua", BANANO, 850.0));
        assertEquals("HIJO DE AGUA", t.nombre());
        assertEquals("Banano", t.cultivo());
        assertEquals(850.0, t.pesoMedio());
    }

    @Test
    void noCreaEnCultivoSinTipoDePlantaNiInexistente() {
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.crear(d("SEMILLA", MAIZ, null)));
        assertTrue(e.getMessage().contains("no usa tipo de planta"), e.getMessage());
        assertThrows(ErrorNegocio.class, () -> servicio.crear(d("SEMILLA", 99, null)));
    }

    @Test
    void nombreUnicoPorCultivoSinDistinguirMayusculas() throws Exception {
        servicio.crear(d("CLAVO CHICO", PINA, null));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.crear(d("clavo chico", PINA, null)));
        assertTrue(e.getMessage().contains("PIÑA"), e.getMessage());
        servicio.crear(d("CLAVO CHICO", BANANO, null));    // en otro cultivo sí
    }

    @Test
    void renombrarAUnoExistenteFalla() throws Exception {
        servicio.crear(d("GALLO CHICO", PINA, null));
        TipoPlanta otro = servicio.crear(d("GALLO GRANDE", PINA, null));
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(otro.id(), d("Gallo Chico", PINA, null)));
    }

    @Test
    void editarSoloElPesoConservaElNombre() throws Exception {
        TipoPlanta t = servicio.crear(d("CORONA CHICA", PINA, null));
        TipoPlanta e = servicio.actualizar(t.id(), d("corona chica", PINA, 180.5));
        assertEquals("CORONA CHICA", e.nombre());
        assertEquals(180.5, e.pesoMedio());
    }

    @Test
    void sinCambiosNoEscribe() throws Exception {
        TipoPlanta t = servicio.crear(d("CORONA", PINA, 200.0));
        assertSame(t.getClass(), servicio.actualizar(t.id(), d(" corona ", PINA, 200.0)).getClass());
        assertEquals(0, repo.actualizaciones);
    }

    @Test
    void cambiarCultivoSoloSinMelgas() throws Exception {
        TipoPlanta t = servicio.crear(d("HIJUELO", PINA, null));
        assertEquals(BANANO, servicio.actualizar(t.id(), d("HIJUELO", BANANO, null)).idCultivo());

        repo.melgas.put(t.id(), 26);
        ErrorNegocio e = assertThrows(ErrorNegocio.class,
                () -> servicio.actualizar(t.id(), d("HIJUELO", PINA, null)));
        assertTrue(e.getMessage().contains("26 melgas"), e.getMessage());
        // con melgas se puede corregir el nombre y el peso, sin mover el cultivo
        assertEquals("HIJUELO GRANDE", servicio.actualizar(t.id(), d("HIJUELO GRANDE", BANANO, 900.0)).nombre());
    }

    @Test
    void noCambiaACultivoSinTipoDePlanta() throws Exception {
        TipoPlanta t = servicio.crear(d("HIJUELO", PINA, null));
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(t.id(), d("HIJUELO", MAIZ, null)));
    }

    @Test
    void borrarSoloSinMelgas() throws Exception {
        TipoPlanta usado = servicio.crear(d("CLAVO MEDIANO", PINA, null));
        repo.melgas.put(usado.id(), 1);
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.borrar(usado.id()));
        assertTrue(e.getMessage().contains("1 melga."), e.getMessage());

        TipoPlanta libre = servicio.crear(d("DE RAIZ GRANDE", PINA, null));
        servicio.borrar(libre.id());
        assertTrue(repo.buscar(libre.id()).isEmpty());
        servicio.borrar(libre.id());    // ya no existe: no falla
    }

    @Test
    void editarUnoBorradoAvisa() {
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(77, d("X", PINA, null)));
    }
}
