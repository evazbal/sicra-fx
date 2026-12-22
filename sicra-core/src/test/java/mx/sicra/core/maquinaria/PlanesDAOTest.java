package mx.sicra.core.maquinaria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link PlanesDAO} contra la base LOCAL ({@code -Dsicra.prueba.host}), en una transacción que se revierte. */
class PlanesDAOTest {

    Connection real;
    PlanesDAO dao;
    MaquinariaDAO equipos;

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
        dao = new PlanesDAO(() -> enTransaccion);
        equipos = new MaquinariaDAO(() -> enTransaccion);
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

    @Test
    void planesPerfilesYReferencias() throws Exception {
        int eq = equipos.insertarEquipo(8, new DatosEquipo("PRUEBA-PLAN", TipoEquipo.TRACTOR, "X", "Y", null,
                UnidadUso.HORAS, EstatusEquipo.ACTIVO, null, null, null, ""));
        int s1 = equipos.insertarServicio(new DatosServicio("PRUEBA servicio 1", "", AplicaA.TODOS));
        int s2 = equipos.insertarServicio(new DatosServicio("PRUEBA servicio 2", "", AplicaA.TODOS));
        CriterioMtto c = new CriterioMtto(250.0, 6, 25.0, 15);
        List<Integer> ids = dao.insertarPlanes(eq, List.of(new DatosPlan(s1, c, LocalDate.of(2026, 12, 1), 100.0, true),
                new DatosPlan(s2, new CriterioMtto(null, 3, null, null), LocalDate.of(2026, 12, 1), null, true)));
        assertEquals(2, dao.planes(eq).size());
        dao.actualizarPlan(ids.get(1), new DatosPlan(s2, new CriterioMtto(null, 3, null, 7), LocalDate.of(2026, 12, 1),
                null, false));
        assertEquals(7, dao.plan(ids.get(1)).orElseThrow().criterio().margenDias());
        assertEquals(0, dao.mantenimientos(eq, s1));
        // solo los planes activos entran a las alertas; la referencia es la base del plan
        var refs = dao.referencias(8).stream().filter(a -> a.idMaquinaria() == eq).toList();
        assertEquals(1, refs.size());
        assertEquals(100.0, refs.get(0).lecturaReferencia(), 1e-9);
        assertEquals("(PRUEBA-PLAN) X Y", refs.get(0).equipo());

        int perfil = dao.insertarPerfil(new DatosPerfil("PRUEBA perfil", "d", AplicaA.MOTORIZADO, true),
                List.of(new RenglonPerfil(0, 0, s1, "", c)));
        assertEquals(1, dao.perfil(perfil).orElseThrow().servicios());
        int r = dao.insertarRenglon(perfil, s2, new CriterioMtto(null, 12, null, null));
        dao.actualizarRenglon(r, s2, new CriterioMtto(null, 6, null, null));
        assertEquals(2, dao.renglones(perfil).size());
        assertTrue(dao.perfilPorNombre("prueba PERFIL").isPresent());
        dao.borrarPerfil(perfil);
        assertTrue(dao.renglones(perfil).isEmpty());
        dao.borrarPlan(ids.get(0));
        assertEquals(1, dao.planes(eq).size());
    }
}
