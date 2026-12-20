package mx.sicra.fx.mapalotes;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.time.LocalDateTime;
import java.util.List;

/**
 * La vista actual del Mapa de lotes, para que la aplicación anfitriona arme un PDF (botón «PDF»).
 *
 * @param imagen     el mapa tal como se ve (sin los botones de zoom), con sus etiquetas y su atribución
 * @param capa       «Calles» o «Satélite»
 * @param resumen    «8 de 14 lotes en el mapa · 6 sin ubicación»
 * @param leyenda    cultivos visibles con su color y cuántos lotes
 * @param atribucion créditos de la capa de mapa (obligatorios al publicar la imagen)
 */
public record CapturaMapa(BufferedImage imagen, String empresa, String cultivo, String predio, String capa,
        String resumen, List<ElementoLeyenda> leyenda, String atribucion, LocalDateTime cuando) {

    public CapturaMapa {
        leyenda = List.copyOf(leyenda);
    }

    /** Un cultivo en la leyenda. */
    public record ElementoLeyenda(String cultivo, Color color, long lotes) {
    }
}
