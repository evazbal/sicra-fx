package mx.sicra.fx.personal;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al catálogo Personal de Campo. */
public final class PersonalCampoFX {

    private PersonalCampoFX() {
    }

    /** Catálogo (modal; vuelve al cerrarse). Se llama desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Personal de Campo · SiCRA", true).temaAyuda("PersonalCampo")
                .mostrarYEsperar(() -> FXMLLoader.load(PersonalCampoFX.class.getResource("PersonalCampo.fxml")));
    }
}
