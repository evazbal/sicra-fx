package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mx.sicra.core.gastos.FilaReparto;
import mx.sicra.core.gastos.GastoActividad;
import mx.sicra.core.gastos.GastosServicio;
import mx.sicra.core.gastos.GastosServicioTestAcceso;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Órdenes de servicio con repositorios en memoria. */
class OrdenesServicioTest {

    static final LocalDate HOY = MaquinariaServicioTest.HOY;

    static class Falso implements OrdenesRepositorio {
        final List<OrdenServicio> ordenes = new ArrayList<>();
        final List<LineaOrden> lineas = new ArrayList<>();
        final List<int[]> lineaDe = new ArrayList<>();     // {idLinea, idOrden}
        List<FilaReparto> filas = List.of();
        ActividadCosto actividad = new ActividadCosto(33, "MANTENIMIENTO DE MAQUINARIA", true);
        int siguiente = 500;

        public List<OrdenServicio> ordenes(int m) { return ordenes.stream().filter(o -> o.idMaquinaria() == m).toList(); }
        public Optional<OrdenServicio> orden(int id) { return ordenes.stream().filter(o -> o.id() == id).findFirst(); }
        public List<LineaOrden> lineas(int idOrden) {
            return lineas.stream().filter(l -> lineaDe.stream().anyMatch(x -> x[0] == l.id() && x[1] == idOrden)).toList();
        }
        final java.util.Map<Integer, GastoActividad> gastos = new java.util.HashMap<>();
        public GastoActividad gasto(int id) { return gastos.getOrDefault(id, GastoActividad.VACIO); }
        public List<OrdenServicio> ordenesDeEmpresa(int e, LocalDate ini, LocalDate fin) {
            return ordenes.stream().filter(o -> !o.fecha().isBefore(ini) && !o.fecha().isAfter(fin)).toList();
        }
        public Optional<ActividadCosto> actividadCosto(int e) { return Optional.ofNullable(actividad); }
        public void guardarActividadCosto(int e, int id) { actividad = new ActividadCosto(id, "X", true); }
        public int crear(int e, int act, int m, DatosOrden d, GastoActividad g, List<FilaReparto> f) {
            int id = ++siguiente;
            poner(id, m, ordenes.size() + 1, d, g);
            filas = f;
            return id;
        }
        public void actualizar(int id, int m, DatosOrden d, GastoActividad g, List<FilaReparto> f) {
            int boleta = orden(id).orElseThrow().boleta();
            ordenes.removeIf(o -> o.id() == id);
            lineas.removeIf(l -> lineaDe.stream().anyMatch(x -> x[0] == l.id() && x[1] == id));
            poner(id, m, boleta, d, g);
            filas = f;
        }
        private void poner(int id, int m, int boleta, DatosOrden d, GastoActividad g) {
            ordenes.add(new OrdenServicio(id, m, boleta, d.fecha(), d.lectura(), d.tipo(), d.observaciones(),
                    d.servicios().size(), g.total()));
            gastos.put(id, g);
            for (int s : d.servicios()) {
                lineas.add(new LineaOrden(++siguiente, s, "S" + s));
                lineaDe.add(new int[]{siguiente, id});
            }
        }
        public void eliminar(int id) { ordenes.removeIf(o -> o.id() == id); }
    }

    MaquinariaServicioTest.Falso cat;
    LecturasServicioTest.Falso lect;
    Falso repo;
    OrdenesServicio srv;

    @BeforeEach
    void preparar() {
        LecturasServicioTest base = new LecturasServicioTest();
        base.preparar();   // 1 T-02 (h: 4000 el 1/12, 4100 el 15/12), 2 C-03 (km), 3 R-01 sin medidor, 4 de baja
        cat = base.equipos;
        lect = base.repo;
        cat.servicios.add(new ServicioMtto(1, new DatosServicio("Cambio de aceite", "", AplicaA.MOTORIZADO), true, 0, 0, 0));
        cat.servicios.add(new ServicioMtto(2, new DatosServicio("Engrasado", "", AplicaA.TODOS), true, 0, 0, 0));
        cat.servicios.add(new ServicioMtto(3, new DatosServicio("Viejo", "", AplicaA.TODOS), false, 0, 0, 0));
        repo = new Falso();
        srv = new OrdenesServicio(cat, repo, new GastosServicio(GastosServicioTestAcceso.falso()), base.srv);
    }

    static DatosOrden orden(Double lectura, Integer... servicios) {
        return new DatosOrden(HOY, lectura, TipoMtto.PREVENTIVO, "  cambio   de aceite ", List.of(servicios));
    }

