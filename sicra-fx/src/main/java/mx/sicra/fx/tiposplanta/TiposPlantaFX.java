package mx.sicra.fx.tiposplanta;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Puntos de entrada desde Swing al catálogo de Tipos de planta (material de siembra). */
public final class TiposPlantaFX {

    private TiposPlantaFX() {
    }

    /** Catálogo (modal; vuelve al cerrarse). Se llama desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Tipos de planta · SiCRA", true).temaAyuda("TipoPlanta")
                .mostrarYEsperar(() -> FXMLLoader.load(TiposPlantaFX.class.getResource("TiposPlanta.fxml")));
    }
}
