package mx.sicra.fx.tiposplanta;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.tiposplanta.TipoPlanta;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de tipo de planta (material de siembra). */
public final class SelectorTipoPlantaFX {

    private SelectorTipoPlantaFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param idCultivo     cultivo del lote (≤ 0 = todos los materiales)
     * @param nombreCultivo para el título (puede ser null)
     * @param idActual      material ya elegido (0 = ninguno), queda preseleccionado
     * @return el material elegido (o recién registrado), o vacío si se canceló
     */
    public static Optional<TipoPlanta> seleccionar(Window duenio, TemaVisual tema, int idCultivo,
            String nombreCultivo, int idActual) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar tipo de planta · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorTipoPlantaFX.class.getResource("SelectorTipoPlanta.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorTipoPlantaControlador>getController().configurar(idCultivo, nombreCultivo, idActual);
            return raiz;
        });
    }
}
