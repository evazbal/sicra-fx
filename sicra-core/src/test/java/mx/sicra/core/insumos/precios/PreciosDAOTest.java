package mx.sicra.core.insumos.precios;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.core.servicio.ErrorNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link PreciosDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL). Todo en UNA
 * transacción que se revierte.
 */
class PreciosDAOTest {

    Connection real;
    PreciosDAO dao;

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
        dao = new PreciosDAO(() -> enTransaccion);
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

    int uno(String sql) throws Exception {
        try (PreparedStatement ps = real.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    @Test
    void lecturaUsosYRepetidos() throws Exception {
        var insumos = dao.insumos();
        assertFalse(insumos.isEmpty());
        int usado = uno("SELECT MIN(idPrecio) FROM insumosactividad");
        assumeTrue(usado > 0);
        var p = dao.precio(usado).orElseThrow();
        assertTrue(p.enUso());
        assertEquals(p.id(), dao.precios(dao.insumoDelPrecio(usado)).stream().filter(x -> x.id() == usado)
                .findFirst().orElseThrow().id());
        int conRepetido = uno("SELECT idInsumos FROM precioinsumos GROUP BY idInsumos, fecha HAVING COUNT(*) > 1 "
                + "LIMIT 1");
        if (conRepetido > 0) {
            assertTrue(insumos.stream().anyMatch(i -> i.id() == conRepetido && i.fechasRepetidas() > 0));
            assertTrue(dao.precios(conRepetido).stream().anyMatch(PrecioRegistrado::repetido));
        }
    }

    @Test
    void altaCorreccionYBorradoConLasReglas() throws Exception {
        int insumo = uno("SELECT MIN(idInsumos) FROM insumos WHERE Status = 1 AND COALESCE(es_mezcla, 0) = 0");
        PreciosServicio srv = new PreciosServicio(dao);
        LocalDate f = LocalDate.of(1999, 1, 2);
        var g = srv.alta(insumo, f, 383.737);
        assertEquals(383.737, dao.precio(g.idPrecio()).orElseThrow().precio(), 1e-9);
        assertThrows(ErrorNegocio.class, () -> srv.alta(insumo, f, 1));          // fecha ocupada
        srv.corregir(g.idPrecio(), f.plusDays(1), 400);
        assertEquals(f.plusDays(1), dao.precio(g.idPrecio()).orElseThrow().fecha());
        srv.borrar(g.idPrecio());
        assertTrue(dao.precio(g.idPrecio()).isEmpty());
        int usado = uno("SELECT MIN(idPrecio) FROM insumosactividad");
        assertThrows(SQLException.class, () -> dao.borrar(usado));               // la sentencia protege el uso
        assertTrue(dao.precio(usado).isPresent());
    }
}
