package mx.sicra.core.cultivos;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Tono ESTABLE por cultivo (multicultivo), derivado del NOMBRE (no del id, que puede variar entre
 * instalaciones): paleta curada para los cultivos conocidos y, para los demás, un tono determinista. Lo usan la
 * píldora de cultivo de Swing ({@code utilidades.EtiquetaCultivo}) y el Mapa de lotes: misma regla en ambos.
 */
public final class ColorCultivo {

    private ColorCultivo() {
    }

    /** Tono en grados (0..359). */
    public static int grados(String nombreCultivo) {
        String n = sinAcentos(nombreCultivo).toLowerCase(Locale.ROOT).trim();
        return switch (n) {
            case "pina", "pia" -> 130;                 // verde
            case "maiz" -> 45;                          // ámbar
            case "banano", "platano" -> 52;             // amarillo
            case "limon" -> 80;                         // lima
            case "cafe" -> 28;                          // café/tan
            case "sandia" -> 348;                       // rosa
            case "jitomate", "tomate" -> 6;             // rojo
            case "chile" -> 18;                         // rojo-naranja
            case "pepino" -> 155;                       // verde-cian
            case "melon" -> 32;                         // naranja melón
            default -> Math.floorMod(n.hashCode(), 360); // respaldo determinista para cultivos nuevos
        };
    }

    /** Color CSS sólido y legible del cultivo (pines, leyendas): {@code hsl(g, 55%, 36%)}. */
    public static String css(String nombreCultivo) {
        return "hsl(" + grados(nombreCultivo) + ", 55%, 36%)";
    }

    private static String sinAcentos(String s) {
        return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
    }
}
