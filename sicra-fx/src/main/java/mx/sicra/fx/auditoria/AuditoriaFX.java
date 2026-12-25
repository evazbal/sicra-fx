package mx.sicra.fx.auditoria;

import java.awt.Window;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Punto de entrada desde Swing a la Auditoría de operaciones (solo Administradores), en JavaFX. */
public final class AuditoriaFX {

    private AuditoriaFX() {
    }

    private static VentanaFX abierta;

    /** Sin bloquear ni ser modal; una sola ventana: si ya está abierta se trae al frente. Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesAuditoria opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        String emp = opciones.empresa() == null || opciones.empresa().isBlank() ? "" : " — " + opciones.empresa();
        VentanaFX v = new VentanaFX(duenio, "Auditoría de operaciones" + emp + " · SiCRA", false).temaAyuda("Auditoria");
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

    static Parent construir(OpcionesAuditoria opciones) {
        AuditoriaPantalla p = new AuditoriaPantalla(opciones);
        p.iniciar();
        return p.raiz();
    }

    /** Para pruebas (arnés con base local): la pantalla sin ventana. */
    public static Parent paraPrueba(OpcionesAuditoria opciones) {
        return construir(opciones);
    }
}
