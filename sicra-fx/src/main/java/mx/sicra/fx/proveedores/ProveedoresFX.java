package mx.sicra.fx.proveedores;

import java.awt.Window;
import java.util.List;
import java.util.function.BiConsumer;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.core.proveedores.FichaProveedor;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al catálogo de Proveedores. */
public final class ProveedoresFX {

    private ProveedoresFX() {
    }

    /**
     * Catálogo (modal de documento: los PDF que abra quedan usables; vuelve al cerrarse). Se llama desde el hilo
     * de Swing.
     *
     * @param listadoPdf arma y muestra el listado de los proveedores visibles (hilo de Swing, con la ventana
     *                   del catálogo como dueña); {@code null} = sin botón
     */
    public static void abrir(Window duenio, TemaVisual tema, BiConsumer<Window, List<FichaProveedor>> listadoPdf) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Proveedores · SiCRA", true).temaAyuda("Proveedores").mostrarYEsperar(() -> {
            FXMLLoader cargador = new FXMLLoader(ProveedoresFX.class.getResource("Proveedores.fxml"));
            Parent raiz = cargador.load();
            cargador.<ProveedoresControlador>getController().configurar(listadoPdf);
            return raiz;
        });
    }
}
