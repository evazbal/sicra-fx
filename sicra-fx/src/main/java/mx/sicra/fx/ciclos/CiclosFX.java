package mx.sicra.fx.ciclos;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a la pantalla de Ciclos de cultivo. */
public final class CiclosFX {

    private CiclosFX() {
    }

    /**
     * Abre la pantalla (modal) y ESPERA a que se cierre, como la pantalla Swing anterior: al volver, quien
     * llama recarga sus combos de ciclos. Se llama desde el hilo de Swing.
     *
     * @param duenio ventana Swing dueña (Lotes)
     * @param tema   tema visual del usuario (el mismo que usa Swing)
     */
    public static void abrir(Window duenio, TemaVisual tema) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Ciclos de cultivo · SiCRA", true)
                .mostrarYEsperar(() -> FXMLLoader.load(CiclosFX.class.getResource("Ciclos.fxml")));
    }
}
