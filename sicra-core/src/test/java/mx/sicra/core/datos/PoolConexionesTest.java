package mx.sicra.core.datos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * La prueba contra un servidor real solo corre si se indica el host:
 * {@code ./mvnw test -Dsicra.prueba.host=127.0.0.1}. Únicamente ejecuta {@code SELECT 1} (solo lectura).
 */
class PoolConexionesTest {

    @AfterEach
    void cerrar() {
        PoolConexiones.cerrar();
    }

    @Test
    void sinPoolNoEntregaConexiones() {
        assertFalse(PoolConexiones.disponible());
        assertThrows(SQLException.class, PoolConexiones::obtenerConexion);
    }

    @Test
    void conectaYReutilizaElMismoPool() throws Exception {
        String host = System.getProperty("sicra.prueba.host");
        assumeTrue(host != null && !host.isBlank(), "sin -Dsicra.prueba.host: se omite la prueba con servidor");
        assertTrue(PoolConexiones.asegurar(host));
        assertFalse(PoolConexiones.asegurar(host), "con el mismo host no debe crear otro pool");
        try (Connection c = PoolConexiones.obtenerConexion();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT 1")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt(1));
        }
    }
}
