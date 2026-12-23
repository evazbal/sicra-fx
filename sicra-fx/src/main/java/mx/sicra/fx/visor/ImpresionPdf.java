package mx.sicra.fx.visor;

import java.awt.print.Book;
import java.awt.print.PageFormat;
import java.awt.print.Paper;
import java.awt.print.PrinterJob;
import javax.print.PrintService;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.Media;
import javax.print.attribute.standard.MediaPrintableArea;
import javax.print.attribute.standard.MediaSize;
import javax.print.attribute.standard.MediaSizeName;
import javax.print.attribute.standard.JobName;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.printing.PDFPrintable;
import org.apache.pdfbox.printing.Scaling;

/**
 * Impresión de un PDF: implementación ÚNICA del visor JavaFX y del Swing. Diálogo de impresora del sistema; cada
 * página con su orientación (vertical/horizontal según su tamaño y giro) y ajustada al área que la impresora SÍ
 * imprime (margen físico mayor de los cuatro bordes; 0.25" si el driver no lo reporta, nunca más de 0.75"). Solo
 * reduce si no cabe (SHRINK_TO_FIT) y es vectorial: no pierde nitidez.
 *
 * <p>Bloquea: llámese desde un hilo de trabajo, nunca desde el de JavaFX ni el de Swing.</p>
 */
public final class ImpresionPdf {

    private ImpresionPdf() {
    }

    /** @return {@code false} si el usuario canceló el diálogo de impresión */
    public static boolean imprimir(byte[] pdf, String nombre) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PrinterJob job = PrinterJob.getPrinterJob();
            if (nombre != null && !nombre.isBlank()) {
                job.setJobName(nombre);
            }
            PrintRequestAttributeSet attr = new HashPrintRequestAttributeSet();
            if (nombre != null && !nombre.isBlank()) {
                attr.add(new JobName(nombre, null));
            }
            if (!job.printDialog(attr)) {
                return false;
            }
            float margen = margenSeguro(job, attr);
            Book libro = new Book();
            for (int i = 0; i < doc.getNumberOfPages(); i++) {
                PDPage pagina = doc.getPage(i);
                PDRectangle recorte = pagina.getCropBox();
                int giro = ((pagina.getRotation() % 360) + 360) % 360;
                boolean girada = giro == 90 || giro == 270;
                double anchoPag = girada ? recorte.getHeight() : recorte.getWidth();
                double altoPag = girada ? recorte.getWidth() : recorte.getHeight();
                Paper papel = new Paper();
                PageFormat formato = new PageFormat();
                if (anchoPag > altoPag) {
                    // java.awt.print: el papel se define en vertical y LANDSCAPE lo rota
                    papel.setSize(altoPag, anchoPag);
                    papel.setImageableArea(margen, margen, altoPag - 2 * margen, anchoPag - 2 * margen);
                    formato.setOrientation(PageFormat.LANDSCAPE);
                } else {
                    papel.setSize(anchoPag, altoPag);
                    papel.setImageableArea(margen, margen, anchoPag - 2 * margen, altoPag - 2 * margen);
                    formato.setOrientation(PageFormat.PORTRAIT);
                }
                formato.setPaper(papel);
                libro.append(new PDFPrintable(doc, Scaling.SHRINK_TO_FIT, false, 0f), formato);
            }
            job.setPageable(libro);
            job.print(attr);
            return true;
        }
    }

    /** Margen físico no imprimible (en puntos), el mayor de los cuatro bordes; 18 pt si no se sabe; tope 54 pt. */
    static float margenSeguro(PrinterJob job, PrintRequestAttributeSet attr) {
        final float reserva = 18f;
        try {
            PrintService svc = job.getPrintService();
            if (svc == null) {
                return reserva;
            }
            Object val = svc.getSupportedAttributeValues(MediaPrintableArea.class, null, attr);
            MediaPrintableArea mpa = null;
            if (val instanceof MediaPrintableArea[] arr && arr.length > 0) {
                mpa = arr[0];
            } else if (val instanceof MediaPrintableArea m) {
                mpa = m;
            }
            if (mpa == null) {
                return reserva;
            }
            Media media = (Media) attr.get(Media.class);
            MediaSize ms = media instanceof MediaSizeName n ? MediaSize.getMediaSizeForName(n) : null;
            if (ms == null) {
                ms = MediaSize.NA.LETTER;
            }
            float papelW = ms.getX(MediaSize.INCH) * 72f;
            float papelH = ms.getY(MediaSize.INCH) * 72f;
            float izq = mpa.getX(MediaPrintableArea.INCH) * 72f;
            float sup = mpa.getY(MediaPrintableArea.INCH) * 72f;
            float der = papelW - izq - mpa.getWidth(MediaPrintableArea.INCH) * 72f;
            float inf = papelH - sup - mpa.getHeight(MediaPrintableArea.INCH) * 72f;
            float m = Math.max(Math.max(izq, sup), Math.max(der, inf));
            if (m <= 0f || Float.isNaN(m)) {
                return reserva;
            }
            return Math.min(m, 54f);
        } catch (Exception ex) {
            return reserva;
        }
    }
}
