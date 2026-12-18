package mx.sicra.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * Datos de identificación del núcleo de SiCRA (nombre y versión del módulo).
 *
 * <p>Regla del módulo {@code sicra-core}: ninguna clase importa {@code javafx.*} ni {@code javax.swing.*};
 * aquí viven el modelo, los datos (DAO) y los servicios, que se prueban con JUnit sin abrir ventanas.</p>
 */
public final class InfoSiCRA {

    /** Nombre largo del sistema. */
    public static final String NOMBRE = "Sistema Integral de Control y Registro Agrícola";

    private static final String VERSION = cargarVersion();

    private InfoSiCRA() {
    }

    /** Versión de {@code sicra-core} (la pone Maven al compilar). */
    public static String version() {
        return VERSION;
    }

    private static String cargarVersion() {
        try (InputStream in = InfoSiCRA.class.getResourceAsStream("sicra-core.properties")) {
            if (in == null) {
                return "desconocida";
            }
            Properties p = new Properties();
            p.load(in);
            return p.getProperty("version", "desconocida");
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer sicra-core.properties", e);
        }
    }
}
