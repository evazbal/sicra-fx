package mx.sicra.core.melgas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link MelgasSeleccionDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>}. Solo lee. */
class MelgasSeleccionDAOTest {

    MelgasSeleccionDAO dao;

    @BeforeEach
    void abrir() {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
        dao = new MelgasSeleccionDAO();
    }

    @AfterEach
    void cerrar() {
        PoolConexiones.cerrar();
    }

    @Test
    void listaLotesActivosYUnLote() throws Exception {
        List<MelgaElegible> activas = dao.listar(0, false);
        assumeTrue(!activas.isEmpty(), "base sin melgas activas");
        MelgaElegible una = activas.get(0);
        assertFalse(una.lote().isEmpty());
        List<MelgaElegible> delLote = dao.listar(una.idLote(), false);
        assertTrue(delLote.stream().allMatch(m -> m.idLote() == una.idLote()));
        assertEquals(una.id(), dao.buscar(una.id()).orElseThrow().id());
        assertTrue(dao.buscar(-1).isEmpty());
        assertTrue(activas.stream().noneMatch(MelgaElegible::loteCerrado));
        List<MelgaElegible> todas = dao.listar(0, true);
        assertTrue(todas.size() >= activas.size());
    }
}
