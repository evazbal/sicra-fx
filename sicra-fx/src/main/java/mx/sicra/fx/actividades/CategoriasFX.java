package mx.sicra.fx.actividades;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Categorías de inversión y actividades. */
public final class CategoriasFX {

    private CategoriasFX() {
    }

    /** Catálogo (modal; vuelve al cerrarse). Se llama desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Categorías de inversión y actividades · SiCRA", true).temaAyuda("CatInversion")
                .mostrarYEsperar(() -> FXMLLoader.load(CategoriasFX.class.getResource("Categorias.fxml")));
    }
}
