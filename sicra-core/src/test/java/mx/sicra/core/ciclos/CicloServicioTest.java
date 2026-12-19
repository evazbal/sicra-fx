package mx.sicra.core.ciclos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Reglas de {@link CicloServicio} con un repositorio en memoria (sin base de datos). */
class CicloServicioTest {

    /** Repositorio en memoria: suficiente para probar las reglas. */
    static class EnMemoria implements CicloRepositorio {
        final Map<Integer, String> ciclos = new HashMap<>();
        final Map<Integer, UsosCiclo> usos = new HashMap<>();
        int siguiente = 1;

        @Override public List<Ciclo> listar() {
            List<Ciclo> l = new ArrayList<>();
            ciclos.forEach((id, n) -> l.add(Ciclo.nuevo(id, n)));
            l.sort(Comparator.comparing(Ciclo::nombre).reversed());
            return l;
        }
        @Override public Optional<Ciclo> buscar(int id) {
            return Optional.ofNullable(ciclos.get(id)).map(n -> Ciclo.nuevo(id, n));
        }
        @Override public Optional<Ciclo> buscarPorNombre(String nombre) {
            return ciclos.entrySet().stream().filter(e -> e.getValue().equals(nombre)).findFirst()
                    .map(e -> Ciclo.nuevo(e.getKey(), e.getValue()));
        }
        @Override public int insertar(String nombre) { ciclos.put(siguiente, nombre); return siguiente++; }
        @Override public void renombrar(int id, String n) { ciclos.put(id, n); }
        @Override public UsosCiclo usos(int id) { return usos.getOrDefault(id, new UsosCiclo(0, 0, 0, 0, 0)); }
        @Override public void borrar(int id) { ciclos.remove(id); }
    }

    EnMemoria repo;
    CicloServicio servicio;

    @BeforeEach
    void preparar() {
        repo = new EnMemoria();
        servicio = new CicloServicio(repo);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-2027", "2025-2027", " 2026 - 2027 ", "2000-2001", "2099-2101"})
    void aceptaCiclosDeUnoODosAnios(String nombre) {
        assertEquals(CicloServicio.normalizar(nombre), CicloServicio.validarNombre(nombre));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "2026", "2026-27", "26-27", "2026/2027", "2026-2026", "2026-2029",
            "2027-2026", "1999-2000", "2100-2101", "abcd-efgh", "2026-2027x"})
    void rechazaFormatosYAniosInvalidos(String nombre) {
        assertThrows(ErrorNegocio.class, () -> CicloServicio.validarNombre(nombre));
    }

    @Test
    void elMensajeSugiereLosAniosValidos() {
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> CicloServicio.validarNombre("2025-2030"));
        assertTrue(e.getMessage().contains("2025-2026") && e.getMessage().contains("2025-2027"), e.getMessage());
    }

    @Test
    void creaYNoPermiteDuplicados() throws Exception {
        Ciclo c = servicio.crear(" 2026-2027 ");
        assertEquals("2026-2027", c.nombre());
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.crear("2026-2027"));
        assertEquals("El ciclo 2026-2027 ya existe.", e.getMessage());
    }

    @Test
    void renombraValidandoYSinChocarConOtro() throws Exception {
        int a = servicio.crear("2025-2026").id();
        servicio.crear("2026-2027");
        assertEquals("2025-2027", servicio.renombrar(a, "2025-2027").nombre());
        assertEquals("2025-2027", servicio.renombrar(a, "2025-2027").nombre()); // mismo nombre: sin cambios
        assertThrows(ErrorNegocio.class, () -> servicio.renombrar(a, "2026-2027"));
        assertThrows(ErrorNegocio.class, () -> servicio.renombrar(a, "2025-2030"));
        assertThrows(ErrorNegocio.class, () -> servicio.renombrar(999, "2030-2031"));
    }

    @Test
    void noBorraUnCicloEnUsoYDiceQuienLoUsa() throws Exception {
        int id = servicio.crear("2025-2027").id();
        repo.usos.put(id, new UsosCiclo(12, 1, 0, 2, 3));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.borrar(id));
        assertEquals("No se puede borrar el ciclo 2025-2027: lo usan 12 lotes, 1 salida de almacén, "
                + "2 programas nutricionales y 3 análisis.", e.getMessage());
        assertTrue(repo.ciclos.containsKey(id));
    }

    @Test
    void borraUnCicloLibreYToleraUnoInexistente() throws Exception {
        int id = servicio.crear("2030-2031").id();
        servicio.borrar(id);
        assertTrue(repo.ciclos.isEmpty());
        servicio.borrar(id); // ya no existe: no falla
    }
}
