package mx.sicra.fx.programas;

import java.awt.Window;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;

/** Requisiciones de compra por aplicaciones (JavaFX). Una sola ventana. */
public final class RequisicionesFX {

    private RequisicionesFX() {
    }

    private static VentanaFX abierta;

    /** Sin bloquear, desde el hilo de Swing; si ya está abierta, se trae al frente. */
    public static void abrir(Window duenio, TemaVisual tema, OpcionesRequisiciones opciones) {
        if (abierta != null && abierta.isDisplayable()) {
            abierta.toFront();
            return;
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, "Requisiciones de compra · SiCRA", false);
        abierta = v;
        v.mostrar(() -> construir(opciones));
    }

    static Parent construir(OpcionesRequisiciones opciones) throws Exception {
        FXMLLoader cargador = new FXMLLoader(RequisicionesFX.class.getResource("Requisiciones.fxml"));
        Parent raiz = cargador.load();
        RequisicionesControlador c = cargador.getController();
        c.configurar(opciones);
        VentanaFX.alCerrar(raiz, c::antesDeCerrar);
        return raiz;
    }
}
