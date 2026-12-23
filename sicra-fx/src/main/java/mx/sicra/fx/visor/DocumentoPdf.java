package mx.sicra.fx.visor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageTree;

/**
 * Operaciones sobre el PDF en memoria que comparten el visor JavaFX y el Swing (PDFVisorOptimizado): selección de
 * páginas por rangos, extracción, rotación de vista aplicada y normalización de la búsqueda. Implementación ÚNICA.
 */
public final class DocumentoPdf {

    private DocumentoPdf() {
    }

    /**
     * «1-5, 8-12» → páginas 1-based en el orden escrito, sin repetir y dentro de [1, total]; un rango al revés se
     * invierte. {@code null} si algún trozo no es numérico.
     */
    public static List<Integer> parseRangos(String texto, int total) {
        if (texto == null) {
            return null;
        }
        LinkedHashSet<Integer> set = new LinkedHashSet<>();
        for (String tok : texto.split(",")) {
            tok = tok.trim();
            if (tok.isEmpty()) {
                continue;
            }
            try {
                if (tok.contains("-")) {
                    String[] ab = tok.split("-", 2);
                    int a = Integer.parseInt(ab[0].trim());
                    int b = Integer.parseInt(ab[1].trim());
                    if (a > b) {
                        int t = a;
                        a = b;
                        b = t;
                    }
                    for (int k = a; k <= b; k++) {
                        if (k >= 1 && k <= total) {
                            set.add(k);
                        }
                    }
                } else {
                    int a = Integer.parseInt(tok);
                    if (a >= 1 && a <= total) {
                        set.add(a);
                    }
                }
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return new ArrayList<>(set);
    }

    /** Índices 0-based de todas las páginas. */
    public static int[] todas(int total) {
        int[] all = new int[total];
        for (int i = 0; i < total; i++) {
            all[i] = i;
        }
        return all;
    }

    /** ¿La selección es exactamente todas las páginas en orden? */
    public static boolean esTodasEnOrden(int[] sel, int total) {
        if (sel.length != total) {
            return false;
        }
        for (int i = 0; i < total; i++) {
            if (sel[i] != i) {
                return false;
            }
        }
        return true;
    }

    /** Número de páginas del PDF. */
    public static int paginas(byte[] pdf) throws IOException {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            return d.getNumberOfPages();
        }
    }

    /**
     * PDF con solo las páginas indicadas (0-based), en ese orden. Se recorta el árbol de páginas del MISMO documento
     * en lugar de {@code importPage} a uno nuevo: con PDFBox 3.0.0 la página importada conserva los números de objeto
     * del origen (las fuentes de Jasper) y al guardar chocan con los del documento nuevo: el texto desaparece.
     */
    public static byte[] extraerPaginas(byte[] src, int[] indices0) throws IOException {
        try (PDDocument doc = Loader.loadPDF(src)) {
            PDPageTree arbol = doc.getPages();
            int total = arbol.getCount();
            List<PDPage> elegidas = new ArrayList<>();
            for (int idx : indices0) {
                if (idx >= 0 && idx < total) {
                    elegidas.add(arbol.get(idx));
                }
            }
            for (int i = total - 1; i >= 0; i--) {
                arbol.remove(i);
            }
            for (PDPage p : elegidas) {
                arbol.add(p);
            }
            return guardar(doc);
        }
    }

    /** El PDF con la selección pedida (o el mismo si son todas en orden). */
    public static byte[] seleccion(byte[] src, int[] indices0) throws IOException {
        return esTodasEnOrden(indices0, paginas(src)) ? src : extraerPaginas(src, indices0);
    }

    /**
     * Incorpora al PDF la rotación de VISTA por página (índice 0-based → grados 90/180/270), para guardar o imprimir
     * como se ve. Sin rotaciones devuelve el mismo arreglo.
     */
    public static byte[] conRotacion(byte[] src, Map<Integer, Integer> rotaciones) throws IOException {
        if (rotaciones == null || rotaciones.isEmpty() || src == null) {
            return src;
        }
        try (PDDocument doc = Loader.loadPDF(src)) {
            for (int i = 0; i < doc.getNumberOfPages(); i++) {
                int rot = ((rotaciones.getOrDefault(i, 0) % 360) + 360) % 360;
                if (rot != 0) {
                    PDPage page = doc.getPage(i);
                    page.setRotation((page.getRotation() + rot) % 360);
                }
            }
            return guardar(doc);
        }
    }

    /** Bytes de un documento ya abierto (no lo cierra). */
    public static byte[] guardar(PDDocument doc) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.save(out);
        return out.toByteArray();
    }

    /** Minúsculas y sin acentos (á→a, ü→u, ñ→n), carácter por carácter: conserva las posiciones del texto. */
    public static String normalizarBusqueda(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            b.append(normalizarBusqueda(s.charAt(i)));
        }
        return b.toString();
    }

    public static char normalizarBusqueda(char c) {
        char m = Character.toLowerCase(c);
        return switch (m) {
            case 'á' -> 'a';
            case 'é' -> 'e';
            case 'í' -> 'i';
            case 'ó' -> 'o';
            case 'ú', 'ü' -> 'u';
            case 'ñ' -> 'n';
            default -> m;
        };
    }
}
