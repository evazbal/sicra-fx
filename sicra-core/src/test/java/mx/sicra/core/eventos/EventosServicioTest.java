package mx.sicra.core.eventos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import mx.sicra.core.gastos.ConceptoGasto;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

class EventosServicioTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 22);
    static final Optional<ConceptoGasto> CHAPEO = Optional.of(new ConceptoGasto(7, "CHAPEO", true, false));
    static final Optional<ConceptoGasto> BAJA = Optional.of(new ConceptoGasto(8, "VIEJA", false, false));

    static RenglonPersona persona(int idEmp, int idSal, double u) {
        return new RenglonPersona(0, idEmp, "P" + idEmp, idSal, "JORNAL", 5, 300, u, false);
    }

    static RenglonInsumoCampo insumo(int id, double cant, double fraccion) {
        return new RenglonInsumoCampo(id, 40, "UREA", "kg", 9, 12.5, cant, fraccion, 0);
    }

    static CabeceraActividad cab(LocalDate f, int boleta) {
        return new CabeceraActividad(f, 7, boleta, "", 1);
    }

    @Test
    void cabeceraSeValida() {
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(cab(null, 5), CHAPEO, null, HOY));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(cab(HOY.plusDays(1), 5), CHAPEO, null, HOY));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(cab(HOY, 0), CHAPEO, null, HOY));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(cab(HOY, 5), Optional.empty(), null, HOY));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CabeceraActividad(HOY, 8, 5, "", 1), BAJA, null, HOY));
        ActividadMelga ya = new ActividadMelga(1, 3, HOY, 8, "VIEJA", 5, "", 1);
        EventosServicio.validar(new CabeceraActividad(HOY, 8, 5, "", 1), BAJA, ya, HOY);   // ya era: se respeta
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CabeceraActividad(HOY, 7, 5, "x".repeat(256), 1), CHAPEO, null, HOY));
        EventosServicio.validar(cab(HOY, 5), CHAPEO, null, HOY);
    }

    @Test
    void capturaSinCerosNiRepetidos() {
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(CapturaActividad.VACIA, null));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CapturaActividad(List.of(persona(1, 2, 0)), List.of(), List.of()), null));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CapturaActividad(List.of(persona(1, 2, 1), persona(1, 2, 1)), List.of(), List.of()), null));
        // la misma persona con OTRO salario (segundo turno) sí
        EventosServicio.validar(new CapturaActividad(List.of(persona(1, 2, 1), persona(1, 3, 0.5)), List.of(),
                List.of()), null);
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CapturaActividad(List.of(), List.of(insumo(0, 0, 1)), List.of()), null));
        RenglonInsumoCampo sinPrecio = new RenglonInsumoCampo(0, 41, "X", "kg", 0, 0, 3, 1, 0);
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CapturaActividad(List.of(), List.of(sinPrecio), List.of()), null));
    }

    @Test
    void aplicacionMultipleNoCambiaCantidadYAplicacionesSinRepetir() {
        CapturaActividad antes = new CapturaActividad(List.of(), List.of(insumo(55, 20, 0.4)), List.of());
        EventosServicio.validar(antes, antes);   // sin cambios: válida aunque la fracción no sea 1
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CapturaActividad(List.of(), List.of(insumo(55, 25, 0.4)), List.of()), antes));
        RenglonInsumoCampo de = new RenglonInsumoCampo(0, 40, "UREA", "kg", 9, 12.5, 2, 3, 70);
        RenglonAplicacion a = new RenglonAplicacion(0, 70, "APL 1", 3, 25, List.of(de));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CapturaActividad(List.of(), List.of(), List.of(a, a)), null));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(
                new CapturaActividad(List.of(), List.of(), List.of(a.conUnidades(0))), null));
        assertThrows(ErrorNegocio.class, () -> EventosServicio.validar(new CapturaActividad(List.of(), List.of(),
                List.of(new RenglonAplicacion(0, 71, "SIN", 1, 0, List.of()))), null));
        EventosServicio.validar(new CapturaActividad(List.of(), List.of(), List.of(a)), null);
    }

    @Test
    void importesYUnidadesDeAplicacion() {
        assertEquals(450, persona(1, 2, 1.5).importe(), 1e-9);
        assertEquals(12.5 * 20 * 0.4, insumo(1, 20, 0.4).importe(), 1e-9);
        RenglonInsumoCampo de = new RenglonInsumoCampo(0, 40, "UREA", "kg", 9, 10, 2, 3, 70);
        RenglonAplicacion a = new RenglonAplicacion(0, 70, "APL 1", 3, 20, List.of(de)).conUnidades(5);
        assertEquals(100, a.importe(), 1e-9);
        assertEquals(5, a.insumos().get(0).fraccion(), 1e-9);
        assertEquals(10 * 2 * 5, a.insumos().get(0).importe(), 1e-9);
        CapturaActividad c = new CapturaActividad(List.of(persona(1, 2, 1)), List.of(insumo(0, 4, 1)), List.of(a));
        assertEquals(300 + 50 + 100, c.total(), 1e-9);
    }

    @Test
    void statusHeredadoSeConservaHastaCambiarLaMarca() {
        assertEquals(12, CabeceraActividad.status(EventoEspecial.NINGUNO, 12));
        assertEquals(10, CabeceraActividad.status(EventoEspecial.SIEMBRA, 12));
        assertEquals(1, CabeceraActividad.status(EventoEspecial.NINGUNO, 2));
        assertEquals(EventoEspecial.MALLA_SOMBRA, EventoEspecial.de(20));
        assertEquals(EventoEspecial.NINGUNO, EventoEspecial.de(5));
    }

    @Test
    void boletaTomadaPorOtroSeAvisa() throws Exception {
        Falso repo = new Falso();
        EventosServicio s = new EventosServicio(repo);
        CapturaActividad c = new CapturaActividad(List.of(persona(1, 2, 1)), List.of(), List.of());
        var g = s.guardar(3, 0, cab(HOY, 900), c, HOY, true);
        assertTrue(g.nueva());
        assertEquals("", g.aviso());
        var g2 = s.guardar(3, 0, cab(HOY, 900), c, HOY, true);
        assertEquals(901, g2.actividad().boleta());
        assertTrue(g2.aviso().contains("901"));
        assertThrows(ErrorNegocio.class, () -> s.guardar(3, 0, cab(HOY, 900), CapturaActividad.VACIA, HOY, true));
        assertThrows(ErrorNegocio.class, () -> s.eliminarPorBoleta(0));
    }

    /** Repositorio en memoria. */
    static class Falso implements EventosRepositorio {
        final Map<Integer, ActividadMelga> actividades = new HashMap<>();
        final Map<Integer, CapturaActividad> capturas = new HashMap<>();
        int sig = 1;

        @Override public List<ActividadMelga> actividades(int idMelga) {
            return new ArrayList<>(actividades.values());
        }
        @Override public Optional<ActividadMelga> actividad(int id) {
            return Optional.ofNullable(actividades.get(id));
        }
        @Override public CapturaActividad captura(int id) {
            return capturas.getOrDefault(id, CapturaActividad.VACIA);
        }
        @Override public Optional<ConceptoGasto> concepto(int idActividad) {
            return idActividad == 7 ? CHAPEO : Optional.empty();
        }
        @Override public List<RenglonInsumoCampo> insumosDeAplicacion(int idAplicacion, double unidades) {
            return List.of();
        }
        @Override public int siguienteBoleta() {
            return actividades.values().stream().mapToInt(ActividadMelga::boleta).max().orElse(0) + 1;
        }
        @Override public int[] crear(int idMelga, CabeceraActividad c, CapturaActividad cap, boolean sugerida) {
            int b = c.boleta();
            if (sugerida && actividades.values().stream().anyMatch(a -> a.boleta() == c.boleta())) {
                b = siguienteBoleta();
            }
            int id = sig++;
            actividades.put(id, new ActividadMelga(id, idMelga, c.fecha(), c.idActividad(), "CHAPEO", b,
                    c.observaciones(), c.status()));
            capturas.put(id, cap);
            return new int[]{id, b};
        }
        @Override public Altas crearVarias(List<Integer> idMelgas, CabeceraActividad c, List<CapturaActividad> caps,
                boolean sugerida) {
            int b = c.boleta();
            if (sugerida && actividades.values().stream().anyMatch(a -> a.boleta() == c.boleta())) {
                b = siguienteBoleta();
            }
            List<Integer> ids = new ArrayList<>();
            for (int i = 0; i < idMelgas.size(); i++) {
                int id = sig++;
                actividades.put(id, new ActividadMelga(id, idMelgas.get(i), c.fecha(), c.idActividad(), "CHAPEO", b,
                        c.observaciones(), c.status()));
                capturas.put(id, caps.get(i));
                ids.add(id);
            }
            return new Altas(ids, b);
        }
        @Override public void actualizar(int id, CabeceraActividad c, CapturaActividad cap) {
            capturas.put(id, cap);
        }
        @Override public void eliminar(int id) {
            actividades.remove(id);
        }
        @Override public int eliminarPorBoleta(int boleta) {
            return 0;
        }
        @Override public int mover(List<Integer> ids, int idMelga) {
            return ids.size();
        }
    }
}
