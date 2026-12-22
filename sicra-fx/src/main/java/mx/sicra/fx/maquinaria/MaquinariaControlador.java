package mx.sicra.fx.maquinaria;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import mx.sicra.fx.componentes.DialogosFX;

/**
 * Ventana de Maquinaria agrícola en JavaFX (migración por fases, PLAN «Diseño de Maquinaria»). F1: Inventario
 * de flota y Catálogo de servicios; F2: Lecturas; las demás se agregan en las siguientes fases.
 */
public class MaquinariaControlador {

    @FXML private Label lblEmpresa;
    @FXML private TabPane pestanas;
    @FXML private InventarioControlador inventarioController;
    @FXML private ServiciosControlador serviciosController;
    @FXML private LecturasControlador lecturasController;

    void configurar(OpcionesMaquinaria op) {
        lblEmpresa.setText(op.razonSocial() == null || op.razonSocial().isBlank() ? ""
                : "Empresa: " + op.razonSocial());
        inventarioController.configurar(op);
        serviciosController.configurar(op);
        // Guardar lecturas cambia la «Última lectura» del inventario; un equipo nuevo o dado de baja cambia la
        // flota que se lee: cada pestaña se refresca al entrar.
        lecturasController.configurar(op, inventarioController::refrescar);
        pestanas.getSelectionModel().selectedIndexProperty().addListener((o, a, i) -> {
            switch (i.intValue()) {
                case 0 -> inventarioController.refrescar();
                case 1 -> lecturasController.refrescar();
                default -> { }
            }
        });
    }

    /** Al cerrar: si hay captura sin guardar, se confirma. */
    void antesDeCerrar(Runnable cerrar) {
        String que = inventarioController.sucio() ? "Los datos del equipo"
                : lecturasController.sucio() ? "Las lecturas capturadas"
                : serviciosController.sucio() ? "Los datos del servicio" : null;
        if (que == null) {
            cerrar.run();
            return;
        }
        DialogosFX.confirmar(pestanas, "Cambios sin guardar", que + " no se han guardado. ¿Cerrar de todos modos?",
                "Cerrar sin guardar", true, cerrar);
    }
}
