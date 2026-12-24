package mx.sicra.fx.cobranza;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Cobranza de embarques en JavaFX. */
public final class CobranzaFX {

    private CobranzaFX() {
    }

    private static VentanaFX abierta;
    private static CobranzaPantalla pantalla;

    /**
     * Sin bloquear; una sola ventana (si ya está abierta se trae al frente y, si se pide, se elige el embarque). Desde el
     * hilo de Swing.
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesCobranza opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            CobranzaPantalla p = pantalla;
            if (p != null && opciones.idEmbarque() > 0) {
                ArranqueFX.enFX(() -> p.irA(opciones.idEmbarque()));
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Cobranza de embarques" + emp + " · SiCRA", false).temaAyuda("Cosecha");
        abierta = v;
        v.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                pantalla = null;
                if (opciones.alCerrar() != null) {
                    opciones.alCerrar().run();
                }
            }
        });
        v.mostrar(() -> construir(opciones));
    }

    static Parent construir(OpcionesCobranza opciones) {
        CobranzaPantalla p = new CobranzaPantalla(opciones);
        pantalla = p;
        VentanaFX.alCerrar(p.raiz(), p::antesDeCerrar);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesCobranza opciones) {
        return construir(opciones);
    }
}
