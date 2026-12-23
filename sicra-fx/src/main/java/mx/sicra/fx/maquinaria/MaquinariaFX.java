package mx.sicra.fx.maquinaria;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Maquinaria agrícola en JavaFX. */
public final class MaquinariaFX {

    private MaquinariaFX() {
    }

    private static VentanaFX abierta;
    private static MaquinariaControlador controlador;

    /** Sin bloquear; una sola ventana (si ya está abierta, se trae al frente). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesMaquinaria opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Maquinaria agrícola · SiCRA", false).temaAyuda("Maquinaria");
        abierta = v;
        if (opciones.alCerrar() != null) {
            v.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosed(java.awt.event.WindowEvent e) {
                    opciones.alCerrar().run();
                }
            });
        }
        controlador = null;   // el de una ventana anterior ya cerrada
        v.mostrar(() -> construir(opciones));
    }

    /**
     * Con la ventana ya abierta (después de {@link #abrir}), lleva a la pestaña Órdenes con esa orden. Desde el hilo de
     * Swing; si la ventana aún se está construyendo, espera a que esté.
     */
    public static void irAOrden(int idMaquinaria, int idOrden) {
        ArranqueFX.enFX(() -> {
            if (controlador != null) {
                controlador.irAOrden(idMaquinaria, idOrden);
            }
        });
    }

    static Parent construir(OpcionesMaquinaria opciones) throws Exception {
        FXMLLoader cargador = new FXMLLoader(MaquinariaFX.class.getResource("Maquinaria.fxml"));
        Parent raiz = cargador.load();
        MaquinariaControlador c = cargador.getController();
        c.configurar(opciones);
        controlador = c;
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        return raiz;
    }
}
