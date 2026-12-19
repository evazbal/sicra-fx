package mx.sicra.core.variedades;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.List;
import mx.sicra.core.cultivos.CatalogoCultivos;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.datos.PoolConexiones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * {@link VariedadDAO} contra un servidor real, SOLO con {@code -Dsicra.prueba.host=<host>} (base LOCAL). Todo
 * en UNA transacción que se revierte: la conexión del DAO ignora commit, setAutoCommit y close.
 */
class VariedadDAOTest {

    Connection real;
    VariedadDAO dao;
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
        dao = new VariedadDAO(() -> enTransaccion);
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
        List<Variedad> todas = dao.listar(null);
        assertFalse(todas.isEmpty());
        for (Variedad v : todas) {
            assertEquals(v.melgas(), dao.usos(v.id()).melgas(), v.toString());
            assertEquals(v, dao.buscar(v.id()).orElseThrow());
            assertEquals(v.id(), dao.buscarPorNombre(v.idCultivo(), v.nombre().toLowerCase()).orElseThrow().id());
            assertTrue(dao.listar(v.idCultivo()).contains(v));
            assertTrue(dao.existeCultivo(v.idCultivo()));
        }
        assertFalse(cultivos.activos().isEmpty());
    }

    @Test
    void altaEdicionYBorradoDeUnaLibre() throws Exception {
        Cultivo c = cultivos.activos().get(0);
        int id = dao.insertar(new DatosVariedad("ZZ PRUEBA SICRA", c.id(), TipoVariedad.HIBRIDO, "OBTENTOR X", 95));
        Variedad v = dao.buscar(id).orElseThrow();
        assertEquals(TipoVariedad.HIBRIDO, v.tipo());
        assertEquals(95, v.diasAMadurez());
        assertEquals("OBTENTOR X", v.obtentor());
        assertFalse(dao.usos(id).enUso());

        dao.actualizar(id, new DatosVariedad("ZZ PRUEBA SICRA 2", c.id(), TipoVariedad.CLON, null, null));
        v = dao.buscar(id).orElseThrow();
        assertEquals("ZZ PRUEBA SICRA 2", v.nombre());
        assertNull(v.obtentor());
        assertNull(v.diasAMadurez());

        dao.borrar(id);
        assertTrue(dao.buscar(id).isEmpty());
    }

    @Test
    void renombrarCorrigeSoloLosProgramasConElNombreExacto() throws Exception {
        Variedad usada = dao.listar(null).stream().max(Comparator.comparingInt(Variedad::melgas)).orElseThrow();
        assumeTrue(usada.melgas() > 0, "la base no tiene variedades con melgas");
        String anterior = usada.nombre();
        int exactos = contar("SELECT COUNT(*) FROM prognut WHERE Variedad = BINARY ?", anterior);
        int combinados = contar("SELECT COUNT(*) FROM prognut WHERE Variedad <> BINARY ? AND Variedad LIKE CONCAT('%', ?, '%')",
                anterior);
        assertEquals(exactos, dao.usos(usada.id()).programas());

        DatosVariedad nuevo = new DatosVariedad("ZZ RENOMBRADA", usada.idCultivo(), usada.tipo(), usada.obtentor(),
                usada.diasAMadurez());
        dao.actualizar(usada.id(), nuevo);

        assertEquals("ZZ RENOMBRADA", dao.buscar(usada.id()).orElseThrow().nombre());
        assertEquals(usada.melgas(), dao.buscar(usada.id()).orElseThrow().melgas());   // melgas por id: intactas
        assertEquals(exactos, contar("SELECT COUNT(*) FROM prognut WHERE Variedad = BINARY ?", "ZZ RENOMBRADA"));
        assertEquals(0, contar("SELECT COUNT(*) FROM prognut WHERE Variedad = BINARY ?", anterior));
        assertEquals(combinados, contar("SELECT COUNT(*) FROM prognut WHERE Variedad <> BINARY ? "
                + "AND Variedad LIKE CONCAT('%', ?, '%')", anterior));   // "MD2 Y CAYENA" no se tocó
    }

    private int contar(String sql, String valor) throws SQLException {
        try (PreparedStatement ps = real.prepareStatement(sql)) {
            int n = (int) sql.chars().filter(ch -> ch == '?').count();
            for (int i = 1; i <= n; i++) {
                ps.setString(i, valor);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
