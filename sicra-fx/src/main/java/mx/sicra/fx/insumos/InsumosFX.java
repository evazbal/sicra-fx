package mx.sicra.fx.insumos;

import java.awt.Window;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing al catálogo de Insumos. */
public final class InsumosFX {

    private InsumosFX() {
    }

    private static VentanaFX abierta;
    private static InsumosControlador controlador;

    /**
     * Sin bloquear (desde el Dashboard): una sola ventana; si ya está abierta, se trae al frente y, si se pide,
     * se muestra el insumo. Se llama desde el hilo de Swing.
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesInsumos opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            InsumosControlador c = controlador;
            if (c != null && opciones.idSeleccionar() > 0) {
                Platform.runLater(() -> c.irA(opciones.idSeleccionar()));
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Catálogo de insumos · SiCRA", false).temaAyuda("Insumos");
        abierta = v;
        v.mostrar(() -> construir(opciones, true));
    }

    /** Modal (p. ej. desde Programas nutricionales, que recarga sus insumos al volver). */
    public static void abrirYEsperar(Window duenio, TemaVisual tema, OpcionesInsumos opciones) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Catálogo de insumos · SiCRA", true).temaAyuda("Insumos").mostrarYEsperar(() -> construir(opciones, false));
    }

    private static Parent construir(OpcionesInsumos opciones, boolean recordar) throws Exception {
        FXMLLoader cargador = new FXMLLoader(InsumosFX.class.getResource("Insumos.fxml"));
        Parent raiz = cargador.load();
        InsumosControlador c = cargador.getController();
        c.configurar(opciones);
        if (recordar) {
            controlador = c;
        }
        return raiz;
    }
}
