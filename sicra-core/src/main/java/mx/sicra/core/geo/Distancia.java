package mx.sicra.core.geo;

/**
 * Distancia entre coordenadas geográficas. Fuente ÚNICA: la usan Salud de datos (estación ↔ lote, lote ↔ resto) y el
 * proveedor de clima CONAGUA (municipio más cercano).
 */
public final class Distancia {

    /** Radio medio terrestre, km. */
    public static final double RADIO_TIERRA_KM = 6371.0;

    private Distancia() {
    }

    /** Distancia en km sobre la esfera entre dos puntos en grados decimales (fórmula de haversine). */
    public static double km(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * RADIO_TIERRA_KM * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
