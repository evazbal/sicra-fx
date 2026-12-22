package mx.sicra.fx.maquinaria;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import mx.sicra.fx.componentes.DialogosFX;

/**
 * Ventana de Maquinaria agrícola en JavaFX (migración por fases, PLAN «Diseño de Maquinaria»). F1: Inventario
 * de flota y Catálogo de servicios; F2: Lecturas; F3: Planes, Alertas y Perfiles (semáforo del núcleo); F4: Órdenes de
 * servicio con su costo (captura de gasto compartida); F5: Reportes (RP-123..129, los genera Pineapple con
 * los datos del núcleo). Pantalla oficial; MaquinariaUI queda de respaldo.
 */
public class MaquinariaControlador {

    @FXML private Label lblEmpresa;
    @FXML private TabPane pestanas;
    @FXML private InventarioControlador inventarioController;
    @FXML private ServiciosControlador serviciosController;
    @FXML private LecturasControlador lecturasController;
    @FXML private PlanesControlador planesController;
    @FXML private AlertasControlador alertasController;
    @FXML private PerfilesControlador perfilesController;
    @FXML private OrdenesControlador ordenesController;
    @FXML private ReportesControlador reportesController;

    static final int INVENTARIO = 0, LECTURAS = 1, PLANES = 2, ALERTAS = 3, PERFILES = 4, ORDENES = 5;

    void configurar(OpcionesMaquinaria op) {
        lblEmpresa.setText(op.razonSocial() == null || op.razonSocial().isBlank() ? ""
                : "Empresa: " + op.razonSocial());
        inventarioController.configurar(op);
        serviciosController.configurar(op);
        // Guardar lecturas cambia la «Última lectura» del inventario; un equipo nuevo o dado de baja cambia la
        // flota que se lee: cada pestaña se refresca al entrar.
        lecturasController.configurar(op, inventarioController::refrescar);
        planesController.configurar(op, () -> { });
        perfilesController.configurar(op, () -> { });
        // Una orden registra su lectura en Lecturas y su servicio cambia el semáforo de Planes y Alertas (cada
        // pestaña se refresca al entrar).
        ordenesController.configurar(op, inventarioController::refrescar);
        reportesController.configurar(op);
        // Desde Alertas se abre el plan en su pestaña.
        alertasController.configurar(op, (idMaquinaria, idPlan) -> {
            pestanas.getSelectionModel().select(PLANES);
            planesController.mostrarPlan(idMaquinaria, idPlan);
        });
        pestanas.getSelectionModel().selectedIndexProperty().addListener((o, a, i) -> {
            switch (i.intValue()) {
                case INVENTARIO -> inventarioController.refrescar();
                case LECTURAS -> lecturasController.refrescar();
                case PLANES -> planesController.refrescar();
                case ALERTAS -> alertasController.refrescar();
                case PERFILES -> perfilesController.refrescar();
                case ORDENES -> ordenesController.refrescar();
                default -> { }
            }
        });
    }

    /** Lleva a la pestaña Órdenes con la orden indicada abierta. */
    void irAOrden(int idMaquinaria, int idOrden) {
        pestanas.getSelectionModel().select(ORDENES);
        ordenesController.mostrarOrden(idMaquinaria, idOrden);
    }

    /** Al cerrar: si hay captura sin guardar, se confirma. */
    void antesDeCerrar(Runnable cerrar) {
        String que = inventarioController.sucio() ? "Los datos del equipo"
                : lecturasController.sucio() ? "Las lecturas capturadas"
                : planesController.sucio() ? "El plan capturado"
                : perfilesController.sucio() ? "Los datos del perfil"
                : ordenesController.sucio() ? "La orden de servicio"
                : serviciosController.sucio() ? "Los datos del servicio" : null;
        if (que == null) {
            cerrar.run();
            return;
        }
        DialogosFX.confirmar(pestanas, "Cambios sin guardar", que + " no se han guardado. ¿Cerrar de todos modos?",
                "Cerrar sin guardar", true, cerrar);
    }
}
