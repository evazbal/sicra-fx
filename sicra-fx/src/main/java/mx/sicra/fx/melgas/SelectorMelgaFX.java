package mx.sicra.fx.melgas;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.PedidoMelga;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de melga. */
public final class SelectorMelgaFX {

    private SelectorMelgaFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param pantalla  nombre corto de la pantalla que lo abre (para recordar el último lote)
     * @return la melga elegida, o vacío si se canceló
     */
    public static Optional<MelgaElegible> seleccionar(Window duenio, TemaVisual tema, PedidoMelga pedido,
            String pantalla, int idUsuario) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar melga · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorMelgaFX.class.getResource("SelectorMelga.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorMelgaControlador>getController().configurar(pedido, pantalla, idUsuario);
            return raiz;
        });
    }
}
