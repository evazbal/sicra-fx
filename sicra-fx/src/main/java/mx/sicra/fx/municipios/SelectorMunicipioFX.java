package mx.sicra.fx.municipios;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de municipio. */
public final class SelectorMunicipioFX {

    private SelectorMunicipioFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param idActual municipio ya elegido (0 = ninguno), queda preseleccionado
     * @return el municipio elegido (o recién registrado), o vacío si se canceló
     */
    public static Optional<Municipio> seleccionar(Window duenio, TemaVisual tema, int idActual) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar municipio · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorMunicipioFX.class.getResource("SelectorMunicipio.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorMunicipioControlador>getController().configurar(idActual);
            return raiz;
        });
    }
}
