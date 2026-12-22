package mx.sicra.fx.maquinaria;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import mx.sicra.fx.componentes.DialogosFX;

/**
 * Ventana de Maquinaria agrícola en JavaFX (migración por fases, PLAN «Diseño de Maquinaria»). F1: pestañas
 * Inventario de flota y Catálogo de servicios; las demás se agregan en las siguientes fases.
 */
public class MaquinariaControlador {

    @FXML private Label lblEmpresa;
    @FXML private TabPane pestanas;
    @FXML private InventarioControlador inventarioController;
    @FXML private ServiciosControlador serviciosController;

    void configurar(OpcionesMaquinaria op) {
        lblEmpresa.setText(op.razonSocial() == null || op.razonSocial().isBlank() ? ""
                : "Empresa: " + op.razonSocial());
        inventarioController.configurar(op);
        serviciosController.configurar(op);
    }

    /** Al cerrar: si hay captura sin guardar, se confirma. */
    void antesDeCerrar(Runnable cerrar) {
        String que = inventarioController.sucio() ? "Los datos del equipo" : serviciosController.sucio()
                ? "Los datos del servicio" : null;
        if (que == null) {
            cerrar.run();
            return;
        }
        DialogosFX.confirmar(pestanas, "Cambios sin guardar", que + " no se han guardado. ¿Cerrar de todos modos?",
                "Cerrar sin guardar", true, cerrar);
    }
}
