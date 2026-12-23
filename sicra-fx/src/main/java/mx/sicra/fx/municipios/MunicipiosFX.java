package mx.sicra.fx.municipios;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Puntos de entrada desde Swing al catálogo de Municipios. */
public final class MunicipiosFX {

    private MunicipiosFX() {
    }

    /** Catálogo (modal; vuelve al cerrarse). Se llama desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Municipios · SiCRA", true).temaAyuda("Municipios")
                .mostrarYEsperar(() -> FXMLLoader.load(MunicipiosFX.class.getResource("Municipios.fxml")));
    }
}
