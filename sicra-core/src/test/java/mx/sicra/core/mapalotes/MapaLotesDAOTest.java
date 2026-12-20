package mx.sicra.core.mapalotes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link MapaLotesDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL). Todo
 * en UNA transacción que se revierte.
 */
class MapaLotesDAOTest {

    Connection real;
    MapaLotesDAO dao;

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
        dao = new MapaLotesDAO(() -> enTransaccion);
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

    List<Integer> empresas() throws Exception {
        List<Integer> l = new ArrayList<>();
        try (PreparedStatement ps = real.prepareStatement("SELECT DISTINCT idEmpresa FROM predios");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                l.add(rs.getInt(1));
            }
        }
        return l;
    }

    @Test
    void listaSoloActivosYCoincideConLaMovilEnLosUbicados() throws Exception {
        for (int e : empresas()) {
            List<LoteEnMapa> lista = dao.listar(e);
            int activos;
            try (PreparedStatement ps = real.prepareStatement("SELECT COUNT(*) FROM lotes l JOIN predios p "
                    + "ON p.idPredio = l.idPredio WHERE l.StatusActivo = 1 AND p.idEmpresa = ?")) {
                ps.setInt(1, e);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    activos = rs.getInt(1);
                }
            }
            assertEquals(activos, lista.size(), "empresa " + e);
            for (LoteEnMapa l : lista) {
                assertEquals(l, dao.buscarActivo(l.idLote()).orElseThrow());
                assertTrue(l.hectareas() >= 0 && l.plantas() >= 0);
            }
        }
    }

    @Test
    void fijarUbicacionSeLeeIgual() throws Exception {
        LoteEnMapa l = null;
        for (int e : empresas()) {
            List<LoteEnMapa> lista = dao.listar(e);
            if (!lista.isEmpty()) {
                l = lista.get(0);
                break;
            }
        }
        assumeTrue(l != null, "no hay lotes activos");
        dao.fijarUbicacion(l.idLote(), 17.9876543, -95.1234567);
        LoteEnMapa nuevo = dao.buscarActivo(l.idLote()).orElseThrow();
        assertEquals(17.9876543, nuevo.latitud());
        assertEquals(-95.1234567, nuevo.longitud());
        assertEquals(l.conUbicacion(17.9876543, -95.1234567), nuevo);
    }
}
