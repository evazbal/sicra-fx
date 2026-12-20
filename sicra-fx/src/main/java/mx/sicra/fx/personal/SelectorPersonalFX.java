package mx.sicra.fx.personal;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.personal.SeleccionPersonal;
import mx.sicra.core.personal.YaAgregados;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de personal. */
public final class SelectorPersonalFX {

    private SelectorPersonalFX() {
    }

    /**
     * Muestra el selector (modal) y espera. Se llama desde el hilo de Swing.
     *
     * @param yaAgregados personas que la pantalla ya tiene: bloqueadas, o marcables con otro salario
     * @param idUsuario   usuario de SiCRA, para recordar su último tipo de salario
     * @return las personas elegidas con su salario, o vacío si se canceló
     */
    public static Optional<SeleccionPersonal> seleccionar(Window duenio, TemaVisual tema, YaAgregados yaAgregados,
            int idUsuario) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar personal · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorPersonalFX.class.getResource("SelectorPersonal.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorPersonalControlador>getController().configurar(yaAgregados, idUsuario);
            return raiz;
        });
    }
}
