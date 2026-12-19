package mx.sicra.core.ciclos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link CicloDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (úsese la base
 * LOCAL). Todo corre en UNA transacción que se revierte al final: la conexión que recibe el DAO ignora
 * commit, setAutoCommit y close, así que ningún cambio queda en la base.
 */
class CicloDAOTest {

    Connection real;
    CicloDAO dao;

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
        dao = new CicloDAO(() -> enTransaccion);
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
    void listaConResumenCoherente() throws Exception {
        List<Ciclo> ciclos = dao.listar();
        assertFalse(ciclos.isEmpty());
        for (Ciclo c : ciclos) {
            assertTrue(c.lotesActivos() <= c.lotes() && c.superficie() >= 0, c.toString());
            assertEquals(c.lotes(), dao.usos(c.id()).lotes());
            assertEquals(c, dao.buscar(c.id()).orElseThrow());
            assertEquals(c.id(), dao.buscarPorNombre(c.nombre()).orElseThrow().id());
        }
        for (int i = 1; i < ciclos.size(); i++) {   // del más reciente al más antiguo
            assertTrue(ciclos.get(i - 1).nombre().compareTo(ciclos.get(i).nombre()) >= 0);
        }
    }

    @Test
    void insertaYBorraUnCicloLibre() throws Exception {
        int id = dao.insertar("2098-2099");
        Ciclo c = dao.buscar(id).orElseThrow();
        assertEquals("2098-2099", c.nombre());
        assertEquals(0, c.lotes());
        assertFalse(dao.usos(id).enUso());
        dao.borrar(id);
        assertTrue(dao.buscar(id).isEmpty());
    }

    @Test
    void renombrarActualizaLasCopiasEnLotesYProgramas() throws Exception {
        Ciclo conLotes = dao.listar().stream().max(Comparator.comparingInt(Ciclo::lotes)).orElseThrow();
        assumeTrue(conLotes.lotes() > 0, "la base no tiene ciclos con lotes");
        String anterior = conLotes.nombre();
        int programas = contar("SELECT COUNT(*) FROM prognut WHERE Ciclo = ?", anterior);

        dao.renombrar(conLotes.id(), "2098-2100");

        assertEquals("2098-2100", dao.buscar(conLotes.id()).orElseThrow().nombre());
        assertEquals(conLotes.lotes(), contar("SELECT COUNT(*) FROM lotes WHERE idCiclo = " + conLotes.id()
                + " AND Ciclo = ?", "2098-2100"));
        assertEquals(0, contar("SELECT COUNT(*) FROM lotes WHERE idCiclo = " + conLotes.id()
                + " AND Ciclo = ?", anterior));
        assertEquals(programas, contar("SELECT COUNT(*) FROM prognut WHERE Ciclo = ?", "2098-2100"));
        assertEquals(0, contar("SELECT COUNT(*) FROM prognut WHERE Ciclo = ?", anterior));
        assertEquals(programas, dao.usos(conLotes.id()).programas());
    }

    private int contar(String sql, String valor) throws SQLException {
        try (PreparedStatement ps = real.prepareStatement(sql)) {
            ps.setString(1, valor);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
