package mx.sicra.core.mapalotes;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@link CacheMosaicos} sin red: la plantilla apunta a un puerto cerrado. */
class CacheMosaicosTest {

    @TempDir
    Path dir;

    CacheMosaicos sinRed() {
        return new CacheMosaicos(dir, "http://127.0.0.1:9/{z}/{x}/{y}.png");
    }

    @Test
    void sirveLaCopiaVigenteSinTocarLaRed() throws Exception {
        Path f = dir.resolve("12/1867/3604.png");
        Files.createDirectories(f.getParent());
        Files.write(f, new byte[]{1, 2, 3});
        assertArrayEquals(new byte[]{1, 2, 3}, sinRed().mosaico(12, 1867, 3604));
    }

    @Test
    void sinRedUsaLaCopiaVencidaYSinCopiaFalla() throws Exception {
        Path f = dir.resolve("12/1867/3604.png");
        Files.createDirectories(f.getParent());
        Files.write(f, new byte[]{9});
        Files.setLastModifiedTime(f, FileTime.from(Instant.now().minus(CacheMosaicos.VIGENCIA).minusSeconds(60)));
        assertArrayEquals(new byte[]{9}, sinRed().mosaico(12, 1867, 3604));
        assertThrows(IOException.class, () -> sinRed().mosaico(12, 1867, 3605));
    }

    @Test
    void rechazaMosaicosFueraDeRango() {
        assertThrows(IllegalArgumentException.class, () -> sinRed().mosaico(20, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> sinRed().mosaico(2, 4, 0));
        assertThrows(IllegalArgumentException.class, () -> sinRed().mosaico(2, 0, -1));
    }
}
