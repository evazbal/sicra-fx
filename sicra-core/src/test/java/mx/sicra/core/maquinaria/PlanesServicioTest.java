package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Planes, perfiles y alertas con repositorios en memoria. */
class PlanesServicioTest {

    static final LocalDate HOY = MaquinariaServicioTest.HOY;

    static class Falso implements PlanesRepositorio {
        final List<PlanMtto> planes = new ArrayList<>();
        final List<PerfilMtto> perfiles = new ArrayList<>();
        final List<RenglonPerfil> renglones = new ArrayList<>();
        final List<AlertaMtto> referencias = new ArrayList<>();
        int siguiente = 900, mantenimientos;
        MaquinariaServicioTest.Falso cat;

        String nombre(int idServicio) {
            return cat.servicio(idServicio).map(ServicioMtto::nombre).orElse("?");
        }
        public List<PlanMtto> planes(int m) { return planes.stream().filter(p -> p.idMaquinaria() == m).toList(); }
        public Optional<PlanMtto> plan(int id) { return planes.stream().filter(p -> p.id() == id).findFirst(); }
        public List<Integer> insertarPlanes(int m, List<DatosPlan> l) {
            List<Integer> ids = new ArrayList<>();
            for (DatosPlan d : l) {
                planes.add(new PlanMtto(++siguiente, m, d, nombre(d.idServicio()), true, 0));
                ids.add(siguiente);
            }
            return ids;
        }
        public void actualizarPlan(int id, DatosPlan d) {
            planes.replaceAll(p -> p.id() == id ? new PlanMtto(id, p.idMaquinaria(), d, p.servicio(), true,
                    p.mantenimientos()) : p);
        }
        public void borrarPlan(int id) { planes.removeIf(p -> p.id() == id); }
        public int mantenimientos(int m, int s) { return mantenimientos; }
        public List<AlertaMtto> referencias(int e) { return referencias; }
        public List<PerfilMtto> perfiles() { return perfiles; }
        public Optional<PerfilMtto> perfil(int id) { return perfiles.stream().filter(p -> p.id() == id).findFirst(); }
        public Optional<PerfilMtto> perfilPorNombre(String n) {
            return perfiles.stream().filter(p -> p.nombre().equalsIgnoreCase(n.trim())).findFirst();
        }
        public int insertarPerfil(DatosPerfil d, List<RenglonPerfil> r) {
            int id = ++siguiente;
            perfiles.add(new PerfilMtto(id, d, r.size()));
            r.forEach(x -> renglones.add(new RenglonPerfil(++siguiente, id, x.idServicio(), x.servicio(), x.criterio())));
            return id;
        }
        public void actualizarPerfil(int id, DatosPerfil d) {
            perfiles.replaceAll(p -> p.id() == id ? new PerfilMtto(id, d, p.servicios()) : p);
        }
        public void borrarPerfil(int id) { perfiles.removeIf(p -> p.id() == id); renglones.removeIf(r -> r.idPerfil() == id); }
        public List<RenglonPerfil> renglones(int idPerfil) { return renglones.stream().filter(r -> r.idPerfil() == idPerfil).toList(); }
        public int insertarRenglon(int idPerfil, int s, CriterioMtto c) {
            renglones.add(new RenglonPerfil(++siguiente, idPerfil, s, nombre(s), c));
            return siguiente;
        }
        public void actualizarRenglon(int id, int s, CriterioMtto c) {
            renglones.replaceAll(r -> r.id() == id ? new RenglonPerfil(id, r.idPerfil(), s, nombre(s), c) : r);
        }
        public void borrarRenglon(int id) { renglones.removeIf(r -> r.id() == id); }
    }

    MaquinariaServicioTest.Falso cat;
    LecturasServicioTest.Falso lect;
    Falso repo;
    PlanesServicio srv;

