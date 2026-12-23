package mx.sicra.core.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatosInstalacionTest {

    @TempDir
    Path carpeta;

    @Test
    void sinArchivoProponeElServidorLocal() {
        DatosInstalacion d = DatosInstalacion.de(new ConfigSiCRA(carpeta.resolve("no.conf")));
        assertEquals("127.0.0.1", d.hostBD());
        assertEquals(List.of("la carpeta de respaldos", "el correo para los respaldos", "la carpeta de reportes",
                "la carpeta de fichas técnicas", "el número de licencia"), d.faltantes());
    }

    @Test
    void normalizaYGuardaSinTocarOtrasClaves() throws Exception {
        Path archivo = carpeta.resolve("config.conf");
        Files.writeString(archivo, "url=127.0.0.1\nintervalo=5\n", StandardCharsets.UTF_8);
        ConfigSiCRA c = new ConfigSiCRA(archivo);
        DatosInstalacion d = new DatosInstalacion(" agrícola piña ", " 10.0.0.2 ", "/r/", "a@b.mx", "/rep/", "/fic/",
                null, "", "abcd-efgh-ijkl-mnop");
        assertTrue(d.faltantes().isEmpty());
        assertEquals("AGRÍCOLA PIÑA", d.razonSocial());
        assertEquals("ABCD-EFGH-IJKL-MNOP", d.licencia());
        c.guardar(d.comoClaves());

        ConfigSiCRA leida = new ConfigSiCRA(archivo);
        assertEquals(d, DatosInstalacion.de(leida));
        assertEquals("5", leida.get("intervalo"));
    }

    @Test
    void carpetaTerminaEnSeparador() {
        assertEquals("/a/b/", DatosInstalacion.carpeta("/a/b", "/"));
        assertEquals("/a/b/", DatosInstalacion.carpeta("/a/b/", "/"));
        assertEquals("", DatosInstalacion.carpeta(" ", "/"));
    }
}
