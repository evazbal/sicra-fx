package mx.sicra.fx.mapalotes;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLStreamHandler;
import java.net.spi.URLStreamHandlerProvider;
import mx.sicra.core.mapalotes.CacheMosaicos;

/**
 * Esquema {@code sicramapa://osm/{z}/{x}/{y}.png}: el WebView del mapa pide así los mosaicos de Calles y se
 * sirven desde {@link CacheMosaicos} (disco, o descarga con el User-Agent de SiCRA). Se registra solo, por
 * {@code META-INF/services/java.net.spi.URLStreamHandlerProvider}.
 */
public class ProtocoloMosaicos extends URLStreamHandlerProvider {

    public static final String ESQUEMA = "sicramapa";
    /** Plantilla para Leaflet. */
    public static final String URL_CALLES = ESQUEMA + "://osm/{z}/{x}/{y}.png";

    private static volatile CacheMosaicos cache;

    @Override
    public URLStreamHandler createURLStreamHandler(String protocolo) {
        return ESQUEMA.equals(protocolo) ? new Manejador() : null;
    }

    /** ¿Quedó registrado el esquema? Si no, el mapa pide los mosaicos directo a OpenStreetMap. */
    public static boolean disponible() {
        try {
            URI.create(ESQUEMA + "://osm/0/0/0.png").toURL();
            return true;
        } catch (Exception | LinkageError e) {
            return false;
        }
    }

    private static CacheMosaicos cache() {
        CacheMosaicos c = cache;
        if (c == null) {
            synchronized (ProtocoloMosaicos.class) {
                if (cache == null) {
                    cache = CacheMosaicos.openStreetMap();
                }
                c = cache;
            }
        }
        return c;
    }

    private static final class Manejador extends URLStreamHandler {
        @Override
        protected URLConnection openConnection(URL u) {
            return new Conexion(u);
        }
    }

    private static final class Conexion extends URLConnection {
        private byte[] datos;

        Conexion(URL u) {
            super(u);
        }

        @Override
        public void connect() throws IOException {
            if (datos != null) {
                return;
            }
            if (!"osm".equals(url.getHost())) {
                throw new IOException("Capa desconocida: " + url.getHost());
            }
            // /z/x/y.png (se ignora ?r=n de los reintentos)
            String[] p = url.getPath().replaceFirst("^/", "").replaceFirst("\\.png$", "").split("/");
            if (p.length != 3) {
                throw new IOException("Mosaico mal formado: " + url.getPath());
            }
            try {
                datos = cache().mosaico(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            } catch (IllegalArgumentException e) {
                throw new IOException(e.getMessage(), e);
            }
            connected = true;
        }

        @Override
        public InputStream getInputStream() throws IOException {
            connect();
            return new ByteArrayInputStream(datos);
        }

        @Override
        public String getContentType() {
            return "image/png";
        }

        @Override
        public int getContentLength() {
            try {
                connect();
                return datos.length;
            } catch (IOException e) {
                return -1;
            }
        }
    }
}
