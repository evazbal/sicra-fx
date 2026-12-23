package mx.sicra.core.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Contra la BD local, dentro de una transacción que se deshace al final. */
class InterpretacionesDAOTest {

    Connection real;
    InterpretacionesDAO dao;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        Connection enTransaccion = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, a) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit", "rollback" -> null;
                    default -> m.invoke(real, a);
                });
        dao = new InterpretacionesDAO(() -> enTransaccion);
    }

    @AfterEach
    void cerrar() throws Exception {
        if (real != null) {
            real.rollback();
            real.setAutoCommit(true);
            real.close();
        }
        PoolConexiones.cerrar();
    }

    @Test
    void guardaYLeeElHistorialMasRecientePrimero() throws Exception {
        int idFalso = -987654;   // ningún análisis real usa ids negativos
        int a = dao.guardar(TipoInterpretacion.FOLIAR, idFalso, new InterpretacionGuardada(0,
                LocalDateTime.of(2026, 12, 1, 8, 0), "m1", "base", "primera", null, null));
        int b = dao.guardar(TipoInterpretacion.FOLIAR, idFalso, new InterpretacionGuardada(0,
                LocalDateTime.of(2026, 12, 2, 8, 0), "m2", "base", "segunda", "foliar_dop", 3));
        assertTrue(a > 0 && b > a);
        List<InterpretacionGuardada> h = dao.historial(TipoInterpretacion.FOLIAR, idFalso);
        assertEquals(2, h.size());
        assertEquals("segunda", h.get(0).texto());
        assertEquals(3, h.get(0).promptVersion());
        assertEquals(LocalDateTime.of(2026, 12, 2, 8, 0), h.get(0).fecha());
        assertNull(h.get(1).promptVersion());
        assertTrue(dao.historial(TipoInterpretacion.SUELO, idFalso).isEmpty());
    }
}
