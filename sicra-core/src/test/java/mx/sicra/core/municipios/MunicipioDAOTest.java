package mx.sicra.core.municipios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link MunicipioDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL) y con
 * la V237 aplicada ({@code cat_estado}). Todo en UNA transacción que se revierte.
 */
class MunicipioDAOTest {

    Connection real;
    MunicipioDAO dao;

    @BeforeEach
    void abrir() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        real = PoolConexiones.obtenerConexion();
        try (ResultSet rs = real.getMetaData().getTables(real.getCatalog(), null, "cat_estado", null)) {
            assumeTrue(rs.next(), "la base aún no tiene la V237 (cat_estado): se omite");
        }
        real.setAutoCommit(false);
        Connection enTransaccion = (Connection) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Connection.class}, (p, m, args) -> switch (m.getName()) {
                    case "close", "commit", "setAutoCommit" -> null;
                    case "getAutoCommit" -> false;
                    default -> m.invoke(real, args);
                });
        dao = new MunicipioDAO(() -> enTransaccion);
    }

    @AfterEach
    void revertir() throws Exception {
        if (real != null) {
            if (!real.getAutoCommit()) {
                real.rollback();
                real.setAutoCommit(true);
            }
            real.close();
        }
        PoolConexiones.cerrar();
    }

    @Test
    void treintaYDosEstados() throws Exception {
        List<Estado> e = dao.estados();
        assertEquals(32, e.size());
        assertTrue(e.contains(new Estado(30, "Veracruz", "Ver.")));
        assertTrue(dao.existeEstado(20));
        assertFalse(dao.existeEstado(33));
    }

    @Test
    void listaCoherenteConSusUsos() throws Exception {
        for (Municipio m : dao.listar()) {
            assertEquals(m.usos(), dao.usos(m.id()), m.toString());
            assertEquals(m, dao.buscar(m.id()).orElseThrow());
            if (m.idEstado() != null) {
                assertEquals(m.id(), dao.buscarPorNombre(m.idEstado(), m.nombre().toLowerCase()).orElseThrow().id());
            }
        }
    }

    @Test
    void altaEdicionYBorradoDeUnoLibre() throws Exception {
        int id = dao.insertar(new DatosMunicipio("ZZ PRUEBA SICRA", 30));
        Municipio m = dao.buscar(id).orElseThrow();
        assertEquals("ZZ PRUEBA SICRA, Ver.", m.nombreCompleto());
        assertFalse(m.usos().enUso());

        dao.actualizar(id, new DatosMunicipio("ZZ PRUEBA SICRA 2", 20));
        assertEquals("ZZ PRUEBA SICRA 2, Oax.", dao.buscar(id).orElseThrow().nombreCompleto());

        dao.borrar(id);
        assertTrue(dao.buscar(id).isEmpty());
    }
}
