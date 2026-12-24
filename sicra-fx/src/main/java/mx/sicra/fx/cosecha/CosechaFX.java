package mx.sicra.fx.cosecha;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Cosecha (embarques) en JavaFX. */
public final class CosechaFX {

    private CosechaFX() {
    }

    private static VentanaFX abierta;

    /** Sin bloquear; una sola ventana (si ya está abierta se trae al frente). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesCosecha opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Cosecha" + emp + " · SiCRA", false).temaAyuda("Cosecha");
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

    static Parent construir(OpcionesCosecha opciones) {
        CosechaPantalla p = new CosechaPantalla(opciones);
        VentanaFX.alCerrar(p.raiz(), p::antesDeCerrar);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesCosecha opciones) {
        return construir(opciones);
    }
}
