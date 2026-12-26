package mx.sicra.core.protocolos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.Test;

/** Reglas sin base; lecturas y escrituras contra el servidor de prueba en UNA transacción que se deshace, sin altas. */
class ProtocolosServicioTest {

    private static Protocolo p(String nombre, int mi, int mf, int dens, Double rend) {
        return new Protocolo(0, nombre, "", 1, "", mi, mf, dens, rend, true, 0, false);
    }

    @Test
    void reglasProtocolo() {
        ProtocolosServicio.validar(p("Estándar", 11, 2, 50000, 85000.0));
        ProtocolosServicio.validar(p("Sin rendimiento", 1, 12, 43000, null));
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validar(p("  ", 1, 12, 50000, null)));
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validar(p("x".repeat(101), 1, 12, 50000, null)));
        ErrorNegocio mes = assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validar(p("M", 1, 14, 50000,
                null)));
        assertTrue(mes.getMessage().contains("14"), mes.getMessage());
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validar(p("M", 0, 12, 50000, null)));
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validar(p("D", 1, 12, 0, null)));
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validar(p("R", 1, 12, 50000, -1.0)));
        assertEquals("Nov–Feb", p("x", 11, 2, 1, null).periodo());
        assertEquals("Ene–14", p("x", 1, 14, 1, null).periodo());
    }

    @Test
    void reglasEvento() {
        ProtocolosServicio.validarEvento(new EventoProtocolo(0, 1, -60, "", "Preparación de terreno", 0, false, 0));
        ProtocolosServicio.validarEvento(new EventoProtocolo(0, 1, 300, "Vegetativo", "Foliar", 400, false, 0));
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validarEvento(new EventoProtocolo(0, 1, -400, "",
                "x", 0, false, 0)));
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validarEvento(new EventoProtocolo(0, 1, 10, "",
                " ", 0, false, 0)), "sin descripción");
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validarEvento(new EventoProtocolo(0, 1, 10, "",
                "x", -5, false, 0)));
        assertThrows(ErrorNegocio.class, () -> ProtocolosServicio.validarEvento(new EventoProtocolo(0, 0, 10, "",
                "x", 0, false, 0)));
    }

    @Test
    void escriturasSeDeshacen() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        try (Connection real = PoolConexiones.obtenerConexion()) {
            real.setAutoCommit(false);
            // close, commit y setAutoCommit no llegan a la conexión real: todo queda en la transacción de la prueba
            Connection c = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (px, m, args) -> switch (m.getName()) {
                case "close", "commit", "setAutoCommit" -> null;
                case "getAutoCommit" -> false;
                default -> m.invoke(real, args);
            });
            List<String> anotado = new ArrayList<>();
            ProtocolosServicio s = new ProtocolosServicio(() -> c, (t, o, i) -> anotado.add(t + " " + o + " " + i));
            try {
                List<Protocolo> l = s.listar(0);
                assumeTrue(!l.isEmpty(), "sin protocolos");
                assertFalse(s.cultivos().isEmpty());
                // un protocolo válido para actualizar
                Protocolo x = null;
                for (Protocolo q : l) {
                    if (q.mesInicio() >= 1 && q.mesInicio() <= 12 && q.mesFin() >= 1 && q.mesFin() <= 12
                            && q.densidad() > 0) {
                        x = q;
                        break;
                    }
                }
                assumeTrue(x != null, "sin protocolo válido");
                Protocolo y = x;
                s.guardar(new Protocolo(y.id(), y.nombre() + " (prueba)", "desc", y.idCultivo(), "", y.mesInicio(),
                        y.mesFin(), y.densidad(), y.rendimiento(), y.activo(), 0, false));
                assertTrue(s.leer(y.id()).nombre().endsWith("(prueba)"));
                // nombre repetido en el mismo cultivo
                for (Protocolo otro : l) {
                    if (otro.id() != y.id() && otro.idCultivo() == y.idCultivo()) {
                        assertThrows(ErrorNegocio.class, () -> s.guardar(new Protocolo(y.id(), otro.nombre()
                                .toLowerCase(), "", y.idCultivo(), "", y.mesInicio(), y.mesFin(), y.densidad(), null,
                                true, 0, false)));
                        break;
                    }
                }
                List<EventoProtocolo> ev = s.eventos(y.id());
                if (!ev.isEmpty()) {
                    EventoProtocolo e = ev.get(0);
                    boolean usa = s.usaInduccion(y.id());
                    if (usa) {
                        s.guardarEvento(new EventoProtocolo(e.id(), e.idProtocolo(), e.dds(), e.fase(), e.descripcion(),
                                e.aguaHa(), true, 0));
                        long marcadas = s.eventos(y.id()).stream().filter(EventoProtocolo::induccion).count();
                        assertEquals(1, marcadas, "una sola inducción");
                    } else {
                        assertThrows(ErrorNegocio.class, () -> s.guardarEvento(new EventoProtocolo(e.id(),
                                e.idProtocolo(), e.dds(), e.fase(), e.descripcion(), e.aguaHa(), true, 0)));
                    }
                    s.cambiarFase(e.id(), "Fase de prueba");
                    List<InsumoProtocolo> ins = s.insumos(e.id());
                    if (!ins.isEmpty()) {
                        s.cambiarDosis(ins.get(0).id(), 12.5);
                        assertEquals(12.5, s.insumos(e.id()).stream().filter(i -> i.id() == ins.get(0).id())
                                .findFirst().orElseThrow().dosis(), 1e-6);
                        assertThrows(ErrorNegocio.class, () -> s.cambiarDosis(ins.get(0).id(), -1));
                        // ya está: no se vuelve a agregar (sin alta)
                        assertEquals(0, s.agregarInsumos(e.id(), List.of(ins.get(0).idInsumo())));
                    }
                }
                s.cambiarFertilidad(y.id(), "MEDIA");
                assertEquals("MEDIA", s.ajustes(y.id()).fertilidad());
                assertThrows(ErrorNegocio.class, () -> s.cambiarFertilidad(y.id(), "RARA"));
                // ajustes juntos: zona del cultivo sí, de otro cultivo no
                List<ProtocolosServicio.Zona> zonas = s.zonas();
                assertNotNull(s.analisisSuelo());
                for (ProtocolosServicio.Zona z : zonas) {
                    if (z.idCultivo() == y.idCultivo()) {
                        s.guardarAjustes(y.id(), new ProtocolosServicio.Ajustes(z.id(), "ALTA", null));
                        assertEquals(z.id(), s.ajustes(y.id()).idBalanceIdeal());
                        assertEquals("ALTA", s.ajustes(y.id()).fertilidad());
                        break;
                    }
                }
                for (ProtocolosServicio.Zona z : zonas) {
                    if (z.idCultivo() != y.idCultivo()) {
                        assertThrows(ErrorNegocio.class, () -> s.guardarAjustes(y.id(),
                                new ProtocolosServicio.Ajustes(z.id(), null, null)));
                        break;
                    }
                }
                s.cambiarAnalisisSuelo(y.id(), null);
                assertEquals(null, s.ajustes(y.id()).idAnalisisSuelo());
                // eliminar: bloqueado si lo usan lotes
                for (Protocolo q : l) {
                    try {
                        s.eliminar(q.id());
                        assertEquals(null, s.leer(q.id()));
                    } catch (ErrorNegocio e) {
                        assertTrue(e.getMessage().contains("lote"), e.getMessage());
                    }
                }
                assertNotNull(anotado.get(0));
                assertTrue(anotado.get(0).startsWith("cat_protocolos_nutricion UPDATE"), anotado.toString());
            } finally {
                real.rollback();
                real.setAutoCommit(true);
            }
        }
    }

    @Test
    void repetidosSeSenalan() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        ProtocolosServicio s = new ProtocolosServicio((t, o, i) -> {
            throw new AssertionError("no debió anotar");
        });
        for (Protocolo p : s.listar(0)) {
            for (EventoProtocolo e : s.eventos(p.id())) {
                List<InsumoProtocolo> ins = s.insumos(e.id());
                long distintos = ins.stream().map(InsumoProtocolo::idInsumo).distinct().count();
                assertEquals(distintos < ins.size(), ins.stream().anyMatch(InsumoProtocolo::repetido),
                        "evento " + e.id());
            }
        }
    }

    /** Lecturas de «Crear desde programa» y sus rechazos antes de escribir; «Asignar etapas» sin cambios no escribe. */
    @Test
    void desdeProgramaYFasesSinAltas() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host");
        PoolConexiones.asegurar(host);
        try (Connection real = PoolConexiones.obtenerConexion()) {
            real.setAutoCommit(false);
            Connection c = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (px, m, args) -> switch (m.getName()) {
                case "close", "commit", "setAutoCommit" -> null;
                case "getAutoCommit" -> false;
                default -> m.invoke(real, args);
            });
            ProtocolosServicio s = new ProtocolosServicio(() -> c, (t, o, i) -> {
                throw new AssertionError("no debió anotar " + t + " " + o + " " + i);
            });
            try {
                DesdePrograma.Programa prog = null;
                for (int emp = 1; emp <= 20 && prog == null; emp++) {
                    for (DesdePrograma.Programa q : s.programas(emp)) {
                        if (q.aplicaciones() > 1 && q.idCultivo() > 0 && q.densidad() > 0) {
                            prog = q;
                            break;
                        }
                    }
                }
                assumeTrue(prog != null, "sin programa con aplicaciones");
                DesdePrograma.Plan plan = s.planDesdePrograma(prog.id(), prog.primera());
                assertEquals(prog.aplicaciones(), plan.eventos().size());
                assertEquals(0, plan.eventos().get(0).dds());
                DesdePrograma.Programa pr = prog;
                assertThrows(ErrorNegocio.class, () -> s.crearDesdePrograma(pr.id(), "x", pr.ultima().plusDays(1)));
                for (Protocolo otro : s.listar(pr.idCultivo())) {
                    ErrorNegocio rep = assertThrows(ErrorNegocio.class,
                            () -> s.crearDesdePrograma(pr.id(), otro.nombre().toUpperCase(), pr.primera()));
                    assertTrue(rep.getMessage().contains("Ya hay"), rep.getMessage());
                    break;
                }
                // asignar las mismas fases que ya tienen: nada cambia ni se audita
                for (Protocolo q : s.listar(0)) {
                    java.util.Map<Integer, String> mismas = new java.util.LinkedHashMap<>();
                    for (EventoProtocolo e : s.eventos(q.id())) {
                        mismas.put(e.id(), e.fase());
                    }
                    assertEquals(0, s.cambiarFases(mismas));
                }
            } finally {
                real.rollback();
            }
        }
    }
}
