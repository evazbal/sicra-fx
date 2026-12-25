package mx.sicra.fx.almacen;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a la ventana «Almacén» (pestañas según los permisos del perfil), en JavaFX. */
public final class AlmacenFX {

    private AlmacenFX() {
    }

    private static VentanaFX abierta;
    private static AlmacenPantalla pantalla;
    private static OpcionesAlmacen abiertaCon;

    /**
     * Sin bloquear ni ser modal; una sola ventana: si ya está abierta se trae al frente en la pestaña pedida. Desde el
     * hilo de Swing.
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesAlmacen opciones) {
        if (abierta != null && abierta.isDisplayable() && abiertaCon != null
                && !abiertaCon.pestanas().containsAll(opciones.pestanas())) {
            // se pide con más pestañas (p. ej. una en prueba): se reabre con todas
            abierta.dispose();
            abierta = null;
        }
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            AlmacenPantalla p = pantalla;
            if (p != null) {
                ArranqueFX.enFX(() -> p.irA(opciones.inicial()));
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Almacén" + emp + " · SiCRA", false).temaAyuda(
                opciones.inicial().temaAyuda());
        abierta = v;
        abiertaCon = opciones;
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

    private static int devolucionPendiente;

    /**
     * Lleva la ventana (ya pedida con {@link #abrir}) a esa devolución en la pestaña Devoluciones. Desde el hilo de
     * Swing, justo después de {@code abrir}.
     */
    public static void irADevolucion(int idDevolucion) {
        AlmacenPantalla p = pantalla;
        if (p != null) {
            ArranqueFX.enFX(() -> p.abrirDevolucion(idDevolucion));
        } else {
            devolucionPendiente = idDevolucion;
        }
    }

    private static int sobrantePendiente;

    /** Como {@link #irADevolucion}, para un sobrante de campo en la pestaña Sobrantes. */
    public static void irASobrante(int idSobrante) {
        AlmacenPantalla p = pantalla;
        if (p != null) {
            ArranqueFX.enFX(() -> p.abrirSobrante(idSobrante));
        } else {
            sobrantePendiente = idSobrante;
        }
    }

    static Parent construir(OpcionesAlmacen opciones) {
        AlmacenPantalla p = new AlmacenPantalla(opciones);
        pantalla = p;
        p.iniciar();
        int dev = devolucionPendiente;
        devolucionPendiente = 0;
        if (dev > 0) {
            p.abrirDevolucion(dev);
        }
        int sob = sobrantePendiente;
        sobrantePendiente = 0;
        if (sob > 0) {
            p.abrirSobrante(sob);
        }
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesAlmacen opciones) {
        return construir(opciones);
    }
}
