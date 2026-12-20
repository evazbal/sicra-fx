package mx.sicra.fx.aplicaciones;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.aplicaciones.AplicacionElegible;
import mx.sicra.core.aplicaciones.PedidoAplicacion;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de aplicación. */
public final class SelectorAplicacionFX {

    private SelectorAplicacionFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param programa texto del programa para el encabezado (p. ej. «(12) PIÑA MD2 · CICLO 2025-2027»), o {@code null}
     * @return la aplicación elegida (con su costo), o vacío si se canceló
     */
    public static Optional<AplicacionElegible> seleccionar(Window duenio, TemaVisual tema, PedidoAplicacion pedido,
            String programa) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar aplicación · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorAplicacionFX.class.getResource("SelectorAplicacion.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorAplicacionControlador>getController().configurar(pedido, programa);
            return raiz;
        });
    }
}
