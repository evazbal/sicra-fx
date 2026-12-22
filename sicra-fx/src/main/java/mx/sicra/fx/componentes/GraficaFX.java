package mx.sicra.fx.componentes;

import java.awt.geom.Rectangle2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;
import org.jfree.chart.ChartRenderingInfo;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.entity.ChartEntity;
import org.jfree.chart.entity.StandardEntityCollection;
import org.jfree.fx.FXGraphics2D;

/**
 * Muestra una gráfica de JFreeChart 1.0.19 dentro de una pantalla JavaFX.
 *
 * <p>Dibuja la gráfica sobre un {@link Canvas} mediante FXGraphics2D (BSD-3). Así se reutilizan las
 * gráficas actuales de SiCRA sin cambiar de versión de JFreeChart (JasperReports 6 depende de 1.0.19).
 * Se redibuja al cambiar el tamaño o los datos de la gráfica.</p>
 *
 * <p>Globo al pasar el mouse: si el renderer de la gráfica tiene un generador de tooltips de JFreeChart
 * ({@code setBaseToolTipGenerator}), se muestra su texto sobre el punto o la barra.</p>
 */
public class GraficaFX extends Region {

    private final Canvas lienzo = new Canvas();
    private final FXGraphics2D g2;
    private JFreeChart grafica;
    /** Zonas de cada punto/barra del último dibujo (para el globo). */
    private final ChartRenderingInfo info = new ChartRenderingInfo(new StandardEntityCollection());
    private final Tooltip globo = new Tooltip();

    public GraficaFX() {
        getChildren().add(lienzo);
        g2 = new FXGraphics2D(lienzo.getGraphicsContext2D());
        globo.setShowDelay(Duration.ZERO);
        globo.getStyleClass().add("globo-grafica");
        lienzo.setOnMouseMoved(this::alMover);
        lienzo.setOnMouseExited(e -> globo.hide());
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
        info.clear();
        if (grafica != null && ancho > 0 && alto > 0) {
            grafica.draw(g2, new Rectangle2D.Double(0, 0, ancho, alto), null, info);
        }
    }

    private void alMover(MouseEvent e) {
        String texto = null;
        if (grafica != null && info.getEntityCollection() != null) {
            // JFreeChart también registra zonas grandes (gráfica, área de trazo, ejes) SIN texto: se busca la de
            // arriba (la última registrada) que tenga texto y contenga el punto.
            for (Object o : info.getEntityCollection().getEntities()) {
                ChartEntity ent = (ChartEntity) o;
                String t = ent.getToolTipText();
                if (t != null && !t.isBlank() && ent.getArea().contains(e.getX(), e.getY())) {
                    texto = t;
                }
            }
        }
        if (texto == null || texto.isBlank()) {
            globo.hide();
            return;
        }
        globo.setText(texto);
        globo.show(lienzo, e.getScreenX() + 14, e.getScreenY() + 10);
    }
}
