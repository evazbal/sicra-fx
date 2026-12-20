package mx.sicra.core.mapalotes;

/**
 * Capa satelital del mapa: plantilla de mosaicos ({@code {z}/{y}/{x}}) y llave (YA descifrada; nunca se muestra
 * ni se registra en bitácoras).
 */
public record ConfigSatelite(String urlMosaicos, String llave) {

    public static final ConfigSatelite SIN_LLAVE = new ConfigSatelite(null, null);

    /** ¿Se puede mostrar la capa Satélite? */
    public boolean disponible() {
        return urlMosaicos != null && !urlMosaicos.isBlank() && llave != null && !llave.isBlank();
    }

    /** Plantilla lista para Leaflet, con la llave como parámetro {@code token}. */
    public String urlConLlave() {
        if (!disponible()) {
            return null;
        }
        return urlMosaicos + (urlMosaicos.contains("?") ? "&" : "?") + "token="
                + java.net.URLEncoder.encode(llave, java.nio.charset.StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {                     // sin la llave
        return "ConfigSatelite[" + urlMosaicos + ", llave=" + (disponible() ? "sí" : "no") + "]";
    }
}
