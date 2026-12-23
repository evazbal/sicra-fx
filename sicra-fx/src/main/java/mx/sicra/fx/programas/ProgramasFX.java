package mx.sicra.fx.programas;

import java.awt.Window;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/**
 * Punto de entrada desde Swing a Programas de nutrición, la pantalla OFICIAL desde el 22-dic-2026 (pestañas
 * Programas, Aplicaciones y Melgas destino). ProgNutUI (Swing) queda de respaldo.
 */
public final class ProgramasFX {

    private ProgramasFX() {
    }

    private static VentanaFX abierta;
    private static ProgramasControlador controlador;

    /** Sin bloquear; una sola ventana (si ya está abierta, se trae al frente). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesProgramas opciones) {
        abrir(duenio, tema, opciones, 0, 0);
    }

    /**
     * Como {@link #abrir(Window, TemaVisual, OpcionesProgramas)}, posicionada en ese programa y aplicación («Ir a
     * corregir»); si ya está abierta, se trae al frente y se mueve ahí.
     */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesProgramas opciones, int idPrograma,
            int idAplicacion) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            ProgramasControlador c = controlador;
            if (c != null && idPrograma > 0) {
                Platform.runLater(() -> c.irA(idPrograma, idAplicacion));
            }
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Programas de nutrición · SiCRA", false).temaAyuda("Programas");
        abierta = v;
        v.mostrar(() -> {
            Parent raiz = construir(opciones);
            if (idPrograma > 0) {
                controlador.irA(idPrograma, idAplicacion);
            }
            return raiz;
        });
    }

    private static Parent construir(OpcionesProgramas opciones) throws Exception {
        FXMLLoader cargador = new FXMLLoader(ProgramasFX.class.getResource("Programas.fxml"));
        Parent raiz = cargador.load();
        ProgramasControlador c = cargador.getController();
        controlador = c;
        c.configurar(opciones);
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        return raiz;
    }
}
