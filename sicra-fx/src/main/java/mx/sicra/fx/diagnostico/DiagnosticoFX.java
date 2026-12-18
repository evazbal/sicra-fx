package mx.sicra.fx.diagnostico;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Punto de entrada del diagnóstico de JavaFX, para abrirlo desde el Dashboard Swing de Pineapple.
 * Se llama en el hilo de Swing.
 */
public final class DiagnosticoFX {

    private DiagnosticoFX() {
    }

    /**
     * @param duenio      ventana Swing dueña (el Dashboard)
     * @param temaOscuro  preferencia de tema del usuario en Pineapple
     */
    public static void abrir(Window duenio, boolean temaOscuro) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(temaOscuro));
        new VentanaFX(duenio, "Diagnóstico de JavaFX · SiCRA", true)
                .mostrar(() -> FXMLLoader.load(DiagnosticoFX.class.getResource("Diagnostico.fxml")));
    }
}
