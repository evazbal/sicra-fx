package mx.sicra.fx.biobalance;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.core.biobalance.foliar.FoliarServicio;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a la ventana «Análisis foliar» en JavaFX (una sola, sin ser modal). */
public final class FoliarFX {

    private FoliarFX() {
    }

    private static VentanaFX abierta;

    /** Desde el hilo de Swing; si ya está abierta se trae al frente. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesFoliar opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Análisis foliar" + emp + " · SiCRA", false).temaAyuda("AnalisisFoliar");
        abierta = v;
        v.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (opciones.alCerrar() != null) {
                    opciones.alCerrar().run();
                }
            }
        });
        v.mostrar(() -> construir(opciones));
    }

    static Parent construir(OpcionesFoliar opciones) {
        FoliarPantalla p = new FoliarPantalla(opciones, new FoliarServicio(opciones.cambios()));
        VentanaFX.alCerrar(p.raiz(), p::antesDeCerrar);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesFoliar opciones) {
        return construir(opciones);
    }
}
