package mx.sicra.core.datos;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import mx.sicra.core.seguridad.Credenciales;

/**
 * Pool ÚNICO de conexiones (HikariCP) a la base de datos de SiCRA, compartido por Pineapple (vía
 * {@code DatabaseManager}) y por las pantallas JavaFX.
 *
 * <p>Parámetros heredados de {@code DatabaseManager}: 10 conexiones máximo / 2 en espera, tiempos cortos
 * (3 s) para responder rápido si el servidor está apagado o la VPN está lenta, y detección de fugas a los
 * 2 minutos. No muestra mensajes: los errores se informan con excepciones y cada interfaz decide cómo
 * avisar al usuario.</p>
 */
public final class PoolConexiones {

    private static volatile HikariDataSource fuente;
    /** Host del pool actual: vía rápida sin descifrar la URL cuando el servidor no cambió. */
    private static volatile String hostActual;

    private PoolConexiones() {
    }

    /**
     * Garantiza que exista un pool hacia {@code host}. Si ya hay uno hacia otro servidor (cambió
     * {@code config.conf}), lo cierra y crea el nuevo.
     *
     * @return {@code true} si se creó un pool nuevo en esta llamada
     * @throws RuntimeException si no se pudo crear (servidor apagado, credenciales, red)
     */
    public static boolean asegurar(String host) {
        if (fuente != null && host.equals(hostActual)) {
            return false; // caso común: se llama en cada new DatabaseManager()
        }
        return asegurarSincronizado(host);
    }

    private static synchronized boolean asegurarSincronizado(String host) {
        String url = Credenciales.urlJdbc(host);
        HikariDataSource actual = fuente;
        if (actual != null && !url.equals(actual.getJdbcUrl())) {
            System.out.println("[PoolConexiones] Cambió el servidor de base de datos; se reconstruye el pool.");
            cerrar();
            actual = null;
        }
        hostActual = host;
        if (actual == null) {
            fuente = crear(url);
            return true;
        }
        return false;
    }

    private static HikariDataSource crear(String url) {
        HikariConfig c = new HikariConfig();
        c.setJdbcUrl(url);
        c.setUsername(Credenciales.usuarioBD());
        c.setPassword(Credenciales.contrasenaBD());
        c.setMaximumPoolSize(10);
        c.setMinimumIdle(2);
        c.setIdleTimeout(30_000);
        c.setMaxLifetime(1_800_000);   // 30 min
        c.setValidationTimeout(2_000);
        c.setConnectionTimeout(3_000);
        c.setLeakDetectionThreshold(120_000); // registra en el log conexiones prestadas y no devueltas
        c.setConnectionTestQuery("SELECT 1");
        c.addDataSourceProperty("connectTimeout", "3000");
        c.addDataSourceProperty("socketTimeout", "3000");
        // Corrige alias/mayúsculas de columnas con CachedRowSet y MySQL.
        c.addDataSourceProperty("useOldAliasMetadataBehavior", "true");
        return new HikariDataSource(c);
    }

    /** El pool actual, o {@code null} si aún no se ha creado o falló. */
    public static DataSource fuenteActual() {
        return fuente;
    }

    /** {@code true} si hay un pool creado. */
    public static boolean disponible() {
        return fuente != null;
    }

    /** Presta una conexión del pool; el que la pide la cierra (try-with-resources). */
    public static Connection obtenerConexion() throws SQLException {
        HikariDataSource ds = fuente;
        if (ds == null) {
            throw new SQLException("El pool de conexiones de SiCRA no está inicializado.");
        }
        return ds.getConnection();
    }

    /**
     * Renueva las conexiones tras una suspensión del equipo: las libres se cierran ya y las prestadas al
     * devolverse, para no entregar conexiones que murieron durante el reposo.
     */
    public static void renovarTrasReposo() {
        HikariDataSource ds = fuente;
        if (ds != null) {
            try {
                ds.getHikariPoolMXBean().softEvictConnections();
            } catch (RuntimeException e) {
                System.err.println("[PoolConexiones] Error al renovar el pool tras reposo: " + e.getMessage());
            }
        }
    }

    /** Cierra el pool (al salir de SiCRA o al cambiar de servidor). */
    public static synchronized void cerrar() {
        HikariDataSource ds = fuente;
        fuente = null;
        hostActual = null;
        if (ds != null) {
            try {
                ds.close();
            } catch (RuntimeException e) {
                System.err.println("[PoolConexiones] Error al cerrar el pool: " + e.getMessage());
            }
        }
    }
}
