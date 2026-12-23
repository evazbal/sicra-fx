package mx.sicra.core.config;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;

/**
 * Lectura de {@code config.conf}, el archivo de configuración por instalación de SiCRA (host de la base,
 * rutas de reportes y respaldos, licencia, etc.).
 *
 * <p>Se lee en UTF-8 y se vuelve a leer solo si el archivo cambió (fecha de modificación), igual que hacía
 * {@code DatabaseManager}. Sustituye a crear una ventana {@code interfaces.Configuracion} solo para leerlo.
 * También lo escribe ({@link #guardar}): las claves que no se tocan se conservan.</p>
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

    /**
     * Copia de todas las claves (vacía si el archivo no existe), para el código que espera un {@link Properties}.
     * Cambiar la copia no cambia el archivo.
     */
    public synchronized Properties propiedades() {
        Properties copia = new Properties();
        Properties p = actuales();
        if (p != null) {
            copia.putAll(p);
        }
        return copia;
    }

    /**
     * Escribe los valores en el archivo (lo crea si no existe). Parte de lo que tiene el archivo AHORA, así que las
     * claves que no vienen en {@code cambios} se conservan; un valor {@code null} quita la clave.
     */
    public synchronized void guardar(Map<String, String> cambios) throws IOException {
        Properties p = new Properties();
        if (Files.exists(archivo)) {
            try (Reader r = Files.newBufferedReader(archivo, StandardCharsets.UTF_8)) {
                p.load(r);
            }
        }
        cambios.forEach((clave, valor) -> {
            if (valor == null) {
                p.remove(clave);
            } else {
                p.setProperty(clave, valor);
            }
        });
        try (Writer w = Files.newBufferedWriter(archivo, StandardCharsets.UTF_8)) {
            p.store(w, "Ultima Actualización");
        }
        propiedades = p;
        ultimaModificacion = Files.getLastModifiedTime(archivo).toMillis();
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
