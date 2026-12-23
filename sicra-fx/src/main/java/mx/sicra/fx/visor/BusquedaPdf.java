package mx.sicra.fx.visor;

import java.awt.geom.Rectangle2D;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Búsqueda de texto en un PDF con la caja de cada coincidencia (una por renglón si cruza de línea): implementación
 * ÚNICA del visor JavaFX y del Swing. Sin acentos ni mayúsculas ({@link DocumentoPdf#normalizarBusqueda}).
 */
public final class BusquedaPdf {

    /** Coincidencia en una página: cajas en puntos, con y desde ARRIBA, en la hoja SIN rotación de vista. */
    public record Coincidencia(int pagina, List<Rectangle2D> cajas) {
    }

    private BusquedaPdf() {
    }

    /**
     * Coincidencias del término en UNA página (0-based). El texto se recompone carácter a carácter para mapear cada
     * posición a su {@link TextPosition}. El documento no es seguro entre hilos: sincronice por fuera.
     */
    public static List<Coincidencia> enPagina(PDDocument doc, String termino, int pagina) throws IOException {
        final String aguja = DocumentoPdf.normalizarBusqueda(termino == null ? "" : termino.trim());
        if (aguja.isEmpty()) {
            return List.of();
        }
        final StringBuilder texto = new StringBuilder();
        final List<float[]> cajas = new ArrayList<>(); // x, yArriba, ancho, alto
        PDFTextStripper lector = new PDFTextStripper() {
            @Override
            protected void writeString(String cadena, List<TextPosition> posiciones) {
                for (TextPosition tp : posiciones) {
                    String uni = tp.getUnicode();
                    if (uni == null || uni.isEmpty()) {
                        continue;
                    }
                    double x = tp.getXDirAdj();
                    double alto = tp.getHeightDir();
                    double ancho = tp.getWidthDirAdj();
                    double yArriba = tp.getYDirAdj() - alto;   // getYDirAdj = base del renglón
                    for (int k = 0; k < uni.length(); k++) {
                        texto.append(DocumentoPdf.normalizarBusqueda(uni.charAt(k)));
                        cajas.add(new float[]{(float) x, (float) yArriba, (float) ancho, (float) alto});
                    }
                }
                texto.append('\n');   // separador entre trozos: nunca es parte del término
                cajas.add(null);
            }
        };
        lector.setSortByPosition(true);
        lector.setStartPage(pagina + 1);
        lector.setEndPage(pagina + 1);
        lector.getText(doc);

        String plano = texto.toString();
        List<Coincidencia> salida = new ArrayList<>();
        int desde = 0;
        while (true) {
            int i = plano.indexOf(aguja, desde);
            if (i < 0) {
                break;
            }
            List<Rectangle2D> grupos = new ArrayList<>();
            double gx1 = 0, gy1 = 0, gx2 = 0, gy2 = 0;
            boolean abierto = false;
            for (int k = i; k < i + aguja.length() && k < cajas.size(); k++) {
                float[] b = cajas.get(k);
                if (b == null) {
                    continue;
                }
                if (abierto && Math.abs(b[1] - gy1) <= 2.0) {
                    gx1 = Math.min(gx1, b[0]);
                    gy1 = Math.min(gy1, b[1]);
                    gx2 = Math.max(gx2, b[0] + b[2]);
                    gy2 = Math.max(gy2, b[1] + b[3]);
                } else {
                    if (abierto) {
                        grupos.add(new Rectangle2D.Double(gx1, gy1, gx2 - gx1, gy2 - gy1));
                    }
                    gx1 = b[0];
                    gy1 = b[1];
                    gx2 = b[0] + b[2];
                    gy2 = b[1] + b[3];
                    abierto = true;
                }
            }
            if (abierto) {
                grupos.add(new Rectangle2D.Double(gx1, gy1, gx2 - gx1, gy2 - gy1));
            }
            if (!grupos.isEmpty()) {
                salida.add(new Coincidencia(pagina, grupos));
            }
            desde = i + Math.max(1, aguja.length());
        }
        return salida;
    }

    /**
     * Lleva una caja (puntos, y desde arriba, hoja de ancho×alto SIN rotación de vista) a las coordenadas de la hoja
     * DIBUJADA con la rotación de vista indicada (90/180/270 en sentido horario).
     */
    public static Rectangle2D enHojaRotada(Rectangle2D r, double ancho, double alto, int rotacion) {
        double x = r.getX(), y = r.getY(), w = r.getWidth(), h = r.getHeight();
        return switch (((rotacion % 360) + 360) % 360) {
            case 90 -> new Rectangle2D.Double(alto - y - h, x, h, w);
            case 180 -> new Rectangle2D.Double(ancho - x - w, alto - y - h, w, h);
            case 270 -> new Rectangle2D.Double(y, ancho - x - w, h, w);
            default -> new Rectangle2D.Double(x, y, w, h);
        };
    }
}
