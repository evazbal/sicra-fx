package mx.sicra.fx.protocolos;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.core.protocolos.ProtocolosServicio;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a la ventana «Plantillas de protocolo» en JavaFX (una sola, sin ser modal). */
public final class ProtocolosFX {

    private ProtocolosFX() {
    }

    private static VentanaFX abierta;

    /** Desde el hilo de Swing; si ya está abierta se trae al frente. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesProtocolos opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Plantillas de protocolo" + emp + " · SiCRA", false).temaAyuda("Protocolos");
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

    static Parent construir(OpcionesProtocolos opciones) {
        ProtocolosPantalla p = new ProtocolosPantalla(opciones, new ProtocolosServicio(opciones.cambios()));
        VentanaFX.alCerrar(p.raiz(), p::antesDeCerrar);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesProtocolos opciones) {
        return construir(opciones);
    }
}