    @Test
    void ordenNuevaPideServiciosLecturaYActividadDeCosto() throws Exception {
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 1, orden(4150.0), GastoActividad.VACIO, HOY));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 1, orden(null, 1), GastoActividad.VACIO,
                HOY)).getMessage().contains("lectura"));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 1, orden(4050.0, 1), GastoActividad.VACIO,
                HOY)).getMessage().startsWith("Lectura:"));             // retrocede contra la del 15/12
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 1, orden(4150.0, 1, 1), GastoActividad.VACIO, HOY));
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 1, orden(4150.0, 3), GastoActividad.VACIO, HOY));
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 4, orden(10.0, 1), GastoActividad.VACIO, HOY));
        repo.actividad = new ActividadCosto(33, "X", false);
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 1, orden(4150.0, 1), GastoActividad.VACIO,
                HOY)).getMessage().contains("actividad de costo"));
        repo.actividad = new ActividadCosto(33, "X", true);
        var g = srv.guardar(8, 0, 1, orden(4150.0, 1, 2), GastoActividad.VACIO, HOY);
        assertTrue(g.nueva());
        assertEquals("M-1", g.orden().folio());
        assertEquals("cambio de aceite", g.orden().observaciones());
        assertEquals(4150.0, lect.lecturas(1).stream().filter(l -> l.fecha().equals(HOY)).findFirst().orElseThrow()
                .valor(), 1e-9);                                    // la lectura queda en Lecturas
    }

    @Test
    void sinMedidorNoLlevaLecturaYUnServicioInactivoSePuedeConservar() throws Exception {
        var g = srv.guardar(8, 0, 3, orden(99.0, 2), GastoActividad.VACIO, HOY);
        assertEquals(null, g.orden().lectura());
        // una orden vieja con el servicio que luego se desactivó: se puede seguir editando
        var vieja = srv.guardar(8, 0, 2, new DatosOrden(HOY, 99_000.0, TipoMtto.CORRECTIVO, "", List.of(2)),
                GastoActividad.VACIO, HOY);
        repo.lineas.add(new LineaOrden(900, 3, "Viejo"));
        repo.lineaDe.add(new int[]{900, vieja.orden().id()});
        var editada = srv.guardar(8, vieja.orden().id(), 2, new DatosOrden(HOY, 99_000.0, TipoMtto.CORRECTIVO, "",
                List.of(2, 3)), GastoActividad.VACIO, HOY);
        assertEquals(2, editada.orden().servicios());
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, vieja.orden().id(), 1, orden(4150.0, 1),
                GastoActividad.VACIO, HOY));                         // la orden es de otro equipo
    }

    @Test
    void elCostoSeRepartePorLaFechaDeLaOrden() throws Exception {
        var gasto = mx.sicra.core.gastos.RepartoGastoTestAcceso.gasto();
        var g = srv.guardar(8, 0, 3, new DatosOrden(LocalDate.of(2026, 12, 1), null, TipoMtto.CORRECTIVO, "",
                List.of(2)), gasto, HOY);
        assertTrue(repo.filas.stream().anyMatch(f -> f.idLote() == 2));
        srv.guardar(8, g.orden().id(), 3, new DatosOrden(LocalDate.of(2026, 12, 20), null, TipoMtto.CORRECTIVO, "",
                List.of(2)), gasto, HOY);                              // cambió la fecha: el lote 2 ya cerró
        assertTrue(repo.filas.stream().filter(f -> f.tipo() != mx.sicra.core.gastos.TipoGasto.SERVICIO)
                .noneMatch(f -> f.idLote() == 2));
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, 3, new DatosOrden(HOY.plusDays(1), null,
                TipoMtto.CORRECTIVO, "", List.of(2)), gasto, HOY));
    }

    @Test
    void reportesSumanLosRenglonesYElUsoSaleDeLasLecturas() throws Exception {
        var gasto = mx.sicra.core.gastos.RepartoGastoTestAcceso.gasto();   // MO 600 + insumos 2500 + servicio 1000
        srv.guardar(8, 0, 1, new DatosOrden(HOY, 4150.0, TipoMtto.PREVENTIVO, "", List.of(1, 2)), gasto, HOY);
        srv.guardar(8, 0, 1, new DatosOrden(HOY.minusDays(3), 4120.0, TipoMtto.CORRECTIVO, "", List.of(2)),
                GastoActividad.VACIO, HOY);
        srv.guardar(8, 0, 3, new DatosOrden(HOY, null, TipoMtto.CORRECTIVO, "", List.of(2)), gasto, HOY);
        var rep = new ReportesMaquinariaServicio(cat, repo, lect);
        var l = rep.porEquipo(8, LocalDate.of(2026, 12, 2), HOY);
        assertEquals(2, l.size());
        CostoEquipo t02 = l.stream().filter(c -> c.equipo().id() == 1).findFirst().orElseThrow();
        assertEquals(4100, t02.total(), 1e-9);
        assertEquals(600, t02.manoObra(), 1e-9);
        assertEquals(3, t02.servicios());
        assertEquals(1, t02.ordenes(TipoMtto.CORRECTIVO));
        assertEquals(4100, t02.total(TipoMtto.PREVENTIVO), 1e-9);
        assertEquals(150, t02.uso(), 1e-9);                 // 4000 (antes del 2/12) → 4150 (22/12)
        assertEquals(4100 / 150.0, t02.costoPorUso(), 1e-9);
        assertEquals(null, l.stream().filter(c -> c.equipo().id() == 3).findFirst().orElseThrow().uso());
        // sin lectura antes del inicio no hay uso
        assertEquals(null, rep.porEquipo(8, LocalDate.of(2026, 12, 1), HOY).stream()
                .filter(c -> c.equipo().id() == 1).findFirst().orElseThrow().uso());
        assertEquals(2, rep.ordenes(8, HOY, HOY).size());
        assertThrows(ErrorNegocio.class, () -> rep.porEquipo(8, HOY, HOY.minusDays(1)));
    }
}
