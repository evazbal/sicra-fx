package mx.sicra.core.tiposplanta;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.List;
import mx.sicra.core.cultivos.CatalogoCultivos;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link TipoPlantaDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL). Todo
 * en UNA transacción que se revierte: la conexión del DAO ignora commit, setAutoCommit y close.
 */
class TipoPlantaDAOTest {

    Connection real;
    TipoPlantaDAO dao;
    CatalogoCultivos cultivos;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        real.setAutoCommit(false);
        Connection enTransaccion = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit" -> null;
                    case "getAutoCommit" -> false;
                    default -> m.invoke(real, args);
                });
        dao = new TipoPlantaDAO(() -> enTransaccion);
        cultivos = new CatalogoCultivos(() -> enTransaccion);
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
    void listaCoherenteConSusUsos() throws Exception {
        List<TipoPlanta> todos = dao.listar(null);
        assertFalse(todos.isEmpty());
        for (TipoPlanta t : todos) {
            assertEquals(t.melgas(), dao.melgas(t.id()), t.toString());
            assertEquals(t, dao.buscar(t.id()).orElseThrow());
            assertTrue(dao.listar(t.idCultivo()).contains(t));
            if (!t.nombre().isEmpty()) {
                assertTrue(dao.buscarPorNombre(t.idCultivo(), t.nombre().toLowerCase()).isPresent());
            }
        }
    }

    @Test
    void admiteSoloCultivosActivosConTipoDePlanta() throws Exception {
        for (Cultivo c : cultivos.activos()) {
            assertEquals(c.requiereTipoPlanta(), dao.cultivoAdmiteTipoPlanta(c.id()), c.nombre());
        }
        assertFalse(dao.cultivoAdmiteTipoPlanta(-1));
    }

    @Test
    void altaEdicionYBorradoDeUnoLibre() throws Exception {
        Cultivo c = cultivos.activos().stream().filter(Cultivo::requiereTipoPlanta).findFirst().orElseThrow();
        int id = dao.insertar(new DatosTipoPlanta("ZZ PRUEBA SICRA", c.id(), 412.35));
        TipoPlanta t = dao.buscar(id).orElseThrow();
        assertEquals(412.35, t.pesoMedio());           // FLOAT redondeado a 2 decimales al leer
        assertEquals(c.nombre(), t.cultivo());
        assertEquals(0, dao.melgas(id));

        dao.actualizar(id, new DatosTipoPlanta("ZZ PRUEBA SICRA 2", c.id(), null));
        t = dao.buscar(id).orElseThrow();
        assertEquals("ZZ PRUEBA SICRA 2", t.nombre());
        assertNull(t.pesoMedio());

        dao.borrar(id);
        assertTrue(dao.buscar(id).isEmpty());
    }
}
