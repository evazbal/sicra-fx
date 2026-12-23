package mx.sicra.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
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

    @Test
    void guardaConservandoLasDemasClaves() throws Exception {
        Path archivo = carpeta.resolve("config.conf");
        Files.writeString(archivo, "url=127.0.0.1\nintervalo=5\nlicencia=AAAA\n", StandardCharsets.UTF_8);
        ConfigSiCRA config = new ConfigSiCRA(archivo);
        Map<String, String> cambios = new HashMap<>();
        cambios.put("razonsocial", "AGRÍCOLA PIÑA");
        cambios.put("reportpath", "C:\\SiCRA\\Reportes\\");
        cambios.put("licencia", null);
        config.guardar(cambios);

        ConfigSiCRA otra = new ConfigSiCRA(archivo);
        assertEquals("127.0.0.1", otra.hostBD());
        assertEquals("5", otra.get("intervalo"));
        assertEquals("AGRÍCOLA PIÑA", otra.get("razonsocial"));
        assertEquals("C:\\SiCRA\\Reportes\\", otra.get("reportpath"));
        assertNull(otra.get("licencia"));
        assertEquals("AGRÍCOLA PIÑA", config.get("razonsocial"), "la misma instancia ve lo guardado");
    }

    @Test
    void propiedadesEsUnaCopia() throws Exception {
        Path archivo = carpeta.resolve("config.conf");
        Files.writeString(archivo, "url=127.0.0.1\n", StandardCharsets.UTF_8);
        ConfigSiCRA config = new ConfigSiCRA(archivo);
        Properties p = config.propiedades();
        p.setProperty("url", "otro");
        assertEquals("127.0.0.1", config.hostBD());
        assertTrue(new ConfigSiCRA(carpeta.resolve("no.conf")).propiedades().isEmpty());
    }

    @Test
    void guardarCreaElArchivo() throws Exception {
        Path archivo = carpeta.resolve("nuevo.conf");
        new ConfigSiCRA(archivo).guardar(Map.of("url", "10.0.0.5"));
        assertEquals("10.0.0.5", new ConfigSiCRA(archivo).hostBD());
    }
}
