package mx.sicra.fx.componentes;

import java.awt.geom.Rectangle2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.layout.Region;
import org.jfree.chart.JFreeChart;
import org.jfree.fx.FXGraphics2D;

/**
 * Muestra una gráfica de JFreeChart 1.0.19 dentro de una pantalla JavaFX.
 *
 * <p>Dibuja la gráfica sobre un {@link Canvas} mediante FXGraphics2D (BSD-3). Así se reutilizan las
 * gráficas actuales de SiCRA sin cambiar de versión de JFreeChart (JasperReports 6 depende de 1.0.19).
 * Se redibuja al cambiar el tamaño o los datos de la gráfica.</p>
 */
public class GraficaFX extends Region {

    private final Canvas lienzo = new Canvas();
    private final FXGraphics2D g2;
    private JFreeChart grafica;

    public GraficaFX() {
        getChildren().add(lienzo);
        g2 = new FXGraphics2D(lienzo.getGraphicsContext2D());
        setMinSize(0, 0);
        setPrefSize(480, 320);
    }

    public GraficaFX(JFreeChart grafica) {
        this();
        setGrafica(grafica);
    }

    public final void setGrafica(JFreeChart nueva) {
        this.grafica = nueva;
        if (nueva != null) {
            nueva.addChangeListener(e -> dibujar());
        }
        dibujar();
    }

    public JFreeChart getGrafica() {
        return grafica;
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        lienzo.setWidth(getWidth());
        lienzo.setHeight(getHeight());
        dibujar();
    }

    private void dibujar() {
        double ancho = lienzo.getWidth();
        double alto = lienzo.getHeight();
        GraphicsContext gc = lienzo.getGraphicsContext2D();
        gc.clearRect(0, 0, ancho, alto);
        if (grafica != null && ancho > 0 && alto > 0) {
            grafica.draw(g2, new Rectangle2D.Double(0, 0, ancho, alto));
        }
    }
}
