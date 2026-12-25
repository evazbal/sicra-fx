package mx.sicra.fx.salud;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a Salud de datos (solo Administradores), en JavaFX. */
public final class SaludFX {

    private SaludFX() {
    }

    private static VentanaFX abierta;

    /**
     * Sin bloquear ni ser modal (se va a corregir y se vuelve a revisar); una sola ventana: si ya está abierta se trae
     * al frente. Desde el hilo de Swing.
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesSalud opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Salud de datos" + emp + " · SiCRA", false).temaAyuda("SaludDatos");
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

    static Parent construir(OpcionesSalud opciones) {
        SaludPantalla p = new SaludPantalla(opciones);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesSalud opciones) {
        return construir(opciones);
    }
}
