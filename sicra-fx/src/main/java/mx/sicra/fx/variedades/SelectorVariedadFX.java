package mx.sicra.fx.variedades;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.variedades.Variedad;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de variedad. */
public final class SelectorVariedadFX {

    private SelectorVariedadFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param idCultivo     cultivo del lote (≤ 0 = todas las variedades)
     * @param nombreCultivo para el título (puede ser null)
     * @param idActual      variedad ya elegida (0 = ninguna), queda preseleccionada
     * @return la variedad elegida (o recién registrada), o vacío si se canceló
     */
    public static Optional<Variedad> seleccionar(Window duenio, TemaVisual tema, int idCultivo, String nombreCultivo,
            int idActual) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar variedad · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorVariedadFX.class.getResource("SelectorVariedad.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorVariedadControlador>getController().configurar(idCultivo, nombreCultivo, idActual);
            return raiz;
        });
    }
}
