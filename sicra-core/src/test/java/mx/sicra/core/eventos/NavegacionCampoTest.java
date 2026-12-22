package mx.sicra.core.eventos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** {@link NavegacionCampo} contra la base LOCAL (solo lectura). */
class NavegacionCampoTest {

    @BeforeEach
    void abrir() {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        PoolConexiones.asegurar(host);
    }

    @AfterEach
    void cerrar() {
        PoolConexiones.cerrar();
    }

    private static int uno(String sql) throws Exception {
        try (Connection c = PoolConexiones.obtenerConexion(); ResultSet r = c.createStatement().executeQuery(sql)) {
            return r.next() ? r.getInt(1) : 0;
        }
    }

    /** Todos los predios de la empresa y todos los lotes de cada predio, con su programa y activos primero. */
    @Test
    void prediosYLotesComoEnLaBase() throws Exception {
        int idEmpresa = uno("SELECT idEmpresa FROM predios GROUP BY idEmpresa ORDER BY COUNT(*) DESC LIMIT 1");
        assumeTrue(idEmpresa > 0, "sin predios");
        NavegacionCampo n = new NavegacionCampo();
        List<PredioCampo> predios = n.predios(idEmpresa);
        assertEquals(uno("SELECT COUNT(*) FROM predios WHERE idEmpresa = " + idEmpresa), predios.size());
        for (PredioCampo p : predios) {
            List<LoteCampo> lotes = n.lotes(p.id());
            assertEquals(uno("SELECT COUNT(*) FROM lotes WHERE idPredio = " + p.id()), lotes.size(), p.nombre());
            boolean vioCerrado = false;
            for (LoteCampo l : lotes) {
                assertEquals(p.id(), l.idPredio());
                assertTrue(!(vioCerrado && l.activo()), "activos primero en " + p.nombre());
                vioCerrado |= !l.activo();
                assertEquals(uno("SELECT IFNULL(idProgNut, 0) FROM lotes WHERE idLote = " + l.id()), l.idPrograma());
            }
        }
    }
}
