package mx.sicra.core.lotes;

import java.util.Locale;

/**
 * Coordenadas: grados decimales (como se guardan) ↔ grados-minutos-segundos (como se capturan y muestran, p. ej.
 * {@code 14°15'26.25"}). Sur y Oeste son negativos; en México la latitud es N (+) y la longitud W (−).
 *
 * <p>La lectura es tolerante: {@code 14°15'26.25"}, {@code 14 15 26.25}, {@code 14:15:26.25}, con sufijo de
 * hemisferio (N/S/E/W/O) o signo, y también un decimal pegado de un mapa ({@code 14.2572917}).</p>
 */
public final class Georreferencia {

    private Georreferencia() {
    }

    /** Magnitud en DMS, sin hemisferio: {@code 14°15'26.25"}. */
    public static String aDMS(double decimal) {
        double abs = Math.abs(decimal);
        int g = (int) abs;
        double restoMin = (abs - g) * 60.0;
        int m = (int) restoMin;
        double s = (restoMin - m) * 60.0;
        s = Math.round(s * 100.0) / 100.0;
        if (s >= 60.0) {
            s -= 60.0;
            m += 1;
        }
        if (m >= 60) {
            m -= 60;
            g += 1;
        }
        return String.format(Locale.US, "%d°%02d'%05.2f\"", g, m, s);
    }

    public static String hemisferioLat(double decimal) {
        return decimal < 0 ? "S" : "N";
    }

    public static String hemisferioLon(double decimal) {
        return decimal < 0 ? "W" : "E";
    }

    /** Grados decimales con signo, o null si el texto está vacío o no se entiende. */
    public static Double parse(String texto) {
        if (texto == null) {
            return null;
        }
        String t = texto.trim();
        if (t.isEmpty()) {
            return null;
        }
        boolean neg = false;
        char last = Character.toUpperCase(t.charAt(t.length() - 1));
        if (last == 'N' || last == 'S' || last == 'E' || last == 'W' || last == 'O') {
            if (last == 'S' || last == 'W' || last == 'O') {
                neg = true;
            }
            t = t.substring(0, t.length() - 1).trim();
        }
        if (t.startsWith("-")) {
            neg = true;
            t = t.substring(1).trim();
        } else if (t.startsWith("+")) {
            t = t.substring(1).trim();
        }
        boolean dms = t.indexOf('°') >= 0 || t.indexOf('\'') >= 0 || t.indexOf('"') >= 0 || t.indexOf(':') >= 0;
        String norm = t.replaceAll("[°'\":]", " ").replaceAll("\\s+", " ").trim();
        if (norm.isEmpty()) {
            return null;
        }
        String[] p = norm.split(" ");
        try {
            double val;
            if (p.length == 1 && !dms) {
                val = Double.parseDouble(p[0]);
            } else {
                double g = Double.parseDouble(p[0]);
                double m = p.length > 1 ? Double.parseDouble(p[1]) : 0;
                double s = p.length > 2 ? Double.parseDouble(p[2]) : 0;
                val = Math.abs(g) + m / 60.0 + s / 3600.0;
            }
            return neg ? -Math.abs(val) : val;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static double aDecimal(int g, int m, double s, boolean negativo) {
        double dec = Math.abs(g) + Math.abs(m) / 60.0 + Math.abs(s) / 3600.0;
        return negativo ? -dec : dec;
    }

    public static boolean latValida(double d) {
        return d >= -90.0 && d <= 90.0;
    }

    public static boolean lonValida(double d) {
        return d >= -180.0 && d <= 180.0;
    }

    /**
     * Hemisferio que indica el propio texto (signo o sufijo), o null si no indica ninguno. Sirve para ajustar el
     * combo de hemisferio al normalizar lo capturado.
     */
    public static String hemisferioDelTexto(String texto, boolean esLatitud) {
        Double dec = parse(texto);
        if (dec == null) {
            return null;
        }
        char last = Character.toUpperCase(texto.trim().charAt(texto.trim().length() - 1));
        if (dec < 0 || last == 'S' || last == 'W' || last == 'O') {
            return esLatitud ? "S" : "W";
        }
        if (last == 'N' || last == 'E') {
            return esLatitud ? "N" : "E";
        }
        return null;
    }

    /**
     * Coordenada capturada (DMS o decimal) más el hemisferio del combo, en grados decimales con signo; null si está
     * vacía.
     *
     * @throws IllegalArgumentException si no se entiende o está fuera de rango (mensaje para el usuario)
     */
    public static Double leer(String texto, String hemisferio, boolean esLatitud) {
        String t = texto == null ? "" : texto.trim();
        if (t.isEmpty()) {
            return null;
        }
        Double dec = parse(t);
        if (dec == null) {
            throw new IllegalArgumentException((esLatitud ? "Latitud" : "Longitud") + " inválida: \"" + t
                    + "\". Use el formato 14°15'26.25\" o un valor decimal.");
        }
        double mag = Math.abs(dec);
        boolean neg = "S".equals(hemisferio) || "W".equals(hemisferio);
        double val = neg ? -mag : mag;
        if (esLatitud && !latValida(val)) {
            throw new IllegalArgumentException("Latitud fuera de rango (−90° a 90°).");
        }
        if (!esLatitud && !lonValida(val)) {
            throw new IllegalArgumentException("Longitud fuera de rango (−180° a 180°).");
        }
        return val;
    }
}
