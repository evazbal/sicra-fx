package mx.sicra.fx.mapalotes;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al Mapa de lotes. */
public final class MapaLotesFX {

    private MapaLotesFX() {
    }

    /** ¿El Java trae el navegador de JavaFX (módulo javafx.web)? Sin él no hay mapa (no hay versión Swing). */
    public static boolean disponible() {
        try {
            Class.forName("javafx.scene.web.WebView");
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** La ventana abierta (una sola): una petición nueva la reemplaza (p. ej. para resaltar otro lote). */
    private static VentanaFX abierta;

    /**
     * Muestra el mapa SIN bloquear (se puede seguir trabajando en Lotes) y vuelve de inmediato. Se llama desde
     * el hilo de Swing.
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesMapaLotes opciones) {
        if (!disponible()) {
            throw new IllegalStateException("Este Java no incluye el navegador de JavaFX (javafx.web): "
                    + "actualice SiCRA para usar el Mapa de lotes.");
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String titulo = "Mapa de lotes" + (opciones.empresa() == null || opciones.empresa().isBlank()
                ? "" : " · " + opciones.empresa()) + " · SiCRA";
        if (abierta != null && abierta.isDisplayable()) {
            abierta.dispose();
        }
        VentanaFX v = new VentanaFX(duenio, titulo, false);
        abierta = v;
        v.mostrar(() -> {
            FXMLLoader cargador = new FXMLLoader(MapaLotesFX.class.getResource("MapaLotes.fxml"));
            Parent raiz = cargador.load();
            cargador.<MapaLotesControlador>getController().configurar(opciones);
            return raiz;
        });
    }
}
