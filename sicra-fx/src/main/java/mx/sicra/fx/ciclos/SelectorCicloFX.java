package mx.sicra.fx.ciclos;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import mx.sicra.core.ciclos.Ciclo;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de ciclo. */
public final class SelectorCicloFX {

    private SelectorCicloFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param duenio  ventana Swing dueña
     * @param tema    tema visual del usuario
     * @param idActual ciclo ya elegido en la pantalla que llama (0 = ninguno), queda preseleccionado
     * @return el ciclo elegido, o vacío si se canceló
     */
    public static Optional<Ciclo> seleccionar(Window duenio, TemaVisual tema, int idActual) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar ciclo · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorCicloFX.class.getResource("SelectorCiclo.fxml"));
            var raiz = cargador.<javafx.scene.Parent>load();
            cargador.<SelectorCicloControlador>getController().preseleccionar(idActual);
            return raiz;
        });
    }
}
