package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MaquinariaServicioTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 22);

    /** Equipos y servicios en memoria. */
    static class Falso implements MaquinariaRepositorio {
        final List<Equipo> equipos = new ArrayList<>();
        final List<ServicioMtto> servicios = new ArrayList<>();
        int siguiente = 100, borrados;

        public List<Equipo> equipos(int e) { return equipos.stream().filter(x -> x.idEmpresa() == e).toList(); }
        public Optional<Equipo> equipo(int id) { return equipos.stream().filter(x -> x.id() == id).findFirst(); }
        public Optional<Equipo> equipoPorNoEconomico(int e, String ne) {
            return equipos.stream().filter(x -> x.idEmpresa() == e && x.noEconomico().equalsIgnoreCase(ne.trim()))
                    .findFirst();
        }
        public int insertarEquipo(int e, DatosEquipo d) {
            equipos.add(new Equipo(++siguiente, e, d, 0, 0, 0, 0, 0, null, null));
            return siguiente;
        }
        public void actualizarEquipo(int id, DatosEquipo d) {
            equipos.replaceAll(x -> x.id() == id ? new Equipo(id, x.idEmpresa(), d, x.lecturas(), x.planes(),
                    x.planesPorUso(), x.mantenimientos(), x.gastos(), x.ultimaLectura(), x.fechaUltimaLectura()) : x);
        }
        public void cambiarEstatus(int id, EstatusEquipo s) {
            equipo(id).ifPresent(x -> actualizarEquipo(id, conEstatus(x.datos(), s)));
        }
        public void borrarEquipo(int id) { borrados++; equipos.removeIf(x -> x.id() == id); }
        public List<ServicioMtto> servicios() { return servicios; }
        public Optional<ServicioMtto> servicio(int id) { return servicios.stream().filter(x -> x.id() == id).findFirst(); }
        public Optional<ServicioMtto> servicioPorNombre(String n) {
            return servicios.stream().filter(x -> x.nombre().equalsIgnoreCase(n.trim())).findFirst();
        }
        public int insertarServicio(DatosServicio d) {
            servicios.add(new ServicioMtto(++siguiente, d, true, 0, 0, 0));
            return siguiente;
        }
        public void actualizarServicio(int id, DatosServicio d) {
            servicios.replaceAll(x -> x.id() == id ? new ServicioMtto(id, d, x.activo(), x.planes(), x.mantenimientos(),
                    x.perfiles()) : x);
        }
        public void cambiarActivoServicio(int id, boolean a) {
            servicios.replaceAll(x -> x.id() == id ? new ServicioMtto(id, x.datos(), a, x.planes(), x.mantenimientos(),
                    x.perfiles()) : x);
        }
        public void borrarServicio(int id) { servicios.removeIf(x -> x.id() == id); }
    }

    static DatosEquipo conEstatus(DatosEquipo d, EstatusEquipo e) {
        return new DatosEquipo(d.noEconomico(), d.tipo(), d.marca(), d.modelo(), d.anio(), d.unidad(), e,
                d.fechaAdquisicion(), d.valorAdquisicion(), d.vidaUtilAnios(), d.observaciones());
    }

    static DatosEquipo tractor(String ne) {
        return new DatosEquipo(ne, TipoEquipo.TRACTOR, "john deere", " 6403 ", 2016, UnidadUso.HORAS,
                EstatusEquipo.ACTIVO, LocalDate.of(2016, 7, 18), 980000.004, 10, "");
    }

    Falso repo;
    MaquinariaServicio srv;

    @BeforeEach
    void preparar() {
        repo = new Falso();
        srv = new MaquinariaServicio(repo);
        // equipo 1 con lecturas (unidad fija); equipo 2 de baja sin usos
        repo.equipos.add(new Equipo(1, 8, MaquinariaServicio.validar(tractor("4"), HOY), 12, 3, 2, 1, 1, 1500.0,
                HOY));
        repo.equipos.add(new Equipo(2, 8, conEstatus(MaquinariaServicio.validar(tractor("10"), HOY),
                EstatusEquipo.BAJA), 0, 0, 0, 0, 0, null, null));
        repo.servicios.add(new ServicioMtto(1, new DatosServicio("Cambio de aceite de motor", "", AplicaA.MOTORIZADO),
                true, 2, 5, 1));
    }

    @Test
    void normalizaYCreaConOrdenNatural() throws Exception {
        Equipo e = srv.crear(8, new DatosEquipo("  2 ", TipoEquipo.IMPLEMENTO, " rastra  pesada", "", null,
                UnidadUso.NINGUNO, null, null, null, null, "  "), HOY);
        assertEquals("2", e.noEconomico());
        assertEquals("RASTRA PESADA", e.datos().marca());
        assertEquals(EstatusEquipo.ACTIVO, e.datos().estatus());
        assertEquals(List.of("2", "4", "10"), srv.equipos(8).stream().map(Equipo::noEconomico).toList());
        assertEquals(980000.0, repo.equipo(1).orElseThrow().datos().valorAdquisicion(), 1e-9);   // 2 decimales
    }

    @Test
    void noEconomicoUnicoPorEmpresaYAvisaSiEstaDeBaja() throws Exception {
        var e = assertThrows(ErrorNegocio.class, () -> srv.crear(8, tractor(" 10"), HOY));
        assertTrue(e.getMessage().contains("dado de baja"), e.getMessage());
        srv.crear(9, tractor("10"), HOY);   // otra empresa: sí
    }

    @Test
    void validaciones() {
        assertThrows(ErrorNegocio.class, () -> MaquinariaServicio.validar(tractor(" "), HOY));
        assertThrows(ErrorNegocio.class, () -> MaquinariaServicio.validar(tractor("X".repeat(21)), HOY));
        assertThrows(ErrorNegocio.class, () -> MaquinariaServicio.validar(new DatosEquipo("1", TipoEquipo.TRACTOR, "",
                "", 1949, UnidadUso.HORAS, null, null, null, null, ""), HOY));
        assertThrows(ErrorNegocio.class, () -> MaquinariaServicio.validar(new DatosEquipo("1", TipoEquipo.TRACTOR, "",
                "", null, UnidadUso.HORAS, null, HOY.plusDays(1), null, null, ""), HOY));
        assertThrows(ErrorNegocio.class, () -> MaquinariaServicio.validar(new DatosEquipo("1", TipoEquipo.TRACTOR, "",
                "", null, UnidadUso.HORAS, null, null, -1.0, null, ""), HOY));
        assertThrows(ErrorNegocio.class, () -> MaquinariaServicio.validar(new DatosEquipo("1", TipoEquipo.TRACTOR, "",
                "", null, UnidadUso.HORAS, null, null, null, 0, ""), HOY));
        MaquinariaServicio.validar(new DatosEquipo("1", TipoEquipo.TRACTOR, "", "", 2027, UnidadUso.HORAS, null,
                HOY, 0.0, 50, ""), HOY);
    }

    @Test
    void unidadFijaConLecturas() {
        DatosEquipo km = new DatosEquipo("4", TipoEquipo.TRACTOR, "JOHN DEERE", "6403", 2016, UnidadUso.KM,
                EstatusEquipo.ACTIVO, null, null, null, "");
        var e = assertThrows(ErrorNegocio.class, () -> srv.actualizar(1, km, HOY));
        assertTrue(e.getMessage().contains("12 lecturas"), e.getMessage());
    }

    @Test
    void editarUnEquipoDeBajaLoDejaDeBaja() throws Exception {
        Equipo e = srv.actualizar(2, conEstatus(tractor("10"), EstatusEquipo.EN_TALLER), HOY);
        assertTrue(e.deBaja());
        assertEquals(EstatusEquipo.ACTIVO, srv.reactivar(2).datos().estatus());
        assertTrue(srv.darDeBaja(2).deBaja());
    }

    @Test
    void eliminarSoloSinUsos() throws Exception {
        var e = assertThrows(ErrorNegocio.class, () -> srv.eliminar(1));
        assertTrue(e.getMessage().contains("12 lecturas, 3 planes de mantenimiento, 1 servicio realizado y 1 gasto "
                + "registrado"), e.getMessage());
        srv.eliminar(2);
        assertEquals(1, repo.borrados);
    }

    @Test
    void servicios() throws Exception {
        var e = assertThrows(ErrorNegocio.class,
                () -> srv.crearServicio(new DatosServicio(" cambio de ACEITE de motor ", "", null)));
        assertTrue(e.getMessage().contains("Ya existe"), e.getMessage());
        ServicioMtto s = srv.crearServicio(new DatosServicio("  Revisión  de   luces ", null, null));
        assertEquals("Revisión de luces", s.nombre());
        assertEquals(AplicaA.TODOS, s.datos().aplicaA());
        var u = assertThrows(ErrorNegocio.class, () -> srv.eliminarServicio(1));
        assertTrue(u.getMessage().contains("2 planes, 5 servicios realizados y 1 perfil"), u.getMessage());
        assertFalse(srv.desactivarServicio(1).activo());
        srv.eliminarServicio(s.id());
        assertTrue(repo.servicio(s.id()).isEmpty());
    }

    @Test
    void aplicaASoloFiltra() {
        assertTrue(AplicaA.MOTORIZADO.aplicaA(TipoEquipo.CAMION));
        assertFalse(AplicaA.MOTORIZADO.aplicaA(TipoEquipo.IMPLEMENTO));
        assertTrue(AplicaA.IMPLEMENTO.aplicaA(TipoEquipo.IMPLEMENTO));
        assertEquals(UnidadUso.NINGUNO, TipoEquipo.IMPLEMENTO.unidadSugerida());
    }
}
