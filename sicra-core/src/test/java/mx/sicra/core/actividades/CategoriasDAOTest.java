package mx.sicra.core.actividades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link CategoriasDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL). Todo
 * en UNA transacción que se revierte.
 */
class CategoriasDAOTest {

    Connection real;
    CategoriasDAO dao;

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
        dao = new CategoriasDAO(() -> enTransaccion);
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
    void conteosCuadran() throws Exception {
        var cats = dao.categorias();
        var acts = dao.actividades();
        assertFalse(cats.isEmpty());
        assertEquals(acts.size(), cats.stream().mapToInt(Categoria::actividades).sum());
        assertEquals(acts.stream().mapToInt(Actividad::usos).sum(), cats.stream().mapToInt(Categoria::usos).sum());
        assertTrue(acts.stream().anyMatch(a -> a.usos() > 0 && a.ultimoUso() != null));
    }

    @Test
    void altaBajaEnCascadaYBorrado() throws Exception {
        int c = dao.insertarCategoria(new DatosCategoria("ZZ PRUEBA CAT", "", false));
        int a = dao.insertarActividad(new DatosActividad("ZZ ACT", "", c));
        Categoria k = dao.buscarCategoria(c).orElseThrow();
        assertEquals(1, k.actividades());
        assertEquals(0, k.usos());
        dao.cambiarActivoCategoria(c, false, true);
        assertFalse(dao.buscarActividad(a).orElseThrow().activo());
        dao.actualizarActividad(a, new DatosActividad("ZZ ACT 2", "algo", c));
        assertEquals("ZZ ACT 2", dao.buscarActividad(a).orElseThrow().nombre());
        dao.borrarActividad(a);
        dao.borrarCategoria(c);
        assertTrue(dao.buscarCategoria(c).isEmpty());
    }
}
