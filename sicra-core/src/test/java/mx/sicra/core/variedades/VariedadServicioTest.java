package mx.sicra.core.variedades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VariedadServicioTest {

    static final int PINA = 1;
    static final int MAIZ = 2;

    /** Repositorio en memoria: cultivos 1 (PIÑA) y 2 (Maíz). */
    static class EnMemoria implements VariedadRepositorio {
        final Map<Integer, DatosVariedad> datos = new HashMap<>();
        final Map<Integer, UsosVariedad> usos = new HashMap<>();
        final Map<Integer, String> cultivos = Map.of(PINA, "PIÑA", MAIZ, "Maíz");
        final List<String> programasRenombrados = new ArrayList<>();
        int siguiente = 1;

        Variedad aVariedad(int id) {
            DatosVariedad d = datos.get(id);
            return new Variedad(id, d.nombre(), d.idCultivo(), cultivos.get(d.idCultivo()), d.tipo(), d.obtentor(),
                    d.diasAMadurez(), usos.getOrDefault(id, new UsosVariedad(0, 0, 0)).melgas());
        }

        @Override public List<Variedad> listar(Integer idCultivo) {
            return datos.keySet().stream().map(this::aVariedad)
                    .filter(v -> idCultivo == null || v.idCultivo() == idCultivo).toList();
        }
        @Override public Optional<Variedad> buscar(int id) {
            return datos.containsKey(id) ? Optional.of(aVariedad(id)) : Optional.empty();
        }
        @Override public Optional<Variedad> buscarPorNombre(int idCultivo, String nombre) {
            return listar(idCultivo).stream().filter(v -> v.nombre().equalsIgnoreCase(nombre)).findFirst();
        }
        @Override public boolean existeCultivo(int idCultivo) { return cultivos.containsKey(idCultivo); }
        @Override public int insertar(DatosVariedad d) { datos.put(siguiente, d); return siguiente++; }
        @Override public void actualizar(int id, DatosVariedad d) {
            if (!datos.get(id).nombre().equals(d.nombre())) {
                programasRenombrados.add(datos.get(id).nombre() + "→" + d.nombre());
            }
            datos.put(id, d);
        }
        @Override public UsosVariedad usos(int id) { return usos.getOrDefault(id, new UsosVariedad(0, 0, 0)); }
        @Override public void borrar(int id) { datos.remove(id); }
    }

    EnMemoria repo;
    VariedadServicio servicio;

    @BeforeEach
    void preparar() {
        repo = new EnMemoria();
        servicio = new VariedadServicio(repo);
    }

    static DatosVariedad d(String nombre, int cultivo) {
        return new DatosVariedad(nombre, cultivo, TipoVariedad.VARIEDAD, null, null);
    }

    @Test
    void normalizaNombreYObtentor() {
        DatosVariedad v = VariedadServicio.validar(new DatosVariedad("  md   2 ", PINA, TipoVariedad.CLON,
                "   ", 540));
        assertEquals("MD 2", v.nombre());
        assertNull(v.obtentor());                    // vacío = sin obtentor
        assertEquals(540, v.diasAMadurez());
    }

    @Test
    void validacionesConMensaje() {
        assertTrue(assertThrows(ErrorNegocio.class, () -> VariedadServicio.validar(d(" ", PINA)))
                .getMessage().contains("nombre"));
        assertThrows(ErrorNegocio.class, () -> VariedadServicio.validar(d("X".repeat(46), PINA)));
        assertTrue(assertThrows(ErrorNegocio.class, () -> VariedadServicio.validar(d("MD2", 0)))
                .getMessage().contains("cultivo"));
        assertThrows(ErrorNegocio.class, () -> VariedadServicio.validar(
                new DatosVariedad("MD2", PINA, null, null, null)));
        assertThrows(ErrorNegocio.class, () -> VariedadServicio.validar(
                new DatosVariedad("MD2", PINA, TipoVariedad.VARIEDAD, "O".repeat(81), null)));
        assertTrue(assertThrows(ErrorNegocio.class, () -> VariedadServicio.validar(
                new DatosVariedad("MD2", PINA, TipoVariedad.VARIEDAD, null, 0))).getMessage().contains("días"));
        assertThrows(ErrorNegocio.class, () -> VariedadServicio.validar(
                new DatosVariedad("MD2", PINA, TipoVariedad.VARIEDAD, null, 2001)));
    }

    @Test
    void elNombreEsUnicoDentroDelCultivoNoEntreCultivos() throws Exception {
        servicio.crear(d("MD2", PINA));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.crear(d("md2", PINA)));
        assertEquals("Ya existe la variedad MD2 en PIÑA.", e.getMessage());
        assertEquals("MD2", servicio.crear(d("MD2", MAIZ)).nombre());    // otro cultivo: permitido
    }

    @Test
    void cultivoInexistenteSeRechaza() {
        assertThrows(ErrorNegocio.class, () -> servicio.crear(d("X", 99)));
    }

    @Test
    void renombrarAvisaAlRepositorioYNoChocaConOtra() throws Exception {
        int md2 = servicio.crear(d("MD2", PINA)).id();
        servicio.crear(d("CAYENA LISA", PINA));
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(md2, d("cayena lisa", PINA)));
        assertEquals("MD-2", servicio.actualizar(md2, d("md-2", PINA)).nombre());
        assertEquals(List.of("MD2→MD-2"), repo.programasRenombrados);
        servicio.actualizar(md2, d("MD-2", PINA));                         // sin cambios: no toca nada
        assertEquals(1, repo.programasRenombrados.size());
    }

    @Test
    void elCultivoSoloCambiaSiNingunaMelgaNiEtapaLaUsa() throws Exception {
        int libre = servicio.crear(d("PRUEBA", PINA)).id();
        assertEquals(MAIZ, servicio.actualizar(libre, d("PRUEBA", MAIZ)).idCultivo());

        int usada = servicio.crear(d("MD2", PINA)).id();
        repo.usos.put(usada, new UsosVariedad(347, 2, 40));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.actualizar(usada, d("MD2", MAIZ)));
        assertEquals("No se puede cambiar el cultivo de MD2: la usan 347 melgas y 2 etapas fenológicas.",
                e.getMessage());
        // con solo programas (texto libre) el cultivo sí puede corregirse
        repo.usos.put(usada, new UsosVariedad(0, 0, 40));
        assertEquals(MAIZ, servicio.actualizar(usada, d("MD2", MAIZ)).idCultivo());
    }

    @Test
    void soloSeBorraSiNadieLaUsa() throws Exception {
        int id = servicio.crear(d("MD2", PINA)).id();
        repo.usos.put(id, new UsosVariedad(0, 0, 3));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.borrar(id));
        assertEquals("No se puede borrar la variedad MD2: la usan 3 programas nutricionales.", e.getMessage());
        repo.usos.remove(id);
        servicio.borrar(id);
        assertTrue(servicio.listar(null).isEmpty());
        servicio.borrar(id);                                               // ya no existe: sin error
    }

    @Test
    void editarUnaQueYaNoExiste() {
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(42, d("X", PINA)));
    }
}
