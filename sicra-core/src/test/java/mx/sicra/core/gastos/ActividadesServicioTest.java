package mx.sicra.core.gastos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas de Gastos Distribuibles: cabecera, un solo guardado, órdenes de Maquinaria y «sin repartir». */
class ActividadesServicioTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 22);
    static final LocalDate D1 = LocalDate.of(2026, 12, 1);

    /** Repositorio en memoria; los renglones y el reparto los guarda el {@link GastosServicioTest.Falso}. */
    static class Falso implements ActividadesRepositorio {
        final GastosServicioTest.Falso gastos = new GastosServicioTest.Falso();
        final Map<Integer, ActividadDistribuible> actividades = new HashMap<>();
        final Map<Integer, ConceptoGasto> conceptos = new HashMap<>(Map.of(
                10, new ConceptoGasto(10, "TORTILLA", true, true),
                11, new ConceptoGasto(11, "LUZ VIEJA", false, true),
                12, new ConceptoGasto(12, "DESHIERBE", true, false)));
        int siguiente = 100;
        final List<Integer> eliminadas = new ArrayList<>();

        public List<ActividadDistribuible> actividades(int e, LocalDate d, LocalDate h) {
            return List.copyOf(actividades.values());
        }
        public Optional<ActividadDistribuible> actividad(int id) {
            ActividadDistribuible a = actividades.get(id);
            return Optional.ofNullable(a == null ? null : new ActividadDistribuible(a.id(), a.origen(), a.boleta(),
                    a.fecha(), a.idActividad(), a.concepto(), a.idMaquinaria(), a.equipo(), a.gasto(),
                    a.repartido() || !gastos.filas.isEmpty()));
        }
        public Optional<ConceptoGasto> concepto(int id) { return Optional.ofNullable(conceptos.get(id)); }
        public int crear(int e, CabeceraGasto c, GastoActividad g, List<FilaReparto> f) {
            int id = siguiente++;
            gastos.guardar(id, g, f);
            actividades.put(id, new ActividadDistribuible(id, 'D', id, c.fecha(), c.idActividad(),
                    conceptos.get(c.idActividad()).nombre(), null, null, g, !f.isEmpty()));
            return id;
        }
        public void actualizar(int id, CabeceraGasto c, GastoActividad g, List<FilaReparto> f) {
            gastos.guardar(id, g, f);
            ActividadDistribuible a = actividades.get(id);
            actividades.put(id, new ActividadDistribuible(id, a.origen(), a.boleta(), c.fecha(), c.idActividad(),
                    conceptos.get(c.idActividad()).nombre(), a.idMaquinaria(), a.equipo(), g, !f.isEmpty()));
        }
        public void eliminar(int id) { eliminadas.add(id); actividades.remove(id); }
        public List<LoteConGasto> lotesConGastos(int e) { return List.of(); }
    }

    static GastoActividad tortilla(double costo) {
        return new GastoActividad(List.of(), List.of(), List.of(new RenglonServicio(0, 565, "TORTILLA", "", 100, costo,
                D1, D1)));
    }

    @Test
    void cabeceraSeValida() {
        Falso repo = new Falso();
        ActividadesServicio srv = new ActividadesServicio(repo, new GastosServicio(repo.gastos));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(HOY.plusDays(1), 10),
                tortilla(20), HOY)).getMessage().contains("posterior a hoy"));
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(null, 10), tortilla(20), HOY));
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(D1, 0), tortilla(20), HOY));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(D1, 12), tortilla(20),
                HOY)).getMessage().contains("distribuible"));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(D1, 11), tortilla(20),
                HOY)).getMessage().contains("baja"));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(D1, 10),
                GastoActividad.VACIO, HOY)).getMessage().contains("al menos un gasto"));
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(D1, 10), tortilla(0), HOY));
        repo.gastos.lotes = List.of();                                         // sin lotes no se guarda nada
        assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 0, new CabeceraGasto(D1, 10), tortilla(20), HOY));
        assertTrue(repo.actividades.isEmpty());
    }

    @Test
    void unSoloGuardadoYConceptoDeBajaSoloSiYaEra() throws Exception {
        Falso repo = new Falso();
        ActividadesServicio srv = new ActividadesServicio(repo, new GastosServicio(repo.gastos));
        var g = srv.guardar(8, 0, new CabeceraGasto(D1, 10), tortilla(20), HOY);
        assertTrue(g.nueva());
        assertEquals(2000, g.actividad().total(), 1e-9);
        assertFalse(g.actividad().sinRepartir());
        assertEquals(2000, repo.gastos.filas.stream().mapToDouble(FilaReparto::importe).sum(), 1e-6);
        int id = g.actividad().id();
        // el concepto se da de baja en el catálogo: el gasto que ya lo tenía se sigue pudiendo corregir
        repo.actividades.put(id, new ActividadDistribuible(id, 'D', id, D1, 11, "LUZ VIEJA", null, null,
                tortilla(20), true));
        var c = srv.guardar(8, id, new CabeceraGasto(D1.plusDays(1), 11), tortilla(25), HOY);
        assertFalse(c.nueva());
        assertEquals(2500, c.actividad().total(), 1e-9);
    }

    @Test
    void ordenDeMaquinariaSoloSeVe() {
        Falso repo = new Falso();
        ActividadesServicio srv = new ActividadesServicio(repo, new GastosServicio(repo.gastos));
        repo.actividades.put(5, new ActividadDistribuible(5, 'M', 1, D1, 10, "TORTILLA", 3, "T-02", tortilla(20),
                true));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.guardar(8, 5, new CabeceraGasto(D1, 10), tortilla(20),
                HOY)).getMessage().contains("M-1 (T-02)"));
        assertThrows(ErrorNegocio.class, () -> srv.eliminar(5));
        assertThrows(ErrorNegocio.class, () -> srv.repartirDeNuevo(8, 5));
        assertTrue(repo.eliminadas.isEmpty());
    }

    @Test
    void sinRepartirSeReparteDeNuevoOSePideCorregir() throws Exception {
        Falso repo = new Falso();
        ActividadesServicio srv = new ActividadesServicio(repo, new GastosServicio(repo.gastos));
        ActividadDistribuible sin = new ActividadDistribuible(7, 'D', 7, D1, 10, "TORTILLA", null, null, tortilla(20),
                false);
        assertTrue(sin.sinRepartir());
        assertFalse(new ActividadDistribuible(8, 'D', 8, D1, 10, "TORTILLA", null, null, GastoActividad.VACIO, false)
                .sinRepartir());
        repo.actividades.put(7, sin);
        srv.repartirDeNuevo(8, 7);
        assertEquals(2000, repo.gastos.filas.stream().mapToDouble(FilaReparto::importe).sum(), 1e-6);
        repo.actividades.put(9, new ActividadDistribuible(9, 'D', 9, D1, 10, "LUZ", null, null, tortilla(0), false));
        assertTrue(assertThrows(ErrorNegocio.class, () -> srv.repartirDeNuevo(8, 9)).getMessage().contains("costo"));
    }
}
