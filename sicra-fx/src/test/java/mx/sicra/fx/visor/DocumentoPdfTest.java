package mx.sicra.fx.visor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

class DocumentoPdfTest {

    /** PDF de prueba: n páginas con el texto «PAGINA k». */
    static byte[] pdf(int n) throws Exception {
        try (PDDocument d = new PDDocument()) {
            for (int k = 1; k <= n; k++) {
                PDPage p = new PDPage(PDRectangle.LETTER);
                d.addPage(p);
                try (PDPageContentStream cs = new PDPageContentStream(d, p)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 14);
                    cs.newLineAtOffset(72, 700);
                    cs.showText("PAGINA " + k);
                    cs.endText();
                }
            }
            return DocumentoPdf.guardar(d);
        }
    }

    static String texto(byte[] b) throws Exception {
        try (PDDocument d = Loader.loadPDF(b)) {
            return new PDFTextStripper().getText(d).replaceAll("\\s+", " ").trim();
        }
    }

    @Test
    void rangos() {
        assertEquals(List.of(1, 2, 3, 5, 8, 9), DocumentoPdf.parseRangos("1-3, 5, 9-8", 9));
        assertEquals(List.of(2, 3), DocumentoPdf.parseRangos("2-3, 3, 40", 5));   // sin repetir ni fuera de rango
        assertNull(DocumentoPdf.parseRangos("1-x", 5));
        assertEquals(List.of(), DocumentoPdf.parseRangos(" , ", 5));
        assertTrue(DocumentoPdf.esTodasEnOrden(DocumentoPdf.todas(4), 4));
        assertEquals(false, DocumentoPdf.esTodasEnOrden(new int[]{1, 0}, 2));
    }

    /** La extracción conserva el TEXTO (fuentes) y el orden pedido. */
    @Test
    void extraeYRotaSinPerderTexto() throws Exception {
        byte[] b = pdf(4);
        assertEquals(4, DocumentoPdf.paginas(b));
        byte[] sel = DocumentoPdf.seleccion(b, new int[]{3, 0});
        assertEquals(2, DocumentoPdf.paginas(sel));
        assertEquals("PAGINA 4 PAGINA 1", texto(sel));
        assertSame(b, DocumentoPdf.seleccion(b, DocumentoPdf.todas(4)));
        byte[] rot = DocumentoPdf.conRotacion(b, Map.of(1, 90, 2, -90));
        try (PDDocument d = Loader.loadPDF(rot)) {
            assertArrayEquals(new int[]{0, 90, 270, 0}, new int[]{d.getPage(0).getRotation(), d.getPage(1).getRotation(),
                d.getPage(2).getRotation(), d.getPage(3).getRotation()});
        }
        assertSame(b, DocumentoPdf.conRotacion(b, Map.of()));
    }

    @Test
    void buscaConCajas() throws Exception {
        try (PDDocument d = Loader.loadPDF(pdf(3))) {
            var c = BusquedaPdf.enPagina(d, "página 2", 1);   // con acento y mayúsculas distintas
            assertEquals(1, c.size());
            assertEquals(1, c.get(0).pagina());
            var caja = c.get(0).cajas().get(0);
            assertTrue(caja.getX() > 70 && caja.getX() < 75 && caja.getWidth() > 30, caja.toString());
            assertTrue(caja.getY() > 70 && caja.getY() < 100, caja.toString());   // y desde arriba: ~792-700-alto
            assertEquals(0, BusquedaPdf.enPagina(d, "PAGINA 2", 0).size());
        }
        var r = new java.awt.geom.Rectangle2D.Double(10, 20, 30, 5);
        assertEquals(new java.awt.geom.Rectangle2D.Double(75, 10, 5, 30), BusquedaPdf.enHojaRotada(r, 200, 100, 90));
    }

    @Test
    void busquedaSinAcentos() {
        assertEquals("nutricion foliar n", DocumentoPdf.normalizarBusqueda("NUTRICIÓN Foliar Ñ"));
        assertEquals("pinguino", DocumentoPdf.normalizarBusqueda("Pingüino"));
    }
}