    @BeforeEach
    void preparar() {
        LecturasServicioTest base = new LecturasServicioTest();
        base.preparar();   // equipos 1 T-02 (h), 2 C-03 (km), 3 R-01 (sin medidor), 4 de baja; lecturas del 1 y el 2
        cat = base.equipos;
        lect = base.repo;
        cat.servicios.add(new ServicioMtto(1, new DatosServicio("Cambio de aceite", "", AplicaA.MOTORIZADO), true, 0, 0, 0));
        cat.servicios.add(new ServicioMtto(2, new DatosServicio("Engrasado", "", AplicaA.TODOS), true, 0, 0, 0));
        cat.servicios.add(new ServicioMtto(3, new DatosServicio("Viejo", "", AplicaA.TODOS), false, 0, 0, 0));
        repo = new Falso();
        repo.cat = cat;
        srv = new PlanesServicio(cat, repo, base.srv);
    }

    static CriterioMtto c(Double uso, Integer meses, Double mu, Integer md) {
        return new CriterioMtto(uso, meses, mu, md);
    }

    @Test
    void criterioSeValida() {
        assertThrows(ErrorNegocio.class, () -> PlanesServicio.validar(c(null, null, null, null), true));
        assertThrows(ErrorNegocio.class, () -> PlanesServicio.validar(c(250.0, null, 250.0, null), true));
        assertThrows(ErrorNegocio.class, () -> PlanesServicio.validar(c(250.0, null, null, 10), true));
        assertThrows(ErrorNegocio.class, () -> PlanesServicio.validar(c(null, 6, null, 180), true));
        assertThrows(ErrorNegocio.class, () -> PlanesServicio.validar(c(null, 0, null, null), true));
        assertTrue(assertThrows(ErrorNegocio.class, () -> PlanesServicio.validar(c(250.0, 6, null, null), false))
                .getMessage().contains("no tiene medidor"));
        assertEquals(250.13, PlanesServicio.validar(c(250.126, 6, 25.0, 15), true).intervaloUso(), 1e-9);
        assertEquals("Cada 250 h o 6 meses", c(250.0, 6, null, null).texto(UnidadUso.HORAS));
    }

