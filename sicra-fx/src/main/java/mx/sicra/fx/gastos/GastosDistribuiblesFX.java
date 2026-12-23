package mx.sicra.fx.gastos;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Gastos Distribuibles en JavaFX. */
public final class GastosDistribuiblesFX {

    private GastosDistribuiblesFX() {
    }

    private static VentanaFX abierta;
    private static GastosDistribuiblesControlador controlador;

    /**
     * Sin bloquear; una sola ventana (si ya está abierta, se trae al frente). Desde el hilo de Swing.
     *
     * @param idGasto gasto a mostrar al abrir (0 = ninguno), p. ej. desde Salud de datos
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesGastos opciones, int idGasto) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            if (idGasto > 0) {
                ArranqueFX.enFX(() -> {
                    if (controlador != null) {
                        controlador.irA(idGasto);
                    }
                });
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Gastos distribuibles · SiCRA", false).temaAyuda("Distribuibles");
        abierta = v;
        controlador = null;
        v.mostrar(() -> construir(opciones, idGasto));
    }

    static Parent construir(OpcionesGastos opciones, int idGasto) throws Exception {
        FXMLLoader cargador = new FXMLLoader(GastosDistribuiblesFX.class.getResource("GastosDistribuibles.fxml"));
        Parent raiz = cargador.load();
        GastosDistribuiblesControlador c = cargador.getController();
        c.configurar(opciones, idGasto);
        controlador = c;
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        return raiz;
    }
}
