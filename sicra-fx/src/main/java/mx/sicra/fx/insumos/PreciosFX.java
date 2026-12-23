package mx.sicra.fx.insumos;

import java.awt.Window;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Precios de insumos (reemplaza a interfaces.Precios, que queda de respaldo). */
public final class PreciosFX {

    private PreciosFX() {
    }

    private static final String TITULO = "Precios de insumos · SiCRA";
    private static VentanaFX abierta;
    private static PreciosControlador controlador;

    /**
     * Sin bloquear (Dashboard, «Ir a corregir»): una sola ventana; si ya está abierta, se trae al frente y, si se
     * pide, muestra el insumo. Desde el hilo de Swing.
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesPrecios opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            PreciosControlador c = controlador;
            if (c != null && opciones.idInsumo() > 0) {
                Platform.runLater(() -> c.irA(opciones.idInsumo()));
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, TITULO, false).temaAyuda("PrecioInsumos");
        abierta = v;
        v.mostrar(() -> construir(opciones, true));
    }

    /** Modal (p. ej. desde Programas de nutrición, que recarga sus precios al volver). Desde el hilo de Swing. */
    public static void abrirYEsperar(Window duenio, TemaVisual tema, OpcionesPrecios opciones) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, TITULO, true).temaAyuda("PrecioInsumos").mostrarYEsperar(() -> construir(opciones, false));
    }

    private static Parent construir(OpcionesPrecios opciones, boolean recordar) throws Exception {
        FXMLLoader cargador = new FXMLLoader(PreciosFX.class.getResource("Precios.fxml"));
        Parent raiz = cargador.load();
        PreciosControlador c = cargador.getController();
        c.configurar(opciones);
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        if (recordar) {
            controlador = c;
        }
        return raiz;
    }
}
