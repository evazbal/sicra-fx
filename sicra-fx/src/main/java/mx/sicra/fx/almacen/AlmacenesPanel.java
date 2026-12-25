package mx.sicra.fx.almacen;

import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.almacen.AlmacenesServicio;
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Almacenes»: el catálogo de la empresa con su ficha. Reglas del núcleo: nombre único y no desactivar un
 * almacén con existencia.
 */
final class AlmacenesPanel implements AlmacenPantalla.PanelAlmacen {

    private final AlmacenPantalla p;
    private final BorderPane vista = new BorderPane();
    private final TextField txtBuscar = new TextField();
    private final TablaFX<FichaAlmacen> tabla = new TablaFX<>();
    private final Label lblConteo = new Label();
    private final Label lblFicha = new Label();
    private final TextField txtNombre = new TextField();
    private final TextField txtUbicacion = new TextField();
    private final CheckBox chkActivo = new CheckBox("Activo (se puede elegir para mover mercancía)");
    private final Label lblExistencia = new Label();
    private final Button btnNuevo = new Button("Nuevo almacén");
    private final Button btnGuardar = new Button("Guardar");
    private final Button btnActivar = new Button();
    private final BooleanProperty editando = new SimpleBooleanProperty();
    /** 0 = alta. */
    private int idEnFicha;
    private boolean cargado;

    AlmacenesPanel(AlmacenPantalla p) {
        this.p = p;
        construir();
    }

    @Override
    public Node vista() {
        return vista;
    }

    @Override
    public void alMostrar() {
        if (!cargado) {
            cargado = true;
            recargar(0);
        }
    }

    private void construir() {
        vista.setPadding(new Insets(12, 2, 2, 2));
        // ---- lista
        txtBuscar.setPromptText("Buscar por folio, nombre o ubicación");
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);
        lblConteo.getStyleClass().add("text-muted");
        HBox barra = new HBox(10, txtBuscar, lblConteo);
        barra.setAlignment(Pos.CENTER_LEFT);

