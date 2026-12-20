package mx.sicra.core.personal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link CatalogoPersonalDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL).
 * Todo en UNA transacción que se revierte.
 */
class CatalogoPersonalDAOTest {

    Connection real;
    CatalogoPersonalDAO dao;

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
        dao = new CatalogoPersonalDAO(() -> enTransaccion);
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

    int uno(String sql) throws Exception {
        try (PreparedStatement ps = real.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            rs.next();
            return rs.getInt(1);
        }
    }

    @Test
    void listaCompletaYCoherente() throws Exception {
        List<FichaEmpleado> l = dao.listar();
        assertEquals(uno("SELECT COUNT(*) FROM personal"), l.size());
        for (FichaEmpleado f : l.subList(0, Math.min(25, l.size()))) {
            assertEquals(f, dao.buscar(f.id()).orElseThrow());
            assertTrue(dao.buscarPorNombre(f.nombre().toLowerCase()).contains(f));
        }
        List<ResumenGrupo> g = dao.grupos();
        assertEquals(uno("SELECT COUNT(*) FROM grupotrabajo"), g.size());
        assertEquals(l.size(), g.stream().mapToInt(ResumenGrupo::total).sum()
                + (int) l.stream().filter(f -> f.grupo().isEmpty()).count());
        // Con fecha de última participación ⇒ tiene participaciones (la inversa no: el móvil no da fecha).
        assertTrue(l.stream().filter(f -> f.ultimaParticipacion() != null).allMatch(f -> f.participaciones() > 0));
    }

    @Test
    void altaEdicionBajaYBorrado() throws Exception {
        int idMun = uno("SELECT MIN(idMunicipio) FROM municipios");
        int idGrupo = dao.insertarGrupo("ZZ GRUPO PRUEBA SICRA");
        assertEquals(new ResumenGrupo(idGrupo, "ZZ GRUPO PRUEBA SICRA", 0, 0), dao.buscarGrupo(idGrupo).orElseThrow());
        assertEquals(idGrupo, dao.buscarGrupoPorNombre("zz grupo prueba sicra").orElseThrow().id());

        int id = dao.insertar(new DatosEmpleado("ZZ PRUEBA SICRA", idMun, "", "9211234567", null, null, null, idGrupo));
        FichaEmpleado f = dao.buscar(id).orElseThrow();
        assertEquals("", f.localidad());
        assertEquals("9211234567", f.telParticular());
        assertNull(f.telContacto());
        assertTrue(f.activo());
        assertEquals(0, f.participaciones());
        assertNull(f.ultimaParticipacion());
        assertEquals(1, dao.buscarGrupo(idGrupo).orElseThrow().activos());

        dao.actualizar(id, new DatosEmpleado("ZZ PRUEBA SICRA 2", idMun, "LOC", null, "2291234567", "XAXX010101000",
                null, idGrupo));
        f = dao.buscar(id).orElseThrow();
        assertEquals("ZZ PRUEBA SICRA 2", f.nombre());
        assertNull(f.telParticular());
        assertEquals("XAXX010101000", f.rfc());

        dao.cambiarActivo(id, false);
        assertFalse(dao.buscar(id).orElseThrow().activo());
        assertEquals(1, dao.buscarGrupo(idGrupo).orElseThrow().bajas());

        dao.borrar(id);
        assertTrue(dao.buscar(id).isEmpty());
        dao.renombrarGrupo(idGrupo, "ZZ GRUPO PRUEBA 2");
        assertEquals("ZZ GRUPO PRUEBA 2", dao.buscarGrupo(idGrupo).orElseThrow().nombre());
        dao.borrarGrupo(idGrupo);
        assertTrue(dao.buscarGrupo(idGrupo).isEmpty());
        assertTrue(dao.existeMunicipio(idMun));
        assertFalse(dao.existeMunicipio(-1));
    }

    @Test
    void conParticipacionTieneFecha() throws Exception {
        int id = uno("SELECT idEmpleado FROM manoobraactividad LIMIT 1");
        FichaEmpleado f = dao.buscar(id).orElseThrow();
        assertTrue(f.participaciones() > 0);
        assertTrue(f.ultimaParticipacion() != null);
    }
}
