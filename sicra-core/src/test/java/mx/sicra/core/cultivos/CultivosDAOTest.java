package mx.sicra.core.cultivos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.Connection;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link CultivosDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL). Todo
 * en UNA transacción que se revierte.
 */
class CultivosDAOTest {

    Connection real;
    CultivosDAO dao;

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
        dao = new CultivosDAO(() -> enTransaccion);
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
    void listarTraeGrupoCeYUsos() throws Exception {
        var todos = dao.listar();
        assertFalse(todos.isEmpty());
        var pina = dao.buscar(1).orElseThrow();
        assertTrue(pina.grupo().induccionFloral());
        assertTrue(pina.datos().ce().tieneRangos());
        assertTrue(pina.usos().stream().anyMatch(u -> u.tabla().equals("lotes")), pina.usos().toString());
        assertTrue(pina.usos().stream().noneMatch(u -> u.tabla().equals("cultivo_ce_referencia")
                || u.tabla().equals("v_tren_melga")));
    }

    @Test
    void altaCeEdicionBajaYBorrado() throws Exception {
        int g = dao.grupos().get(0).id();
        ReferenciaCE ce = new ReferenciaCE(new BigDecimal("1.50"), new BigDecimal("2.00"), null, null, null, null,
                "Fúlvicos", null, null, null);
        int id = dao.insertar(new DatosCultivo("ZZ PRUEBA CULTIVO", "Plantae prueba", g, true, ce));
        FichaCultivo f = dao.buscarPorNombre(" zz prueba cultivo ").orElseThrow();
        assertEquals(id, f.id());
        assertTrue(f.activo());
        assertTrue(f.usos().isEmpty());
        assertEquals(new BigDecimal("2.00"), f.datos().ce().foliarMax());
        assertEquals("Fúlvicos", f.datos().ce().mitigantes());

        dao.actualizar(id, new DatosCultivo("ZZ PRUEBA 2", null, g, false, ReferenciaCE.VACIA));
        f = dao.buscar(id).orElseThrow();
        assertEquals("ZZ PRUEBA 2", f.nombre());
        assertNull(f.datos().nombreCientifico());
        assertSame(ReferenciaCE.VACIA, f.datos().ce());      // la fila de CE se borró

        dao.cambiarActivo(id, false);
        assertFalse(dao.buscar(id).orElseThrow().activo());
        dao.borrar(id);
        assertTrue(dao.buscar(id).isEmpty());
    }
}