        tabla.columnaId("Folio", FichaAlmacen::id);
        tabla.columnaTexto("Nombre", FichaAlmacen::nombre).setPrefWidth(220);
        tabla.columnaTexto("Ubicación", FichaAlmacen::ubicacion).setPrefWidth(240);
        tabla.columnaEntero("Insumos con existencia", FichaAlmacen::insumosConExistencia).setPrefWidth(160);
        TableColumn<FichaAlmacen, String> est = tabla.columnaTexto("Estado", a -> a.activo() ? "Activo" : "Inactivo");
        est.setPrefWidth(100);
        est.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.getStyleClass().add("pildora-mtto");
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                if (vacio || s == null) {
                    setGraphic(null);
                    return;
                }
                lbl.setText(s);
                lbl.getStyleClass().removeAll("verde", "sin-datos");
                lbl.getStyleClass().add("Activo".equals(s) ? "verde" : "sin-datos");
                setGraphic(lbl);
            }
        });
        tabla.filtrarCon(txtBuscar.textProperty(), a -> a.id() + " " + a.nombre() + " " + a.ubicacion());
        tabla.setFilaAtenuada(a -> !a.activo());
        tabla.setMensajeVacio("Cargando los almacenes…");
        tabla.seleccionado().addListener((o, a, b) -> {
            if (b != null) {
                mostrarFicha(b);
            }
        });
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " almacén" : " almacenes");
        }, tabla.filasVisibles()));
        VBox izquierda = new VBox(8, barra, tabla);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        vista.setCenter(izquierda);

        // ---- ficha
        lblFicha.getStyleClass().add("title-4");
        txtNombre.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= AlmacenesServicio.MAX_NOMBRE ? c : null));
        txtUbicacion.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= AlmacenesServicio.MAX_UBICACION ? c : null));
        txtNombre.setPromptText("Obligatorio, único en la empresa");
        txtUbicacion.setPromptText("Opcional");
        lblExistencia.getStyleClass().add("text-muted");
        lblExistencia.setWrapText(true);
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(10);
        g.addRow(0, AlmacenPantalla.etiqueta("Nombre"), txtNombre);
        g.addRow(1, AlmacenPantalla.etiqueta("Ubicación"), txtUbicacion);
        g.add(chkActivo, 1, 2);
        GridPane.setHgrow(txtNombre, Priority.ALWAYS);
        GridPane.setHgrow(txtUbicacion, Priority.ALWAYS);

        btnNuevo.setGraphic(new FontIcon("mdi2p-plus"));
        btnGuardar.setGraphic(new FontIcon("mdi2c-content-save-outline"));
        btnGuardar.getStyleClass().add("accent");
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox botones = new HBox(8, btnActivar, esp, btnGuardar);
        botones.setAlignment(Pos.CENTER_LEFT);
        Region esp2 = new Region();
        HBox.setHgrow(esp2, Priority.ALWAYS);
        HBox cabeza = new HBox(8, lblFicha, esp2, btnNuevo);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        VBox ficha = new VBox(12, cabeza, g, lblExistencia, botones);
        ficha.setPadding(new Insets(0, 0, 0, 16));
        ficha.setPrefWidth(400);
        ficha.setMinWidth(360);
        vista.setRight(ficha);

        btnNuevo.setOnAction(e -> nuevo());
        btnGuardar.setOnAction(e -> guardar());
        btnActivar.setOnAction(e -> cambiarActivo());
        btnNuevo.disableProperty().bind(p.ocupado);
        btnGuardar.disableProperty().bind(p.ocupado.or(txtNombre.textProperty().isEmpty()));
        btnActivar.disableProperty().bind(p.ocupado.or(editando.not()));
        btnActivar.visibleProperty().bind(editando);
        txtNombre.setOnAction(e -> guardar());
        txtUbicacion.setOnAction(e -> guardar());
        nuevo();
    }

    private void recargar(int seleccionar) {
        p.ejecutar(() -> p.almacenes.listar(p.opciones().idEmpresa()), l -> {
            tabla.setDatos(l);
            tabla.setMensajeVacio("La empresa no tiene almacenes. Dé de alta el primero con «Nuevo almacén».");
            if (seleccionar > 0 && tabla.seleccionar(a -> a.id() == seleccionar)) {
                return;
            }
            if (seleccionar == 0 && idEnFicha > 0) {
                tabla.seleccionar(a -> a.id() == idEnFicha);
            }
        }, "leer los almacenes");
    }

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        idEnFicha = 0;
        editando.set(false);
        lblFicha.setText("Nuevo almacén");
        txtNombre.setText("");
        txtUbicacion.setText("");
        chkActivo.setSelected(true);
        chkActivo.setDisable(true);
        lblExistencia.setText("Escriba el nombre y guarde. Un almacén nuevo nace activo y sin existencia.");
        txtNombre.requestFocus();
    }

    private void mostrarFicha(FichaAlmacen a) {
        idEnFicha = a.id();
        editando.set(true);
        lblFicha.setText("Almacén " + a.id());
        txtNombre.setText(a.nombre());
        txtUbicacion.setText(a.ubicacion());
        chkActivo.setSelected(a.activo());
        chkActivo.setDisable(false);
        int n = a.insumosConExistencia();
        lblExistencia.setText(n == 0 ? "Sin existencia: se puede desactivar."
                : n + (n == 1 ? " insumo tiene" : " insumos tienen") + " existencia aquí: para desactivarlo, primero "
                + "tráspaselos a otro almacén o ajústelos a cero.");
        btnActivar.setText(a.activo() ? "Desactivar" : "Activar");
        btnActivar.setGraphic(new FontIcon(a.activo() ? "mdi2c-cancel" : "mdi2c-check-circle-outline"));
    }

    private void guardar() {
        if (p.ocupado.get() || txtNombre.getText().isBlank()) {
            return;
        }
        int id = idEnFicha;
        String n = txtNombre.getText(), u = txtUbicacion.getText();
        boolean activo = chkActivo.isSelected();
        p.ejecutar(() -> p.almacenes.guardar(p.opciones().idEmpresa(), id, n, u, activo), nuevoId -> {
            DialogosFX.notificar(vista, id == 0 ? "Almacén registrado." : "Almacén actualizado.");
            idEnFicha = nuevoId;
            recargar(nuevoId);
            p.recargarAlmacenes();
        }, "guardar el almacén");
    }

    private void cambiarActivo() {
        FichaAlmacen a = tabla.seleccionado().get();
        if (a == null) {
            return;
        }
        boolean activar = !a.activo();
        Runnable hacer = () -> p.ejecutar(() -> {
            p.almacenes.cambiarActivo(p.opciones().idEmpresa(), a.id(), activar);
            return a.id();
        }, id -> {
            DialogosFX.notificar(vista, activar ? "Almacén activado." : "Almacén desactivado.");
            recargar(id);
            p.recargarAlmacenes();
        }, activar ? "activar el almacén" : "desactivar el almacén");
        if (activar) {
            hacer.run();
        } else {
            DialogosFX.confirmar(vista, "Desactivar almacén", "«" + a.nombre() + "» dejará de aparecer para "
                    + "registrar entradas, salidas, traspasos y ajustes. Su historial se conserva.", "Desactivar",
                    true, hacer);
        }
    }
}
