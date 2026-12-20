package mx.sicra.core.mapalotes;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Semaphore;

/**
 * Caché en disco de mosaicos del mapa (OpenStreetMap): una vez descargada, la zona de los lotes se abre al
 * instante y funciona sin internet. OpenStreetMap pide guardar en caché (mínimo 7 días), identificarse con un
 * User-Agent propio y no abrir muchas conexiones: aquí 30 días, "SiCRA-Escritorio" y a lo más 4 descargas a la
 * vez. Si una descarga falla se usa la copia vencida, si existe. NO usar con proveedores que prohíben almacenar
 * sus mosaicos (p. ej. la imagen satelital de Esri).
 */
public final class CacheMosaicos {

    public static final Duration VIGENCIA = Duration.ofDays(30);
    public static final int MAX_ZOOM = 19;
    /** {@code -Dsicra.mapa.depurar=true}: tiempos de cada descarga en la consola. */
    private static final boolean DEPURAR = Boolean.getBoolean("sicra.mapa.depurar");
    private static final String AGENTE = "SiCRA-Escritorio/1.0 (Mapa de lotes)";

    private final Path carpeta;
    private final String plantilla;
    private final HttpClient http;
    private final Semaphore cupo = new Semaphore(4);

    /**
     * @param carpeta   dónde guardar ({@code z/x/y.png} debajo)
     * @param plantilla url con {@code {z}}, {@code {x}} y {@code {y}}
     */
    public CacheMosaicos(Path carpeta, String plantilla) {
        this.carpeta = carpeta;
        this.plantilla = plantilla;
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL).build();
    }

    /** Caché de OpenStreetMap en la carpeta local del usuario. */
    public static CacheMosaicos openStreetMap() {
        return new CacheMosaicos(carpetaLocal().resolve("osm"), "https://tile.openstreetmap.org/{z}/{x}/{y}.png");
    }

    /** {@code %LOCALAPPDATA%\SiCRA\mosaicos} en Windows; {@code ~/.cache/sicra/mosaicos} en los demás. */
    public static Path carpetaLocal() {
        String local = System.getenv("LOCALAPPDATA");
        return local != null && !local.isBlank() ? Path.of(local, "SiCRA", "mosaicos")
                : Path.of(System.getProperty("user.home"), ".cache", "sicra", "mosaicos");
    }

    /** El mosaico (PNG): de la caché si está vigente; si no, se descarga (o, sin red, la copia vencida). */
    public byte[] mosaico(int z, int x, int y) throws IOException {
        validar(z, x, y);
        Path archivo = carpeta.resolve(Integer.toString(z)).resolve(Integer.toString(x)).resolve(y + ".png");
        if (Files.isRegularFile(archivo)
                && Files.getLastModifiedTime(archivo).toInstant().isAfter(Instant.now().minus(VIGENCIA))) {
            return Files.readAllBytes(archivo);
        }
        try {
            byte[] datos = descargar(z, x, y);
            guardar(archivo, datos);
            return datos;
        } catch (IOException e) {
            if (Files.isRegularFile(archivo)) {
                return Files.readAllBytes(archivo);          // sin red: la copia vencida es mejor que un hueco
            }
            throw e;
        }
    }

    /** z 0..19 y x, y dentro de la cuadrícula de ese zoom (también evita rutas raras en el disco). */
    static void validar(int z, int x, int y) {
        if (z < 0 || z > MAX_ZOOM) {
            throw new IllegalArgumentException("zoom fuera de rango: " + z);
        }
        long lado = 1L << z;
        if (x < 0 || y < 0 || x >= lado || y >= lado) {
            throw new IllegalArgumentException("mosaico fuera de rango: " + z + "/" + x + "/" + y);
        }
    }

    private byte[] descargar(int z, int x, int y) throws IOException {
        URI uri = URI.create(plantilla.replace("{z}", Integer.toString(z)).replace("{x}", Integer.toString(x))
                .replace("{y}", Integer.toString(y)));
        HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                .header("User-Agent", AGENTE).GET().build();
        try {
            long t0 = System.nanoTime();
            cupo.acquire();
            long t1 = System.nanoTime();
            try {
                HttpResponse<byte[]> r = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
                if (DEPURAR) {
                    System.err.printf("mosaico %d/%d/%d HTTP %d espera %d ms descarga %d ms%n", z, x, y, r.statusCode(),
                            (t1 - t0) / 1_000_000, (System.nanoTime() - t1) / 1_000_000);
                }
                if (r.statusCode() != 200 || r.body().length == 0) {
                    throw new IOException("HTTP " + r.statusCode() + " al descargar el mosaico " + z + "/" + x + "/" + y);
                }
                return r.body();
            } finally {
                cupo.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Descarga interrumpida", e);
        }
    }

    private static void guardar(Path archivo, byte[] datos) {
        try {
            Files.createDirectories(archivo.getParent());
            Path tmp = Files.createTempFile(archivo.getParent(), "m", ".tmp");
            Files.write(tmp, datos);
            Files.move(tmp, archivo, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            Files.setLastModifiedTime(archivo, FileTime.from(Instant.now()));
        } catch (IOException | RuntimeException e) {
            // Sin caché (disco lleno, sin permiso): el mapa sigue funcionando, solo descarga de nuevo.
        }
    }
}
