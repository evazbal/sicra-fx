package mx.sicra.fx.fitosanitario;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Fitosanitario integral en JavaFX. */
public final class FitosanitarioFX {

    private FitosanitarioFX() {
    }

    private static VentanaFX abierta;

    /** Sin bloquear; una sola ventana (si ya está abierta se trae al frente). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesFito opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Fitosanitario integral · SiCRA", false).temaAyuda("Fitosanitario");
        abierta = v;
        if (opciones.alCerrar() != null) {
            v.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosed(java.awt.event.WindowEvent e) {
                    opciones.alCerrar().run();
                }
            });
        }
        v.mostrar(() -> construir(opciones));
    }

    static Parent construir(OpcionesFito opciones) {
        FitosanitarioPantalla p = new FitosanitarioPantalla(opciones);
        VentanaFX.alCerrar(p.raiz(), p::antesDeCerrar);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesFito opciones) {
        return construir(opciones);
    }
}
