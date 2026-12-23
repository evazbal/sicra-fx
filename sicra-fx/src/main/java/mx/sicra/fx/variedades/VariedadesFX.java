package mx.sicra.fx.variedades;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Puntos de entrada desde Swing al catálogo de Variedades. */
public final class VariedadesFX {

    private VariedadesFX() {
    }

    /** Catálogo (modal; vuelve al cerrarse). Se llama desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Variedades · SiCRA", true).temaAyuda("Variedades")
                .mostrarYEsperar(() -> FXMLLoader.load(VariedadesFX.class.getResource("Variedades.fxml")));
    }
}
