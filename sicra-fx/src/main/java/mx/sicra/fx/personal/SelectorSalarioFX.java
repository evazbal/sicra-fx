package mx.sicra.fx.personal;

import java.awt.Window;
import java.util.List;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.personal.CambioSalario;
import mx.sicra.core.personal.Salario;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de salario. */
public final class SelectorSalarioFX {

    private SelectorSalarioFX() {
    }

    /**
     * Muestra el selector (modal) y espera. Se llama desde el hilo de Swing. Ya CONFIRMADO por el usuario.
     *
     * @param actuales el salario que hoy tiene cada persona marcada
     * @return el salario elegido, o vacío si se canceló
     */
    public static Optional<Salario> seleccionar(Window duenio, TemaVisual tema, List<CambioSalario.Actual> actuales) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Cambiar salario · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorSalarioFX.class.getResource("SelectorSalario.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorSalarioControlador>getController().configurar(actuales);
            return raiz;
        });
    }
}
