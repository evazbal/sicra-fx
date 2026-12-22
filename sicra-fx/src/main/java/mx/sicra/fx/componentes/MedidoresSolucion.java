package mx.sicra.fx.componentes;

import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.VPos;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.TextAlignment;
import mx.sicra.core.tema.PaletaSiCRA;
import mx.sicra.fx.base.ArranqueFX;

/**
 * Los medidores de la solución nutritiva (CE y pH) en UN solo lugar: escala y zonas de color (PaletaSiCRA) para la
 * pantalla ({@link #ce()}, {@link #ph()}) y la imagen que llevan los reportes impresos ({@link #imagenCE},
 * {@link #imagenPH}), con el mismo dibujo que se ve en pantalla.
 */
public final class MedidoresSolucion {

    private MedidoresSolucion() {
    }

    /** Escala de un medidor: título, rango, separación de las marcas y zonas de color. */
    public record Escala(String titulo, double minimo, double maximo, double paso, List<MedidorFX.Zona> zonas) {
    }

    /** CE (0–80 dS/m): adecuada &lt; 30, precaución 30–40, riesgo 40–60, muy alta 60–80. */
    public static final Escala CE = new Escala("CE (dS/m)", 0, 80, 20, List.of(
            new MedidorFX.Zona(0, 30, PaletaSiCRA.OK), new MedidorFX.Zona(30, 40, PaletaSiCRA.ALERTA),
            new MedidorFX.Zona(40, 60, PaletaSiCRA.RIESGO), new MedidorFX.Zona(60, 80, PaletaSiCRA.AZUL)));

    /** pH (0–14): ácido &lt; 5, adecuado 5–6.5, alto &gt; 6.5. */
    public static final Escala PH = new Escala("pH", 0, 14, 2, List.of(
            new MedidorFX.Zona(0, 5, PaletaSiCRA.RIESGO), new MedidorFX.Zona(5, 6.5, PaletaSiCRA.OK),
            new MedidorFX.Zona(6.5, 14, PaletaSiCRA.AZUL)));

    /** Medidor de CE para la pantalla (en el hilo de JavaFX). */
    public static MedidorFX ce() {
        return medidor(CE);
    }

    /** Medidor de pH para la pantalla (en el hilo de JavaFX). */
    public static MedidorFX ph() {
        return medidor(PH);
    }

    private static MedidorFX medidor(Escala e) {
        return new MedidorFX(e.titulo(), e.minimo(), e.maximo(), e.paso(), e.zonas());
    }

    /** Imagen del medidor de CE para un reporte (fondo transparente, texto oscuro para papel). */
    public static BufferedImage imagenCE(double valor) {
        return imagen(CE, valor);
    }

    /** Imagen del medidor de pH para un reporte. */
    public static BufferedImage imagenPH(double valor) {
        return imagen(PH, valor);
    }

    /** Ancho y alto lógicos de la imagen (la caja del reporte es 74 × 63) y su escala en píxeles. */
    private static final double ANCHO = 148, ALTO = 126, ESCALA = 4;

    /**
     * Dibuja el medidor con su valor y título y lo devuelve como imagen de Swing. Se puede llamar desde cualquier
     * hilo (el de Swing incluido): dibuja en el de JavaFX y espera.
     */
    public static BufferedImage imagen(Escala m, double valor) {
        if (Platform.isFxApplicationThread()) {
            return dibujarImagen(m, valor);
        }
        ArranqueFX.asegurar();
        AtomicReference<BufferedImage> r = new AtomicReference<>();
        CountDownLatch listo = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                r.set(dibujarImagen(m, valor));
            } finally {
                listo.countDown();
            }
        });
        try {
            if (!listo.await(20, TimeUnit.SECONDS)) {
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
        return r.get();
    }

    private static BufferedImage dibujarImagen(Escala m, double valor) {
        Canvas c = new Canvas(ANCHO * ESCALA, ALTO * ESCALA);
        GraphicsContext g = c.getGraphicsContext2D();
        g.scale(ESCALA, ESCALA);
        Color tinta = Color.web(PaletaSiCRA.TEXTO);
        double alturaCaratula = 82;
        MedidorFX.dibujar(g, ANCHO, alturaCaratula, m.minimo(), m.maximo(), m.paso(), m.zonas(), valor, tinta);
        g.setFill(tinta);
        g.setTextAlign(TextAlignment.CENTER);
        g.setTextBaseline(VPos.TOP);
        g.setFont(Font.font(null, FontWeight.BOLD, 19));
        g.fillText(MedidorFX.formato(valor), ANCHO / 2, alturaCaratula + 4);
        g.setFont(Font.font(13));
        g.fillText(m.titulo(), ANCHO / 2, alturaCaratula + 27);
        SnapshotParameters p = new SnapshotParameters();
        p.setFill(Color.TRANSPARENT);
        return SwingFXUtils.fromFXImage(c.snapshot(p, null), null);
    }
}
