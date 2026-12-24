package mx.sicra.fx.movil;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a la bandeja de actividades reportadas desde el móvil, en JavaFX. */
public final class BandejaFX {

    private BandejaFX() {
    }

    private static VentanaFX abierta;

    /** Sin bloquear; una sola ventana (si ya está abierta se trae al frente). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesBandeja opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Actividades reportadas desde el campo" + emp + " · SiCRA", false)
                .temaAyuda("Eventos");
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

    static Parent construir(OpcionesBandeja opciones) {
        BandejaPantalla p = new BandejaPantalla(opciones);
        VentanaFX.alCerrar(p.raiz(), p::antesDeCerrar);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesBandeja opciones) {
        return construir(opciones);
    }
}
