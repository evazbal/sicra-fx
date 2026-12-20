package mx.sicra.fx.proveedores;

import java.awt.Window;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.proveedores.FichaProveedor;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al selector de proveedor. */
public final class SelectorProveedorFX {

    private SelectorProveedorFX() {
    }

    /**
     * Muestra el selector (modal) y espera la elección. Se llama desde el hilo de Swing.
     *
     * @param idActual proveedor ya elegido (0 = ninguno), queda preseleccionado
     * @return el proveedor elegido (o recién registrado), o vacío si se canceló
     */
    public static Optional<FichaProveedor> seleccionar(Window duenio, TemaVisual tema, int idActual) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        return new VentanaFX(duenio, "Seleccionar proveedor · SiCRA", true).mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorProveedorFX.class.getResource("SelectorProveedor.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorProveedorControlador>getController().configurar(idActual);
            return raiz;
        });
    }
}
