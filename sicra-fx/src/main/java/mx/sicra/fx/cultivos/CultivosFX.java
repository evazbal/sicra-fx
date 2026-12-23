package mx.sicra.fx.cultivos;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al Catálogo de cultivos (el permiso de administrador lo revisa quien llama). */
public final class CultivosFX {

    private CultivosFX() {
    }

    /** Catálogo (modal; vuelve al cerrarse). Se llama desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Catálogo de cultivos · SiCRA", true).temaAyuda("CatalogoCultivos")
                .mostrarYEsperar(() -> FXMLLoader.load(CultivosFX.class.getResource("Cultivos.fxml")));
    }
}
