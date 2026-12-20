package mx.sicra.fx.actividades;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.actividades.Actividad;
import mx.sicra.core.actividades.AlcanceActividades;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de actividades. */
public final class SelectorActividadesFX {

    private SelectorActividadesFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param pantalla  nombre corto de la pantalla que lo abre (para recordar la última categoría)
     * @param idUsuario usuario en sesión (idem)
     * @param idActual  actividad ya elegida (0 = ninguna), queda preseleccionada
     * @return la actividad elegida (o recién registrada), o vacío si se canceló
     */
    public static Optional<Actividad> seleccionar(Window duenio, TemaVisual tema, AlcanceActividades alcance,
            String pantalla, int idUsuario, int idActual) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar actividad · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorActividadesFX.class.getResource("SelectorActividades.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorActividadesControlador>getController().configurar(alcance, pantalla, idUsuario, idActual);
            return raiz;
        });
    }
}
