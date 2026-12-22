package mx.sicra.fx.programas;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/**
 * Punto de entrada desde Swing a Programas de nutrición (versión JavaFX en prueba: F2 = pestaña Programas; las
 * pestañas de Aplicaciones y Melgas destino llegan en F3/F4, mientras ProgNutUI sigue siendo la oficial).
 */
public final class ProgramasFX {

    private ProgramasFX() {
    }

    private static VentanaFX abierta;

    /** Sin bloquear; una sola ventana (si ya está abierta, se trae al frente). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesProgramas opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Programas de nutrición (prueba JavaFX) · SiCRA", false);
        abierta = v;
        v.mostrar(() -> construir(opciones));
    }

    private static Parent construir(OpcionesProgramas opciones) throws Exception {
        FXMLLoader cargador = new FXMLLoader(ProgramasFX.class.getResource("Programas.fxml"));
        Parent raiz = cargador.load();
        ProgramasControlador c = cargador.getController();
        c.configurar(opciones);
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        return raiz;
    }
}
