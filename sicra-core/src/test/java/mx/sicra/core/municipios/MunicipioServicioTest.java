package mx.sicra.core.municipios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MunicipioServicioTest {

    static final int VER = 30;
    static final int OAX = 20;
    static final int QROO = 23;

    /** Repositorio en memoria con 3 estados; compara nombres sin mayúsculas ni acentos, como la columna. */
    static class EnMemoria implements MunicipioRepositorio {
        final Map<Integer, DatosMunicipio> datos = new HashMap<>();
        final Map<Integer, UsosMunicipio> usos = new HashMap<>();
        final Map<Integer, Estado> estados = Map.of(VER, new Estado(VER, "Veracruz", "Ver."),
                OAX, new Estado(OAX, "Oaxaca", "Oax."), QROO, new Estado(QROO, "Quintana Roo", "Q. Roo"));
        int siguiente = 1;
        int actualizaciones;

        Municipio aMunicipio(int id) {
            DatosMunicipio d = datos.get(id);
            Estado e = estados.get(d.idEstado());
            return new Municipio(id, d.nombre(), e == null ? null : e.id(), e == null ? null : e.nombre(),
                    e == null ? null : e.abreviatura(), usos.getOrDefault(id, UsosMunicipio.NINGUNO));
        }

        static String sinAcentos(String s) {
            return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        }

        @Override public List<Municipio> listar() { return datos.keySet().stream().map(this::aMunicipio).toList(); }
        @Override public Optional<Municipio> buscar(int id) {
            return datos.containsKey(id) ? Optional.of(aMunicipio(id)) : Optional.empty();
        }
        @Override public Optional<Municipio> buscarPorNombre(int idEstado, String nombre) {
            return listar().stream().filter(m -> m.idEstado() != null && m.idEstado() == idEstado
                    && sinAcentos(m.nombre()).equalsIgnoreCase(sinAcentos(nombre))).findFirst();
        }
        @Override public List<Estado> estados() { return List.copyOf(estados.values()); }
        @Override public boolean existeEstado(int idEstado) { return estados.containsKey(idEstado); }
        @Override public int insertar(DatosMunicipio d) { datos.put(siguiente, d); return siguiente++; }
        @Override public void actualizar(int id, DatosMunicipio d) { datos.put(id, d); actualizaciones++; }
        @Override public UsosMunicipio usos(int id) { return usos.getOrDefault(id, UsosMunicipio.NINGUNO); }
        @Override public void borrar(int id) { datos.remove(id); }
    }

    EnMemoria repo;
    MunicipioServicio servicio;

    @BeforeEach
    void preparar() {
        repo = new EnMemoria();
        servicio = new MunicipioServicio(repo);
    }

    static DatosMunicipio d(String nombre, int estado) {
        return new DatosMunicipio(nombre, estado);
    }

    @Test
    void normalizaElNombre() {
        assertEquals("SAN ANDRÉS TUXTLA", MunicipioServicio.validar(d("  san andrés   tuxtla ", VER)).nombre());
    }

    @Test
    void rechazaNombreVacioLargoOSinEstado() {
        assertThrows(ErrorNegocio.class, () -> MunicipioServicio.validar(d("  ", VER)));
        assertThrows(ErrorNegocio.class, () -> MunicipioServicio.validar(d(null, VER)));
        assertThrows(ErrorNegocio.class, () -> MunicipioServicio.validar(d("X".repeat(81), VER)));
        assertEquals(80, MunicipioServicio.validar(d("X".repeat(80), VER)).nombre().length());
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> MunicipioServicio.validar(d("ISLA", 0)));
        assertEquals("Elija el estado del municipio.", e.getMessage());
    }

    @Test
    void creaConEstadoYNombreCompleto() throws Exception {
        Municipio m = servicio.crear(d("isla", VER));
        assertEquals("ISLA", m.nombre());
        assertEquals("Veracruz", m.estado());
        assertEquals("ISLA, Ver.", m.nombreCompleto());
    }

    @Test
    void noCreaConEstadoInexistente() {
        assertThrows(ErrorNegocio.class, () -> servicio.crear(d("ISLA", 99)));
    }

    @Test
    void unicoPorNombreYEstadoSinAcentos() throws Exception {
        servicio.crear(d("BENITO JUÁREZ", QROO));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.crear(d("benito juarez", QROO)));
        assertTrue(e.getMessage().contains("Quintana Roo"), e.getMessage());
        servicio.crear(d("BENITO JUÁREZ", VER));        // homónimo en otro estado: sí
    }

    @Test
    void editarElPropioNoEsRepetidoYSinCambiosNoEscribe() throws Exception {
        Municipio m = servicio.crear(d("PLAYA VICENTE", VER));
        servicio.actualizar(m.id(), d(" playa vicente ", VER));
        assertEquals(0, repo.actualizaciones);
        assertEquals("LOMA BONITA", servicio.actualizar(m.id(), d("loma bonita", OAX)).nombre());
        assertEquals(1, repo.actualizaciones);
    }

    @Test
    void renombrarAUnoExistenteFalla() throws Exception {
        servicio.crear(d("ISLA", VER));
        Municipio otro = servicio.crear(d("JUAN RODRIGUEZ CLARA", VER));
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(otro.id(), d("Isla", VER)));
    }

    @Test
    void sinEstadoPreviaObligaAElegirloAlEditar() throws Exception {
        repo.datos.put(50, d("HUEYAPAN DE OCAMPO", 0));     // anterior a V237: sin estado
        Municipio viejo = repo.buscar(50).orElseThrow();
        assertEquals("HUEYAPAN DE OCAMPO", viejo.nombreCompleto());
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(50, d("HUEYAPAN DE OCAMPO", 0)));
        assertEquals("Veracruz", servicio.actualizar(50, d("HUEYAPAN DE OCAMPO", VER)).estado());
    }

    @Test
    void borrarSoloSinUsos() throws Exception {
        Municipio usado = servicio.crear(d("ISLA", VER));
        repo.usos.put(usado.id(), new UsosMunicipio(19, 32, 2, 1));
        ErrorNegocio e = assertThrows(ErrorNegocio.class, () -> servicio.borrar(usado.id()));
        assertEquals("No se puede borrar ISLA, Ver.: lo usan 19 predios, 32 empleados, 2 contratos de renta "
                + "y 1 estación climática.", e.getMessage());

        Municipio libre = servicio.crear(d("SAN ANDRES TUXTLA", VER));
        servicio.borrar(libre.id());
        assertTrue(repo.buscar(libre.id()).isEmpty());
        servicio.borrar(libre.id());    // ya no existe: no falla
    }

    @Test
    void editarUnoBorradoAvisa() {
        assertThrows(ErrorNegocio.class, () -> servicio.actualizar(77, d("X", VER)));
    }
}
