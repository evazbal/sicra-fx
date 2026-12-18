package mx.sicra.core.config;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Lectura de {@code config.conf}, el archivo de configuración por instalación de SiCRA (host de la base,
 * rutas de reportes y respaldos, licencia, etc.).
 *
 * <p>Se lee en UTF-8 y se vuelve a leer solo si el archivo cambió (fecha de modificación), igual que hacía
 * {@code DatabaseManager}. Sustituye a crear una ventana {@code interfaces.Configuracion} solo para leerlo.
 * La escritura sigue en Pineapple por ahora.</p>
 */
public final class ConfigSiCRA {

    /** Nombre del archivo, relativo a la carpeta desde la que se ejecuta SiCRA. */
    public static final String ARCHIVO = "config.conf";
    /** Clave del host (IP o nombre) del servidor de base de datos. */
    public static final String CLAVE_HOST_BD = "url";

    private static final ConfigSiCRA PREDETERMINADA = new ConfigSiCRA(Path.of(ARCHIVO));

    private final Path archivo;
    private long ultimaModificacion = Long.MIN_VALUE;
    private Properties propiedades;

    public ConfigSiCRA(Path archivo) {
        this.archivo = archivo;
    }

    /** La configuración de esta instalación ({@code config.conf} en la carpeta de trabajo). */
    public static ConfigSiCRA predeterminada() {
        return PREDETERMINADA;
    }

    /** {@code true} si el archivo existe y se pudo leer. */
    public synchronized boolean disponible() {
        return actuales() != null;
    }

    /** Valor de la clave, o {@code null} si el archivo no existe o no tiene esa clave. */
    public synchronized String get(String clave) {
        Properties p = actuales();
        return p == null ? null : p.getProperty(clave);
    }

    /** Valor de la clave o el valor por omisión. */
    public synchronized String get(String clave, String porOmision) {
        String v = get(clave);
        return v == null ? porOmision : v;
    }

    /** Host del servidor de base de datos (clave {@code url}). */
    public String hostBD() {
        return get(CLAVE_HOST_BD);
    }

    private Properties actuales() {
        long modificacion;
        try {
            modificacion = Files.getLastModifiedTime(archivo).toMillis();
        } catch (IOException noExiste) {
            propiedades = null;
            ultimaModificacion = Long.MIN_VALUE;
            return null;
        }
        if (propiedades == null || modificacion != ultimaModificacion) {
            Properties p = new Properties();
            try (Reader r = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                System.err.println("[ConfigSiCRA] No se pudo leer " + archivo + ": " + e.getMessage());
                return propiedades;
            }
            propiedades = p;
            ultimaModificacion = modificacion;
        }
        return propiedades;
    }
}
