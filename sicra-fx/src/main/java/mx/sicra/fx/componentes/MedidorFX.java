package mx.sicra.fx.componentes;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

/**
 * Medidor semicircular (CE, pH…): escala con zonas de color, aguja, valor y título. Los colores de las zonas se
 * dan en hex de {@code PaletaSiCRA}; las marcas, la aguja y el texto toman el color de texto del tema (claro u
 * oscuro) desde la hoja de estilos (clase {@code medidor}). Sin bibliotecas externas.
 */
public class MedidorFX extends VBox {

    /** Tramo de la escala pintado de un color (hex de PaletaSiCRA). */
    public record Zona(double desde, double hasta, String color) {
    }

    private static final DecimalFormat F2 = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(
            Locale.of("es", "MX")));

    private final double minimo, maximo, paso;
    private final List<Zona> zonas;
    private final Canvas lienzo = new Canvas();
    private final Label lblValor = new Label("—");
    private final Label lblTitulo = new Label();
    private double valor = Double.NaN;

    /**
     * @param titulo «CE (dS/m)», «pH»
     * @param paso   separación de las marcas numeradas
     */
    public MedidorFX(String titulo, double minimo, double maximo, double paso, List<Zona> zonas) {
        this.minimo = minimo;
        this.maximo = maximo;
        this.paso = paso;
        this.zonas = List.copyOf(zonas);
        getStyleClass().add("medidor");
        lblValor.getStyleClass().add("valor-medidor");
        lblTitulo.getStyleClass().add("titulo-medidor");
        lblTitulo.setText(titulo);
        Pane marco = new Pane(lienzo) {
            @Override
            protected void layoutChildren() {
                lienzo.setWidth(getWidth());
                lienzo.setHeight(getHeight());
                pintar();
            }
        };
        lienzo.setManaged(false);   // el lienzo sigue al marco; no debe empujar el tamaño del marco
        marco.setMinSize(110, 64);
        marco.setPrefSize(160, 92);
        marco.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        setAlignment(Pos.TOP_CENTER);
        setSpacing(0);
        getChildren().addAll(marco, lblValor, lblTitulo);
        VBox.setVgrow(marco, javafx.scene.layout.Priority.ALWAYS);
        lblValor.textFillProperty().addListener((o, a, b) -> pintar());
    }

    /** {@code NaN} = sin valor (sin aguja, «—»). */
    public void setValor(double v) {
        valor = v;
        lblValor.setText(Double.isNaN(v) ? "—" : F2.format(v));
        pintar();
    }

    public double getValor() {
        return valor;
    }

    private void pintar() {
        GraphicsContext g = lienzo.getGraphicsContext2D();
        g.clearRect(0, 0, lienzo.getWidth(), lienzo.getHeight());
        Paint tinta = lblValor.getTextFill() == null ? Color.GRAY : lblValor.getTextFill();
        dibujar(g, lienzo.getWidth(), lienzo.getHeight(), minimo, maximo, paso, zonas, valor, tinta);
    }

    /**
     * Dibuja la carátula (zonas, marcas numeradas y aguja) en un rectángulo de {@code w × h} con origen en 0,0. Es
     * el MISMO dibujo de la pantalla y de los reportes impresos ({@link MedidoresSolucion#imagen}).
     */
    static void dibujar(GraphicsContext g, double w, double h, double minimo, double maximo, double paso,
            List<Zona> zonas, double valor, Paint tinta) {
        if (w < 20 || h < 20) {
            return;
        }
        double grosor = Math.max(8, Math.min(w, h * 2) * 0.08);
        double r = Math.min(w / 2 - grosor - 4, h - grosor - 8);
        double cx = w / 2, cy = h - 6;
        if (r < 10) {
            return;
        }
        // zonas
        g.setLineCap(StrokeLineCap.BUTT);
        g.setLineWidth(grosor);
        for (Zona z : zonas) {
            double a1 = angulo(z.desde(), minimo, maximo), a2 = angulo(z.hasta(), minimo, maximo);
            g.setStroke(Color.web(z.color()));
            g.strokeArc(cx - r, cy - r, 2 * r, 2 * r, a2, a1 - a2, ArcType.OPEN);
        }
        // marcas
        g.setStroke(tinta);
        g.setFill(tinta);
        g.setLineWidth(1);
        g.setFont(Font.font(Math.max(9, r * 0.14)));
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.CENTER);
        for (double v = minimo; v <= maximo + 1e-9; v += paso) {
            double a = Math.toRadians(angulo(v, minimo, maximo));
            double c = Math.cos(a), s = Math.sin(a);
            double r1 = r - grosor / 2 - 2, r2 = r1 - grosor * 0.45, rt = r2 - r * 0.13;
            g.strokeLine(cx + r1 * c, cy - r1 * s, cx + r2 * c, cy - r2 * s);
            g.fillText(v == Math.rint(v) ? String.valueOf((long) v) : F2.format(v), cx + rt * c, cy - rt * s);
        }
        // aguja
        if (!Double.isNaN(valor)) {
            double a = Math.toRadians(angulo(valor, minimo, maximo));
            double largo = r - grosor * 0.2;
            g.setLineCap(StrokeLineCap.ROUND);
            g.setLineWidth(Math.max(2.5, grosor * 0.28));
            g.strokeLine(cx, cy, cx + largo * Math.cos(a), cy - largo * Math.sin(a));
        }
        double centro = Math.max(5, grosor * 0.45);
        g.fillOval(cx - centro, cy - centro, 2 * centro, 2 * centro);
    }

    private static double angulo(double v, double minimo, double maximo) {   // 180° (izquierda) … 0° (derecha)
        double f = (Math.max(minimo, Math.min(maximo, v)) - minimo) / (maximo - minimo);
        return 180 - f * 180;
    }

    static String formato(double v) {
        return Double.isNaN(v) ? "—" : F2.format(v);
    }
}
