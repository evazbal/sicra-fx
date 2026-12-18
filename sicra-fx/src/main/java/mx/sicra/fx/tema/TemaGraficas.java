package mx.sicra.fx.tema;

import java.awt.BasicStroke;
import java.awt.Color;
import mx.sicra.core.tema.PaletaSiCRA;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.Axis;
import org.jfree.chart.block.BlockBorder;
import org.jfree.chart.plot.CategoryPlot;
import org.jfree.chart.plot.Plot;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.category.BarRenderer;
import org.jfree.chart.renderer.category.CategoryItemRenderer;
import org.jfree.chart.renderer.category.StandardBarPainter;
import org.jfree.chart.renderer.xy.XYItemRenderer;
import org.jfree.chart.title.LegendTitle;

/**
 * Aplica los colores de {@link PaletaSiCRA} a una gráfica de JFreeChart (series, fondo, rejilla), para que
 * las gráficas en JavaFX luzcan igual que las de Swing y los PDF.
 */
public final class TemaGraficas {

    private TemaGraficas() {
    }

    /** Color AWT de un {@code #RRGGBB} de la paleta (JFreeChart dibuja con java.awt). */
    public static Color awt(String hex) {
        int[] c = PaletaSiCRA.rgb(hex);
        return new Color(c[0], c[1], c[2]);
    }

    /** Aplica la paleta según el tema actual de JavaFX ({@link TemaFX#esOscuro()}). */
    public static void aplicar(JFreeChart grafica) {
        aplicar(grafica, TemaFX.esOscuro());
    }

    /**
     * En tema oscuro el fondo de la gráfica queda transparente (se ve el de la pantalla), el área de trazo
     * usa el tono más oscuro de la paleta y los textos el gris claro.
     */
    public static void aplicar(JFreeChart grafica, boolean oscuro) {
        Color texto = awt(oscuro ? PaletaSiCRA.GRIS_CLARO : PaletaSiCRA.TEXTO);
        Color rejilla = awt(oscuro ? PaletaSiCRA.GRIS : PaletaSiCRA.GRILLA);
        grafica.setBackgroundPaint(oscuro ? null : awt(PaletaSiCRA.BLANCO));
        if (grafica.getTitle() != null) {
            grafica.getTitle().setPaint(texto);
        }
        LegendTitle leyenda = grafica.getLegend();
        if (leyenda != null) {
            leyenda.setBackgroundPaint(null);
            leyenda.setItemPaint(texto);
            leyenda.setFrame(BlockBorder.NONE);
        }
        Plot plot = grafica.getPlot();
        plot.setBackgroundPaint(awt(oscuro ? PaletaSiCRA.TEXTO : PaletaSiCRA.FONDO_GRAFICO));
        plot.setOutlinePaint(rejilla);
        if (plot instanceof CategoryPlot cp) {
            cp.setRangeGridlinePaint(rejilla);
            cp.setRangeGridlineStroke(new BasicStroke(0.6f));
            ejes(texto, cp.getDomainAxis(), cp.getRangeAxis());
            CategoryItemRenderer r = cp.getRenderer();
            if (r instanceof BarRenderer br) {
                br.setBarPainter(new StandardBarPainter()); // sin degradado ni brillo
                br.setShadowVisible(false);
            }
            for (int i = 0; i < cp.getDataset().getRowCount(); i++) {
                r.setSeriesPaint(i, awt(PaletaSiCRA.serie(i)));
            }
        } else if (plot instanceof XYPlot xp) {
            xp.setRangeGridlinePaint(rejilla);
            xp.setDomainGridlinePaint(rejilla);
            ejes(texto, xp.getDomainAxis(), xp.getRangeAxis());
            XYItemRenderer r = xp.getRenderer();
            for (int i = 0; i < xp.getSeriesCount(); i++) {
                r.setSeriesPaint(i, awt(PaletaSiCRA.serie(i)));
            }
        }
    }

    private static void ejes(Color texto, Axis... ejes) {
        for (Axis eje : ejes) {
            if (eje != null) {
                eje.setLabelPaint(texto);
                eje.setTickLabelPaint(texto);
                eje.setAxisLinePaint(texto);
            }
        }
    }
}
