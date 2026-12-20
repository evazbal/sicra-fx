package mx.sicra.core.personal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de {@link CatalogoPersonalServicio} con un repositorio en memoria. */
class CatalogoPersonalServicioTest {

    /** Repositorio en memoria: municipio 1 existe; grupos 1 y 2. */
    static class Memoria implements CatalogoPersonalRepositorio {
        final Map<Integer, FichaEmpleado> emp = new LinkedHashMap<>();
        final Map<Integer, String> grupos = new LinkedHashMap<>(Map.of(1, "SOTEAPAN", 2, "HUEYAPAN"));
        final Map<Integer, Integer> participaciones = new LinkedHashMap<>();
        int sig = 100;
        int escrituras;

        FichaEmpleado ficha(int id, DatosEmpleado d, boolean activo) {
            return new FichaEmpleado(id, d.nombre(), d.idMunicipio(), "SOTEAPAN, Ver.", d.localidad(), d.telParticular(),
                    d.telContacto(), d.rfc(), d.curp(), d.idGrupo(), grupos.getOrDefault(d.idGrupo(), ""), activo,
                    participaciones.getOrDefault(id, 0), null);
        }

        public List<FichaEmpleado> listar() { return new ArrayList<>(emp.values()); }
        public Optional<FichaEmpleado> buscar(int id) {
            FichaEmpleado f = emp.get(id);
            return f == null ? Optional.empty() : Optional.of(ficha(id, f.datos(), f.activo()));
        }
        public List<FichaEmpleado> buscarPorNombre(String n) {
            return emp.values().stream().filter(f -> f.nombre().equalsIgnoreCase(n)).toList();
        }
        public int insertar(DatosEmpleado d) { escrituras++; int id = sig++; emp.put(id, ficha(id, d, true)); return id; }
        public void actualizar(int id, DatosEmpleado d) { escrituras++; emp.put(id, ficha(id, d, emp.get(id).activo())); }
        public void cambiarActivo(int id, boolean a) { escrituras++; emp.put(id, ficha(id, emp.get(id).datos(), a)); }
        public void borrar(int id) { escrituras++; emp.remove(id); }
        public boolean existeMunicipio(int id) { return id == 1; }
        ResumenGrupo resumen(int id) {
            long a = emp.values().stream().filter(f -> f.idGrupo() == id && f.activo()).count();
            long b = emp.values().stream().filter(f -> f.idGrupo() == id && !f.activo()).count();
            return new ResumenGrupo(id, grupos.get(id), (int) a, (int) b);
        }
        public List<ResumenGrupo> grupos() { return grupos.keySet().stream().map(this::resumen).toList(); }
        public Optional<ResumenGrupo> buscarGrupo(int id) { return grupos.containsKey(id) ? Optional.of(resumen(id)) : Optional.empty(); }
        public Optional<ResumenGrupo> buscarGrupoPorNombre(String n) {
            return grupos.entrySet().stream().filter(e -> e.getValue().equalsIgnoreCase(n)).map(e -> resumen(e.getKey())).findFirst();
        }
        public int insertarGrupo(String n) { int id = sig++; grupos.put(id, n); return id; }
        public void renombrarGrupo(int id, String n) { grupos.put(id, n); }
        public void borrarGrupo(int id) { grupos.remove(id); }
    }

    final Memoria repo = new Memoria();
    final CatalogoPersonalServicio s = new CatalogoPersonalServicio(repo);

    static DatosEmpleado datos(String nombre) {
        return new DatosEmpleado(nombre, 1, "", null, null, null, null, 1);
    }

    @Test
    void normalizaYValida() {
        DatosEmpleado d = CatalogoPersonalServicio.validar(new DatosEmpleado("  juan   pérez ", 1, "  la   esperanza ",
                "(921) 123-4567", "", " xaxx010101000 ", null, 2));
        assertEquals("JUAN PÉREZ", d.nombre());
        assertEquals("la esperanza", d.localidad());
        assertEquals("9211234567", d.telParticular());
        assertNull(d.telContacto());
        assertEquals("XAXX010101000", d.rfc());
        assertEquals("(921) 123-4567", CatalogoPersonalServicio.formatoTelefono(d.telParticular()));
    }

