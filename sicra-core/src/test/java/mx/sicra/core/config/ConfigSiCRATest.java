package mx.sicra.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigSiCRATest {

    @TempDir
    Path carpeta;

    @Test
    void leeEnUtf8YRecargaCuandoCambia() throws Exception {
        Path archivo = carpeta.resolve("config.conf");
        Files.writeString(archivo, "url=127.0.0.1\nrazonsocial=Agrícola Piña\n", StandardCharsets.UTF_8);
        ConfigSiCRA config = new ConfigSiCRA(archivo);
        assertEquals("127.0.0.1", config.hostBD());
        assertEquals("Agrícola Piña", config.get("razonsocial"));

        Files.writeString(archivo, "url=192.168.0.25\n", StandardCharsets.UTF_8);
        Files.setLastModifiedTime(archivo, FileTime.fromMillis(System.currentTimeMillis() + 5_000));
        assertEquals("192.168.0.25", config.hostBD());
        assertNull(config.get("razonsocial"));
        assertEquals("x", config.get("razonsocial", "x"));
    }

    @Test
    void sinArchivoNoHayValores() {
        ConfigSiCRA config = new ConfigSiCRA(carpeta.resolve("no-existe.conf"));
        assertFalse(config.disponible());
        assertNull(config.hostBD());
    }
}
