package mx.sicra.fx.insumos;

import java.awt.Window;
import java.util.List;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de insumos. */
public final class SelectorInsumosFX {

    private SelectorInsumosFX() {
    }

    /**
     * Muestra el selector (modal) y espera. Se llama desde el hilo de Swing.
     *
     * @return los insumos elegidos (uno solo si {@code varios} es {@code false}), o vacío si se canceló
     */
    public static Optional<List<InsumoElegible>> seleccionar(Window duenio, TemaVisual tema, String titulo,
            OpcionesSelectorInsumos opciones) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, (titulo == null ? "Seleccionar insumos" : titulo) + " · SiCRA", true)
                .mostrarYEsperar(() -> {
                    FXMLLoader cargador = new FXMLLoader(SelectorInsumosFX.class.getResource("SelectorInsumos.fxml"));
                    Parent raiz = cargador.load();
                    cargador.<SelectorInsumosControlador>getController().configurar(opciones);
                    return raiz;
                });
    }
}