    @Test
    void obligatoriosYFormatos() {
        assertEquals("Escriba el nombre de la persona.", error(new DatosEmpleado(" ", 1, "", null, null, null, null, 1)));
        assertEquals("Elija el municipio.", error(new DatosEmpleado("A", 0, "", null, null, null, null, 1)));
        assertEquals("Elija el grupo de trabajo.", error(new DatosEmpleado("A", 1, "", null, null, null, null, 0)));
        assertEquals("El teléfono de contacto debe tener 10 dígitos (lleva 7).",
                error(new DatosEmpleado("A", 1, "", null, "123-4567", null, null, 1)));
        assertTrue(error(new DatosEmpleado("A", 1, "", null, null, "ABC123", null, 1)).startsWith("El RFC"));
        assertTrue(error(new DatosEmpleado("A", 1, "", null, null, null, "I", 1)).startsWith("La CURP"));
        // CURP con formato válido (datos ficticios)
        assertEquals("GOLA800101HVZNPN09", CatalogoPersonalServicio.validar(
                new DatosEmpleado("A", 1, "", null, null, null, "gola800101hvznpn09", 1)).curp());
    }

    static String error(DatosEmpleado d) {
        return assertThrows(ErrorNegocio.class, () -> CatalogoPersonalServicio.validar(d)).getMessage();
    }

    @Test
    void altaEdicionYHomonimos() throws Exception {
        FichaEmpleado a = s.crear(datos("fernando cervantes"));
        assertEquals("FERNANDO CERVANTES", a.nombre());
        assertTrue(a.activo());
        assertEquals(List.of(a), s.homonimos(" Fernando  Cervantes ", 0));
        assertTrue(s.homonimos("FERNANDO CERVANTES", a.id()).isEmpty());   // él mismo no cuenta
        int antes = repo.escrituras;
        s.actualizar(a.id(), datos("FERNANDO CERVANTES"));                  // sin cambios: no escribe
        assertEquals(antes, repo.escrituras);
        assertEquals(2, s.actualizar(a.id(), new DatosEmpleado("FERNANDO CERVANTES", 1, "", null, null, null, null, 2)).idGrupo());
        assertEquals("El municipio elegido ya no existe en el catálogo.", assertThrows(ErrorNegocio.class,
                () -> s.crear(new DatosEmpleado("X", 9, "", null, null, null, null, 1))).getMessage());
        assertEquals("El grupo de trabajo elegido ya no existe.", assertThrows(ErrorNegocio.class,
                () -> s.crear(new DatosEmpleado("X", 1, "", null, null, null, null, 9))).getMessage());
    }

    @Test
    void bajaReactivarYEliminar() throws Exception {
        FichaEmpleado a = s.crear(datos("ANA"));
        assertFalse(s.darDeBaja(a.id()).activo());
        assertTrue(s.reactivar(a.id()).activo());
        repo.participaciones.put(a.id(), 3);
        assertEquals("No se puede eliminar a ANA: tiene 3 registros de mano de obra. Dele de baja: deja de aparecer "
                + "en los selectores y conserva su historial.",
                assertThrows(ErrorNegocio.class, () -> s.eliminar(a.id())).getMessage());
        repo.participaciones.remove(a.id());
        s.eliminar(a.id());
        assertTrue(repo.emp.isEmpty());
        s.eliminar(a.id());   // ya no existe: no falla
    }

    @Test
    void grupos() throws Exception {
        ResumenGrupo g = s.crearGrupo("  acarreo   de planta ");
        assertEquals("ACARREO DE PLANTA", g.nombre());
        assertEquals("Ya existe el grupo HUEYAPAN.", assertThrows(ErrorNegocio.class, () -> s.crearGrupo("hueyapan")).getMessage());
        assertEquals("Ya existe el grupo SOTEAPAN.",
                assertThrows(ErrorNegocio.class, () -> s.renombrarGrupo(g.id(), "soteapan")).getMessage());
        assertEquals("ACARREO", s.renombrarGrupo(g.id(), "acarreo").nombre());
        s.crear(datos("BETO"));                                             // en el grupo 1
        s.darDeBaja(repo.emp.keySet().iterator().next());
        assertEquals("No se puede eliminar el grupo SOTEAPAN: tiene 1 persona (activas o de baja). "
                + "Cámbielas de grupo primero.", assertThrows(ErrorNegocio.class, () -> s.eliminarGrupo(1)).getMessage());
        s.eliminarGrupo(g.id());
        assertFalse(repo.grupos.containsKey(g.id()));
    }
}
