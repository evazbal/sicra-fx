package mx.sicra.core.lotes;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link LotesServicio} + {@link LotesDAO} contra la base LOCAL, en una transacción que se revierte. */
class LotesServicioTest {

    Connection real;
    LotesServicio srv;
    LotesDAO dao;
    List<String> bitacora = new ArrayList<>();

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        Connection enTransaccion = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit", "rollback" -> null;
                    case "getAutoCommit" -> false;
                    default -> m.invoke(real, args);
                });
        dao = new LotesDAO(() -> enTransaccion, (t, o, id) -> bitacora.add(t + " " + o));
        srv = new LotesServicio(dao);
    }

    @AfterEach
    void revertir() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
        }
        PoolConexiones.cerrar();
    }

    private int uno(String sql) throws Exception {
        try (ResultSet rs = real.createStatement().executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private CapturaLote lote(int id, int idPredio, int idProg, Opcion ciclo, String nombre, double sup,
            CultivoLote cultivo, int idVariedad) {
        return new CapturaLote(id, idPredio, idProg, "PROG", ciclo.id(), ciclo.nombre(), nombre, sup, cultivo, null,
                LocalDate.of(2031, 5, 1), 240, null, 9000.0, 18.5, -96.25, null, SistemaCultivo.vacio(),
                LocalDate.of(2030, 9, 1), 60000, idVariedad);
    }

    @Test
    void predioLoteMelgaConSusReglas() throws Exception {
        int idEmpresa = uno("SELECT idEmpresa FROM predios ORDER BY idPredio LIMIT 1");
        int idMpio = uno("SELECT idMunicipio FROM municipios LIMIT 1");
        int idProg = uno("SELECT idProgNut FROM prognut ORDER BY idProgNut LIMIT 1");
        int idVar = uno("SELECT idVariedad FROM variedades ORDER BY idVariedad LIMIT 1");
        assumeTrue(idEmpresa > 0 && idMpio > 0 && idProg > 0 && idVar > 0, "faltan catálogos en la base local");
        Opcion ciclo = dao.ciclos().get(0);
        CultivoLote pina = dao.cultivos().stream().filter(CultivoLote::seSubdivideEnMelgas).findFirst().orElseThrow();
        CultivoLote granos = dao.cultivos().stream().filter(c -> !c.seSubdivideEnMelgas()).findFirst().orElse(null);

        // Predio rentado nuevo: se guarda (antes lo impedía la falta de vencimiento) y luego se recuerda.
        int idPredio = srv.guardarPredio(new Predio(0, idEmpresa, "ZZ PRUEBA", idMpio, "M", 10, "YO", "RENTADO"));
        assertTrue(idPredio > 0);
        Predio p = dao.predios(idEmpresa).stream().filter(x -> x.id() == idPredio).findFirst().orElseThrow();
        assertNotNull(srv.avisoVencimiento(p));

        // Vencimientos de renta: obligatoria, sin repetir fecha; el último quita el aviso; se corrigen y se borran.
        assertThrows(ErrorNegocio.class, () -> srv.guardarVencimientoRenta(p, 0, null));
        int v1 = srv.guardarVencimientoRenta(p, 0, LocalDate.of(2031, 12, 31));
        int v2 = srv.guardarVencimientoRenta(p, 0, LocalDate.of(2030, 12, 31));
        assertNull(srv.avisoVencimiento(p));
        assertEquals(LocalDate.of(2031, 12, 31), dao.ultimoVencimientoRenta(idPredio));
        ErrorNegocio rep = assertThrows(ErrorNegocio.class,
                () -> srv.guardarVencimientoRenta(p, v2, LocalDate.of(2031, 12, 31)));
        assertTrue(rep.getMessage().contains("ya está registrado"));
        srv.guardarVencimientoRenta(p, v2, LocalDate.of(2032, 6, 30));
        assertEquals(List.of(LocalDate.of(2031, 12, 31), LocalDate.of(2032, 6, 30)),
                dao.vencimientosRenta(idPredio).stream().map(VencimientoRenta::fecha).toList());
        assertEquals(Borrado.Predio.EN_USO_RENTA, srv.borrarPredio(idPredio));
        Predio propio = new Predio(idPredio, idEmpresa, "ZZ PRUEBA", idMpio, "M", 10, "YO", "PROPIO");
        assertThrows(ErrorNegocio.class, () -> srv.guardarVencimientoRenta(propio, 0, LocalDate.of(2033, 1, 1)),
                "a un predio que no es rentado no se le agregan");
        srv.guardarVencimientoRenta(propio, v1, LocalDate.of(2031, 11, 30));   // pero sí se corrigen
        srv.borrarVencimientoRenta(v1);
        srv.borrarVencimientoRenta(v2);
        assertThrows(ErrorNegocio.class, () -> srv.borrarVencimientoRenta(v2));
        assertTrue(dao.vencimientosRenta(idPredio).isEmpty());
        assertEquals(List.of("rentapredios INSERT", "rentapredios INSERT", "rentapredios UPDATE",
                "rentapredios UPDATE", "rentapredios DELETE", "rentapredios DELETE"), bitacora);
        bitacora.clear();

        // Lote de 6 ha; otro de 5 ha en el mismo ciclo rebasa las 10 ha del predio.
        int idLote = srv.guardarLote(lote(0, idPredio, idProg, ciclo, "ZZ L1", 6, pina, 0));
        assertEquals(List.of("lotes INSERT"), bitacora);
        ErrorNegocio e = assertThrows(ErrorNegocio.class,
                () -> srv.guardarLote(lote(0, idPredio, idProg, ciclo, "ZZ L2", 5, pina, 0)));
        assertTrue(e.getMessage().contains("rebasar"));
        // El predio no puede bajar de lo que suman sus lotes en el ciclo.
        assertThrows(ErrorNegocio.class, () -> srv.guardarPredio(
                new Predio(idPredio, idEmpresa, "ZZ PRUEBA", idMpio, "M", 5, "YO", "RENTADO")));
        // Cambiar el propio lote a 10 ha sí cabe (se descuentan sus 6).
        srv.guardarLote(lote(idLote, idPredio, idProg, ciclo, "ZZ L1", 10, pina, 0));
        Lote l = dao.lote(idLote);
        assertEquals(10, l.superficie(), 1e-4);
        assertEquals(pina.usaInduccionFloral() ? LocalDate.of(2031, 5, 1) : null, l.induccionObjetivo());
        assertNull(l.rendimientoObjetivo(), "el rendimiento objetivo solo aplica a granos");
        assertEquals(-96.25, l.longitud(), 1e-9);
        assertTrue(dao.melgas(idLote).isEmpty());
        assertNull(dao.melgaImplicita(idLote), "piña no lleva melga implícita");

        // Melgas: 7 + 4 ha rebasan las 10 del lote; con «Otro origen» hay que decir cuál.
        CapturaMelga m1 = new CapturaMelga(0, idLote, "ZZ-M1", 0, "", idVar, "V", 7, 420000, LocalDate.of(2030, 9, 1),
                false, false, null, null, false, null, false, pina.usaInduccionFloral());
        int idMelga = srv.guardarMelga(m1);
        assertThrows(ErrorNegocio.class, () -> srv.guardarMelga(new CapturaMelga(0, idLote, "ZZ-M2", 0, "", idVar,
                "V", 4, 1000, LocalDate.of(2030, 9, 1), false, false, null, null, false, null, false, false)));
        assertThrows(ErrorNegocio.class, () -> srv.guardarMelga(new CapturaMelga(idMelga, idLote, "ZZ-M1", 0, "",
                idVar, "V", 7, 420000, LocalDate.of(2030, 9, 1), false, false, null, null, true, " ", false, false)));
        srv.guardarMelga(new CapturaMelga(idMelga, idLote, "ZZ-M1", 0, "", idVar, "V", 7, 420000,
                LocalDate.of(2030, 9, 1), true, false, null, null, true, "VIVERO X ", false, false));
        Melga guardada = dao.melgas(idLote).get(0);
        assertEquals("VIVERO X", guardada.origenExterno());
        assertTrue(guardada.cosechada());
        assertEquals(60000, srv.resumen(l, pina, dao.melgas(idLote)).densidad(), 1e-6);

        // Bajas en orden: el predio y el lote no se borran mientras tengan dependientes.
        assertEquals(Borrado.Predio.EN_USO_LOTES, srv.borrarPredio(idPredio));
        assertEquals(Borrado.Lote.EN_USO_MELGAS, srv.borrarLote(idLote));
        assertEquals(Borrado.Melga.OK, srv.borrarMelga(idMelga));
        assertFalse(srv.cambiarEstado(l));
        assertFalse(dao.lote(idLote).activo());
        assertEquals(Borrado.Lote.OK, srv.borrarLote(idLote));
        assertEquals(Borrado.Predio.OK, srv.borrarPredio(idPredio));

        // Granos: la melga implícita se crea con el lote y se borra con él.
        if (granos != null) {
            int idP2 = srv.guardarPredio(new Predio(0, idEmpresa, "ZZ PRUEBA 2", idMpio, "M", 10, "YO", "PROPIO"));
            assertThrows(ErrorNegocio.class, () -> srv.guardarLote(new CapturaLote(0, idP2, idProg, "PROG", ciclo.id(),
                    ciclo.nombre(), "ZZ G", 3, granos, null, null, null, null, null, null, null, null, null,
                    LocalDate.of(2030, 9, 1), 0, idVar)), "granos exige densidad");
            int idG = srv.guardarLote(lote(0, idP2, idProg, ciclo, "ZZ G", 3, granos, idVar));
            MelgaImplicita im = dao.melgaImplicita(idG);
            assertEquals(180000, im.noPlantas());
            assertEquals(9000.0, dao.lote(idG).rendimientoObjetivo());
            assertTrue(dao.melgas(idG).isEmpty(), "la implícita no se lista");
            srv.guardarLote(lote(idG, idP2, idProg, ciclo, "ZZ G", 2, granos, idVar));
            assertEquals(120000, dao.melgaImplicita(idG).noPlantas());
            assertEquals(60000, srv.resumen(dao.lote(idG), granos, List.of()).densidad(), 1e-6);
            assertEquals(Borrado.Lote.OK, srv.borrarLote(idG));
            assertEquals(0, uno("SELECT COUNT(*) FROM melgas WHERE idLote = " + idG));
        }
    }
}
