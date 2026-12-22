package mx.sicra.fx.programas;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;

/**
 * Punto de entrada al selector global «Aplicaciones…»: elegir aplicaciones de cualquier programa o lote e imprimirlas
 * juntas (estándar, compacto o formato móvil). Sin bloquear: queda abierto para generar otro reporte.
 */
public final class SelectorAplicacionesReporteFX {

    private SelectorAplicacionesReporteFX() {
    }

    private static VentanaFX abierta;

    /**
     * Desde el hilo de Swing; una sola ventana (si ya está abierta, se trae al frente).
     *
     * @param idProgramaPreferido programa con el que se abre filtrado (0 = todos)
     */
    public static void abrir(Window duenio, int idEmpresa, int idProgramaPreferido,
            OpcionesProgramas.ImpresionAplicaciones impresion) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        VentanaFX v = new VentanaFX(duenio, "Reporte de aplicaciones · SiCRA", false);
        abierta = v;
        v.mostrar(() -> {
            FXMLLoader cargador = new FXMLLoader(SelectorAplicacionesReporteFX.class
                    .getResource("SelectorAplicacionesReporte.fxml"));
            Parent raiz = cargador.load();
            cargador.<SelectorAplicacionesReporteControlador>getController()
                    .configurar(idEmpresa, idProgramaPreferido, impresion);
            return raiz;
        });
    }
}