    @Test
    void planExigeBaseYRegistraLaLectura() throws Exception {
        var sinBase = new DatosPlan(1, c(250.0, null, 25.0, null), null, null, true);
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.crearPlan(1, sinBase, HOY)).getMessage()
                .contains("fecha base"));
        var sinLectura = new DatosPlan(1, c(250.0, null, 25.0, null), HOY, null, true);
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.crearPlan(1, sinLectura, HOY)).getMessage()
                .contains("lectura base"));
        // la lectura base no puede hacer retroceder el horómetro (la del 15/12 es 4100)
        var retrocede = new DatosPlan(1, c(250.0, null, 25.0, null), HOY, 4000.0, true);
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.crearPlan(1, retrocede, HOY)).getMessage()
                .startsWith("Lectura base:"));
        PlanMtto p = srv.crearPlan(1, new DatosPlan(1, c(250.0, 6, 25.0, 15), HOY, 4150.0, true), HOY);
        assertEquals("Cambio de aceite", p.servicio());
        assertEquals(4150.0, lect.lecturas(1).stream().filter(l -> l.fecha().equals(HOY)).findFirst()
                .orElseThrow().valor(), 1e-9);
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.crearPlan(1, new DatosPlan(1, c(null, 6, null, null),
                HOY, null, true), HOY)).getMessage().contains("ya tiene un plan"));
        // con mantenimientos previos del servicio, la base ya no es obligatoria
        repo.mantenimientos = 2;
        srv.crearPlan(1, new DatosPlan(2, c(null, 3, null, null), null, null, true), HOY);
    }

    @Test
    void reglasDeEquipoYServicio() {
        assertThrows(ErrorNegocio.class, () -> srv.crearPlan(4, new DatosPlan(2, c(null, 6, null, null), HOY, null,
                true), HOY));   // de baja
        assertThrows(ErrorNegocio.class, () -> srv.crearPlan(3, new DatosPlan(2, c(10.0, null, null, null), HOY,
                null, true), HOY));   // sin medidor
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.crearPlan(1, new DatosPlan(3, c(null, 6, null, null),
                HOY, null, true), HOY)).getMessage().contains("inactivo"));
        assertThrows(ErrorNegocio.class, () -> srv.crearPlan(1, new DatosPlan(2, c(null, 6, null, null),
                HOY.plusDays(1), null, true), HOY));   // fecha futura
    }

    @Test
    void perfilDesdeEquipoYAplicarEnImplemento() throws Exception {
        srv.crearPlan(1, new DatosPlan(1, c(250.0, null, 25.0, null), HOY, 4150.0, true), HOY);
        srv.crearPlan(1, new DatosPlan(2, c(50.0, 1, null, null), HOY, 4150.0, true), HOY);
        PerfilMtto p = srv.crearPerfilDesdeEquipo(1, new DatosPerfil(" tractor  básico ", "", AplicaA.TODOS, true));
        assertEquals("tractor básico", p.nombre());
        assertEquals(2, srv.renglones(p.id()).size());
        assertThrows(ErrorNegocio.class, () -> srv.crearPerfil(new DatosPerfil("TRACTOR BÁSICO", "", null, true)));
        // la rastra no tiene medidor: aceite (solo uso) no aplica; engrasado queda solo por calendario
        ResultadoAplicar r = srv.aplicarPerfil(p.id(), 3, HOY, null, HOY);
        assertEquals(1, r.creados());
        assertEquals(1, r.noAplicables());
        assertEquals(1, r.usoIgnorado());
        assertEquals(null, srv.planes(3).get(0).criterio().intervaloUso());
        // aplicarlo otra vez respeta lo que ya tiene
        assertEquals(1, srv.aplicarPerfil(p.id(), 3, HOY, null, HOY).omitidos());
    }

    @Test
    void perfilDeImplementosNoSeAplicaATractor() throws Exception {
        PerfilMtto p = srv.crearPerfil(new DatosPerfil("Rastras", "", AplicaA.IMPLEMENTO, true));
        srv.guardarRenglon(p.id(), 0, 2, c(null, 3, null, 10));
        assertThrows(ErrorNegocio.class, () -> srv.guardarRenglon(p.id(), 0, 2, c(null, 6, null, null)));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.aplicarPerfil(p.id(), 1, HOY, 4150.0, HOY))
                .getMessage().contains("es para implementos"));
        assertEquals(List.of(), srv.perfilesPara(TipoEquipo.TRACTOR));
    }

    @Test
    void alertasOrdenadas() throws Exception {
        CriterioMtto cal = c(null, 6, null, 15);
        repo.referencias.add(new AlertaMtto(1, 1, "T-02", "(T-02)", "Engrasado", UnidadUso.HORAS, cal,
                LocalDate.of(2026, 10, 1), null, false, 4100.0, null));   // al día
        repo.referencias.add(new AlertaMtto(2, 2, "C-03", "(C-03)", "Aceite", UnidadUso.KM, cal,
                LocalDate.of(2026, 5, 1), null, true, 98500.0, null));     // vencido
        repo.referencias.add(new AlertaMtto(3, 10, "10", "(10)", "Aceite", UnidadUso.HORAS, cal,
                LocalDate.of(2026, 7, 1), null, false, null, null));       // próximo
        repo.referencias.add(new AlertaMtto(4, 2, "2", "(2)", "Aceite", UnidadUso.KM, cal,
                LocalDate.of(2026, 7, 2), null, false, null, null));       // próximo, «2» antes que «10»
        var l = srv.alertas(8, HOY);
        assertEquals(List.of(2, 4, 3, 1), l.stream().map(AlertaMtto::idPlan).toList());
        assertEquals(3, srv.pendientes(8, HOY).size());
        assertEquals("Último servicio 01/05/2026", l.get(0).referencia());
        assertEquals("01/11/2026", l.get(0).proximo());
    }
}
