package mx.sicra.fx.almacen;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.almacen.EntradasServicio;
import mx.sicra.core.almacen.EntradasServicio.Captura;
import mx.sicra.core.almacen.EntradasServicio.Entrada;
import mx.sicra.core.almacen.EntradasServicio.Linea;
import mx.sicra.core.almacen.EntradasServicio.Renglon;
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.proveedores.SelectorProveedorFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Entradas»: compras que entran al almacén elegido arriba. Lista a la izquierda y ficha a la derecha. Las
 * reglas (todo o nada, modificar contra lo guardado, negar lo ya consumido, fecha no futura) son del núcleo
 * {@link EntradasServicio}.
 */
final class EntradasPanel implements AlmacenPantalla.PanelAlmacen {

    /** Un insumo en la ficha: la cantidad capturada y la que tiene guardada (0 = renglón nuevo). */
    static final class FilaInsumo {
        final int idInsumo;
        final String insumo, fabricante, categoria;
        final double guardada;
        final ObjectProperty<Number> cantidad = new SimpleObjectProperty<>(this, "cantidad");

        FilaInsumo(int idInsumo, String insumo, String fabricante, String categoria, double guardada) {
            this.idInsumo = idInsumo;
            this.insumo = insumo;
            this.fabricante = fabricante;
            this.categoria = categoria;
            this.guardada = guardada;
            cantidad.set(guardada > 0 ? guardada : null);
        }

        double valor() {
            return cantidad.get() == null ? 0 : cantidad.get().doubleValue();
        }
    }

    private final AlmacenPantalla p;
    private final SplitPane vista = new SplitPane();
    private FichaAlmacen almacen;
    private boolean cargado;

    // ---- lista
    private final TablaFX<Entrada> lista = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final DatePicker dpDesde = new DatePicker(LocalDate.now().minusMonths(6));
    private final DatePicker dpHasta = new DatePicker(LocalDate.now());
    private final CheckBox chkCanceladas = new CheckBox("Ver canceladas");
    /** Documento a mostrar en cuanto llegue la lista (doble clic en el kardex de Existencias). */
    private int folioPendiente;
    private final Label lblConteo = new Label();
    private final Button btnInventario = new Button("Inventario del almacén");

    // ---- ficha
    private final Label lblFicha = new Label();
    private final Label lblEstado = new Label();
    private final TextField txtProveedor = new TextField();
    private final Button btnProveedor = new Button("Elegir…");
    private final DatePicker dpFecha = new DatePicker(LocalDate.now());
    private final TextField txtDocumento = new TextField();
    private final TextField txtObs = new TextField();
    private final TablaFX<FilaInsumo> insumos = new TablaFX<>();
    private final ObservableList<FilaInsumo> filas = insumos.getDatos();
    private final Label lblInsumos = new Label();
    private final Button btnAgregar = new Button("Agregar insumos…");
    private final Button btnQuitar = new Button("Quitar");
    private final Button btnNueva = new Button("Nueva entrada");
    private final Button btnGuardar = new Button("Guardar");
    private final Button btnCancelar = new Button("Cancelar entrada");
    private final Button btnImprimir = new Button("Imprimir");
    private final Button btnDevolver = new Button("Devolver al proveedor…");

    /** Lo que muestra la ficha: null = entrada nueva. */
    private Entrada enFicha;
    private int idProveedor;
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private boolean llenando;
    private boolean regresando;

    EntradasPanel(AlmacenPantalla p) {
        this.p = p;
        construir();
    }

    @Override
    public Node vista() {
        return vista;
    }

    @Override
    public void alMostrar() {
        if (!cargado && almacen != null) {
            cargado = true;
            recargar(0);
        }
    }

    @Override
    public void alCambiarAlmacen(FichaAlmacen a) {
        almacen = a;
        nueva();
        lista.setDatos(List.of());
        lista.setMensajeVacio(a == null ? "Elija el almacén arriba." : "Cargando las entradas…");
        cargado = false;
        if (a != null && vista.getScene() != null) {
            cargado = true;
            recargar(0);
        }
    }

    // =================================================================================== armado

    private void construir() {
        vista.setPadding(new Insets(10, 2, 2, 2));
        vista.getItems().addAll(construirLista(), construirFicha());
        vista.setDividerPositions(0.46);
        p.fijarAlmacenMientras(sucio);
    }

    private Node construirLista() {
        txtBuscar.setPromptText("Buscar por folio, proveedor o documento");
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);
        FormatosFX.hastaHoy(dpDesde);
        FormatosFX.hastaHoy(dpHasta);
        dpDesde.setPrefWidth(130);
        dpHasta.setPrefWidth(130);
        dpDesde.setPromptText("Sin límite");
        dpHasta.setPromptText("Sin límite");
        Button btnTodo = new Button("Todo");
        btnTodo.setOnAction(e -> {
            dpDesde.setValue(null);
            dpHasta.setValue(null);
        });
        HBox periodo = new HBox(8, AlmacenPantalla.etiqueta("Desde"), dpDesde, AlmacenPantalla.etiqueta("Hasta"),
                dpHasta, btnTodo, chkCanceladas);
        periodo.setAlignment(Pos.CENTER_LEFT);
        lblConteo.getStyleClass().add("text-muted");
        HBox busca = new HBox(8, txtBuscar, lblConteo);
        busca.setAlignment(Pos.CENTER_LEFT);

        lista.columnaId("Folio", Entrada::id);
        TableColumn<Entrada, String> f = lista.columnaTexto("Fecha", e -> AjustesPanel.FECHA.format(e.fecha()));
        f.setComparator((x, y) -> LocalDate.parse(x, AjustesPanel.FECHA).compareTo(LocalDate.parse(y, AjustesPanel.FECHA)));
        f.setPrefWidth(92);
        lista.columnaTexto("Proveedor", Entrada::proveedor).setPrefWidth(200);
        lista.columnaTexto("Documento", Entrada::documento).setPrefWidth(100);
        lista.columnaEntero("Insumos", Entrada::insumos).setPrefWidth(70);
        TableColumn<Entrada, String> est = lista.columnaTexto("Estado", e -> e.activa() ? "Activa" : "Cancelada");
        est.setPrefWidth(95);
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
                lbl.getStyleClass().removeAll("verde", "rojo");
                lbl.getStyleClass().add("Activa".equals(s) ? "verde" : "rojo");
                setGraphic(lbl);
            }
        });
        est.visibleProperty().bind(chkCanceladas.selectedProperty());
        lista.filtrarCon(txtBuscar.textProperty(), e -> e.id() + " " + e.proveedor() + " " + e.documento());
        lista.setFilaAtenuada(e -> !e.activa());
        lista.setMensajeVacio("Elija el almacén arriba.");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = lista.filasVisibles().get();
            return n + (n == 1 ? " entrada" : " entradas");
        }, lista.filasVisibles()));
        lista.seleccionado().addListener((o, a, b) -> alElegir(a, b));

        btnInventario.setGraphic(new FontIcon("mdi2f-file-document-outline"));
        btnInventario.setVisible(p.opciones().anfitrion() != null);
        btnInventario.managedProperty().bind(btnInventario.visibleProperty());
        btnInventario.setOnAction(e -> {
            FichaAlmacen a = almacen;
            if (a != null) {
                p.enSwing(w -> p.opciones().anfitrion().reporteInventario(w, a.id(), a.nombre()));
            }
        });
        HBox pie = new HBox(btnInventario);
        dpDesde.valueProperty().addListener((o, a, b) -> recargar(0));
        dpHasta.valueProperty().addListener((o, a, b) -> recargar(0));
        chkCanceladas.selectedProperty().addListener((o, a, b) -> recargar(0));

        VBox caja = new VBox(8, periodo, busca, lista, pie);
        VBox.setVgrow(lista, Priority.ALWAYS);
        caja.setPadding(new Insets(0, 10, 0, 0));
        return caja;
    }

    private Node construirFicha() {
        lblFicha.getStyleClass().add("title-4");
        lblEstado.getStyleClass().add("text-muted");
        lblEstado.setWrapText(true);
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        btnNueva.setGraphic(new FontIcon("mdi2p-plus"));
        HBox cabeza = new HBox(8, lblFicha, esp, btnNueva);
        cabeza.setAlignment(Pos.CENTER_LEFT);

        txtProveedor.setEditable(false);
        txtProveedor.setFocusTraversable(false);
        txtProveedor.setPromptText("Elija el proveedor");
        HBox.setHgrow(txtProveedor, Priority.ALWAYS);
        HBox prov = new HBox(6, txtProveedor, btnProveedor);
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        txtDocumento.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= EntradasServicio.MAX_DOCUMENTO ? c : null));
        txtDocumento.setPromptText("Factura, remisión, nota… (S/N si no tiene)");
        txtObs.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= EntradasServicio.MAX_OBSERVACIONES ? c : null));
        txtObs.setPromptText("Opcional");
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, AlmacenPantalla.etiqueta("Proveedor"), prov);
        g.addRow(1, AlmacenPantalla.etiqueta("Fecha"), dpFecha);
        g.addRow(2, AlmacenPantalla.etiqueta("Documento"), txtDocumento);
        g.addRow(3, AlmacenPantalla.etiqueta("Observaciones"), txtObs);
        GridPane.setHgrow(prov, Priority.ALWAYS);
        GridPane.setHgrow(txtDocumento, Priority.ALWAYS);
        GridPane.setHgrow(txtObs, Priority.ALWAYS);

        insumos.columnaId("Folio", x -> x.idInsumo);
        insumos.columnaTexto("Insumo", x -> x.insumo).setPrefWidth(220);
        insumos.columnaTexto("Categoría", x -> x.categoria).setPrefWidth(130);
        var cant = insumos.columnaEditableDecimalOpcional("Cantidad", x -> x.cantidad, 2);
        cant.validar((x, v) -> v != null && v.doubleValue() <= 0 ? "La cantidad debe ser mayor que cero." : null);
        cant.editableSi(x -> editable());
        cant.columna().setPrefWidth(110);
        TableColumn<FilaInsumo, String> antes = insumos.columnaTexto("Guardada", x -> x.guardada > 0
                ? AjustesPanel.formato(x.guardada) : "nuevo");
        antes.setPrefWidth(95);
        antes.getStyleClass().add("alinear-derecha");
        antes.visibleProperty().bind(Bindings.createBooleanBinding(() -> enFicha != null, sucio));
        insumos.setMensajeVacio("Agregue los insumos que entran.");
        insumos.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        lblInsumos.getStyleClass().add("text-muted");
        btnAgregar.setGraphic(new FontIcon("mdi2p-package-variant-plus"));
        btnQuitar.setGraphic(new FontIcon("mdi2d-delete-outline"));
        Region esp2 = new Region();
        HBox.setHgrow(esp2, Priority.ALWAYS);
        HBox barraIns = new HBox(8, AlmacenPantalla.etiqueta("Insumos"), lblInsumos, esp2, btnAgregar, btnQuitar);
        barraIns.setAlignment(Pos.CENTER_LEFT);

        btnGuardar.setGraphic(new FontIcon("mdi2c-content-save-outline"));
        btnGuardar.getStyleClass().add("accent");
        btnCancelar.setGraphic(new FontIcon("mdi2c-cancel"));
        btnCancelar.getStyleClass().add("danger");
        btnImprimir.setGraphic(new FontIcon("mdi2p-printer-outline"));
        btnImprimir.setVisible(p.opciones().anfitrion() != null);
        btnImprimir.managedProperty().bind(btnImprimir.visibleProperty());
        Region esp3 = new Region();
        HBox.setHgrow(esp3, Priority.ALWAYS);
        btnDevolver.setGraphic(new FontIcon("mdi2k-keyboard-return"));
        btnDevolver.setVisible(p.tienePestana(OpcionesAlmacen.Pestana.DEVOLUCIONES));
        btnDevolver.managedProperty().bind(btnDevolver.visibleProperty());
        btnDevolver.setTooltip(new javafx.scene.control.Tooltip("Registrar una devolución de esta entrada al proveedor"));
        HBox botones = new HBox(8, btnCancelar, btnDevolver, btnImprimir, esp3, btnGuardar);
        botones.setAlignment(Pos.CENTER_LEFT);

        VBox ficha = new VBox(10, cabeza, lblEstado, g, barraIns, insumos, botones);
        VBox.setVgrow(insumos, Priority.ALWAYS);
        ficha.setPadding(new Insets(0, 0, 0, 10));

        // ---- cambios = sucio
        Runnable marcar = () -> {
            if (!llenando) {
                sucio.set(true);
            }
            actualizar();
        };
        txtDocumento.textProperty().addListener((o, a, b) -> marcar.run());
        txtObs.textProperty().addListener((o, a, b) -> marcar.run());
        dpFecha.valueProperty().addListener((o, a, b) -> marcar.run());
        javafx.beans.value.ChangeListener<Number> alCapturar = (o, a, b) -> marcar.run();
        filas.addListener((ListChangeListener<FilaInsumo>) c -> {
            while (c.next()) {
                c.getRemoved().forEach(x -> x.cantidad.removeListener(alCapturar));
                c.getAddedSubList().forEach(x -> x.cantidad.addListener(alCapturar));
            }
            marcar.run();
        });
        insumos.getSelectionModel().getSelectedItems().addListener((ListChangeListener<FilaInsumo>) c -> actualizar());
        p.ocupado.addListener((o, a, b) -> actualizar());

        btnProveedor.setOnAction(e -> elegirProveedor());
        btnAgregar.setOnAction(e -> agregar());
        btnQuitar.setOnAction(e -> filas.removeAll(new ArrayList<>(insumos.getSelectionModel().getSelectedItems())));
        btnNueva.setOnAction(e -> pedirDescartar(this::nueva, null));
        btnGuardar.setOnAction(e -> guardar());
        btnCancelar.setOnAction(e -> cancelar());
        btnDevolver.setOnAction(e -> {
            Entrada x = enFicha;
            if (x != null) {
                p.devolverEntrada(x.id());
            }
        });
        btnImprimir.setOnAction(e -> {
            Entrada x = enFicha;
            if (x != null) {
                p.enSwing(w -> p.opciones().anfitrion().imprimirEntrada(w, x.id()));
            }
        });
        nueva();
        return ficha;
    }

    // =================================================================================== estado

    /** La ficha admite cambios: entrada nueva o activa. */
    private boolean editable() {
        return !p.ocupado.get() && almacen != null && (enFicha == null || enFicha.activa());
    }

    private void actualizar() {
        boolean ed = editable();
        boolean ocupado = p.ocupado.get();
        btnProveedor.setDisable(!ed);
        dpFecha.setDisable(!ed);
        txtDocumento.setEditable(ed);
        txtObs.setEditable(ed);
        btnAgregar.setDisable(!ed);
        btnQuitar.setDisable(!ed || insumos.getSelectionModel().getSelectedItems().isEmpty());
        btnGuardar.setDisable(!ed || !sucio.get() || filas.isEmpty());
        btnGuardar.setText(enFicha == null ? "Guardar entrada" : "Guardar cambios");
        btnCancelar.setDisable(ocupado || enFicha == null || !enFicha.activa() || sucio.get());
        btnImprimir.setDisable(ocupado || enFicha == null || sucio.get());
        btnDevolver.setDisable(ocupado || enFicha == null || !enFicha.activa() || sucio.get());
        btnNueva.setDisable(ocupado || almacen == null);
        double total = 0;
        int n = 0;
        for (FilaInsumo x : filas) {
            if (x.valor() > 0) {
                n++;
                total += x.valor();
            }
        }
        lblInsumos.setText(filas.isEmpty() ? "" : filas.size() + (filas.size() == 1 ? " insumo" : " insumos")
                + (n < filas.size() ? " · " + (filas.size() - n) + " sin cantidad" : ""));
        insumos.refresh();
    }

    private void nueva() {
        llenando = true;
        enFicha = null;
        lista.getSelectionModel().clearSelection();
        lblFicha.setText("Nueva entrada");
        lblEstado.setText(almacen == null ? "Elija el almacén arriba."
                : "Entra a «" + almacen.nombre() + "». Elija el proveedor, capture el documento y los insumos.");
        idProveedor = 0;
        txtProveedor.setText("");
        dpFecha.setValue(LocalDate.now());
        txtDocumento.setText("");
        txtObs.setText("");
        filas.clear();
        llenando = false;
        sucio.set(false);
        actualizar();
    }

    private void alElegir(Entrada antes, Entrada e) {
        if (regresando || e == null) {
            return;
        }
        if (sucio.get() && (enFicha == null || enFicha.id() != e.id())) {
            pedirDescartar(() -> mostrar(e), () -> {
                regresando = true;
                if (antes == null || !lista.seleccionar(x -> x.id() == antes.id())) {
                    lista.getSelectionModel().clearSelection();
                }
                regresando = false;
            });
            return;
        }
        mostrar(e);
    }

    private void pedirDescartar(Runnable seguir, Runnable regresar) {
        if (!sucio.get()) {
            seguir.run();
            return;
        }
        DialogosFX.confirmar(vista, "Cambios sin guardar", "La entrada en pantalla tiene cambios que no se han "
                + "guardado. ¿Descartarlos?", "Descartar", true, seguir, regresar);
    }

    private void mostrar(Entrada e) {
        p.ejecutar(() -> p.entradas.detalle(e.id()), lineas -> {
            llenando = true;
            enFicha = e;
            lblFicha.setText("Entrada " + e.id());
            lblEstado.setText(e.activa()
                    ? "Registrada " + (e.registrada() == null ? "" : AjustesPanel.FECHA_HORA.format(e.registrada()))
                    + ". Puede corregirla: lo que suba entra al almacén y lo que baje sale, si todavía está."
                    : "Cancelada el " + (e.fechaCancelado() == null ? "" : AjustesPanel.FECHA.format(e.fechaCancelado()))
                    + ". Solo consulta.");
            idProveedor = e.idProveedor();
            txtProveedor.setText(e.proveedor());
            dpFecha.setValue(e.fecha());
            txtDocumento.setText(e.documento());
            txtObs.setText(e.observaciones());
            List<FilaInsumo> l = new ArrayList<>();
            for (Linea x : lineas) {
                l.add(new FilaInsumo(x.idInsumo(), x.insumo(), x.fabricante(), x.categoria(), x.cantidad()));
            }
            filas.setAll(l);
            llenando = false;
            sucio.set(false);
            actualizar();
        }, "leer la entrada");
    }

    /**
     * Muestra ese documento del almacén de arriba (doble clic en el kardex de Existencias): amplía el periodo y enciende
     * «Ver cancelad…» si hace falta.
     */
    void irA(int folio, LocalDate fecha, boolean activo) {
        pedirDescartar(() -> {
            folioPendiente = folio;
            if (dpDesde.getValue() != null && fecha.isBefore(dpDesde.getValue())) {
                dpDesde.setValue(fecha);
            }
            if (dpHasta.getValue() != null && fecha.isAfter(dpHasta.getValue())) {
                dpHasta.setValue(fecha);
            }
            if (!activo && !chkCanceladas.isSelected()) {
                chkCanceladas.setSelected(true);
            }
            recargar(folio);
        }, null);
    }

    private void recargar(int seleccionar) {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        LocalDate desde = dpDesde.getValue(), hasta = dpHasta.getValue();
        boolean can = chkCanceladas.isSelected();
        p.ejecutar(() -> p.entradas.listar(p.opciones().idEmpresa(), a.id(), desde, hasta, can), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            int mantener = seleccionar > 0 ? seleccionar : folioPendiente > 0 ? folioPendiente
                    : enFicha != null ? enFicha.id() : 0;
            regresando = true;
            lista.setDatos(l);
            lista.setMensajeVacio("Sin entradas en el periodo.");
            regresando = false;
            if (mantener > 0) {
                Entrada e = l.stream().filter(x -> x.id() == mantener).findFirst().orElse(null);
                if (e != null) {
                    if (mantener == folioPendiente) {
                        folioPendiente = 0;
                    }
                    regresando = true;
                    lista.seleccionar(x -> x.id() == mantener);
                    regresando = false;
                    if (!sucio.get()) {
                        mostrar(e);
                    }
                }
            }
        }, "leer las entradas");
    }

    // =================================================================================== acciones

    private void elegirProveedor() {
        int actual = idProveedor;
        p.enSwing(w -> {
            var r = SelectorProveedorFX.seleccionar(w, TemaFX.tema(), actual);
            Platform.runLater(() -> r.ifPresent(f -> {
                if (f.id() != idProveedor) {
                    idProveedor = f.id();
                    txtProveedor.setText(f.razonSocial());
                    sucio.set(true);
                    actualizar();
                }
            }));
        });
    }

    private void agregar() {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        Set<Integer> ya = new HashSet<>();
        filas.forEach(x -> ya.add(x.idInsumo));
        var op = new OpcionesSelectorInsumos(List.of(), p.opciones().idEmpresa(), a.id(), true, false, false, true,
                false, ya, "EntradaAlmacen", p.opciones().idUsuario());
        p.enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos a la entrada", op);
            Platform.runLater(() -> r.ifPresent(this::anadir));
        });
    }

    private void anadir(List<InsumoElegible> elegidos) {
        Set<Integer> ya = new HashSet<>();
        filas.forEach(x -> ya.add(x.idInsumo));
        List<FilaInsumo> nuevas = new ArrayList<>();
        for (InsumoElegible e : elegidos) {
            if (ya.add(e.id())) {
                nuevas.add(new FilaInsumo(e.id(), e.nombre(), e.marca(), e.categoria(), 0));
            }
        }
        filas.addAll(nuevas);
        if (!nuevas.isEmpty()) {
            insumos.getSelectionModel().clearSelection();
            insumos.getSelectionModel().select(nuevas.get(0));
            insumos.scrollTo(nuevas.get(0));
        }
    }

    private Captura captura() {
        List<Renglon> r = new ArrayList<>();
        for (FilaInsumo x : filas) {
            r.add(new Renglon(x.idInsumo, x.valor()));
        }
        return new Captura(idProveedor, dpFecha.getValue(), txtDocumento.getText(), txtObs.getText(), r);
    }

    private void guardar() {
        if (!insumos.confirmarEdicion() || almacen == null) {
            return;
        }
        Captura k = captura();
        try {
            EntradasServicio.validar(k);
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(vista, "Revise la entrada", e.getMessage());
            return;
        }
        Entrada e = enFicha;
        int idEntrada = e == null ? 0 : e.id();
        FichaAlmacen a = almacen;
        p.ejecutar(() -> p.entradas.documentoRepetido(p.opciones().idEmpresa(), k.idProveedor(), k.documento(),
                idEntrada), otra -> {
                    if (otra.isPresent()) {
                        DialogosFX.confirmar(vista, "Documento repetido", "El documento «" + k.documento().trim()
                                + "» de este proveedor ya está en la entrada " + otra.get() + ". Si es la misma factura "
                                + "sería una doble captura.\n\n¿Es otra factura y quiere guardar de todos modos?",
                                "Guardar de todos modos", false, () -> escribir(a, idEntrada, k));
                    } else {
                        escribir(a, idEntrada, k);
                    }
                }, "revisar el documento");
    }

    private void escribir(FichaAlmacen a, int idEntrada, Captura k) {
        if (idEntrada == 0) {
            p.ejecutar(() -> p.entradas.guardar(p.opciones().idEmpresa(), a.id(), k), id -> {
                sucio.set(false);
                DialogosFX.notificar(vista, "Entrada " + id + " registrada.");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar la entrada");
        } else {
            p.ejecutar(() -> p.entradas.modificar(idEntrada, k), c -> {
                sucio.set(false);
                if (!c.hubo()) {
                    DialogosFX.notificar(vista, "No había cambios que guardar.");
                    recargar(idEntrada);
                    return;
                }
                List<String> partes = new ArrayList<>();
                if (c.agregados() > 0) {
                    partes.add(c.agregados() + (c.agregados() == 1 ? " insumo agregado" : " insumos agregados"));
                }
                if (c.modificados() > 0) {
                    partes.add(c.modificados() + (c.modificados() == 1 ? " cantidad cambiada" : " cantidades cambiadas"));
                }
                if (c.quitados() > 0) {
                    partes.add(c.quitados() + (c.quitados() == 1 ? " insumo quitado" : " insumos quitados"));
                }
                if (c.datos()) {
                    partes.add("datos actualizados");
                }
                DialogosFX.notificar(vista, "Entrada " + idEntrada + ": " + String.join(", ", partes) + ".");
                recargar(idEntrada);
                imprimirTrasGuardar(idEntrada);
            }, "guardar los cambios");
        }
    }

    /** Como la pantalla anterior: al guardar se abre el formato de la entrada. */
    private void imprimirTrasGuardar(int id) {
        if (p.opciones().anfitrion() != null) {
            p.enSwing(w -> p.opciones().anfitrion().imprimirEntrada(w, id));
        }
    }

    private void cancelar() {
        Entrada e = enFicha;
        if (e == null || !e.activa()) {
            return;
        }
        DialogosFX.confirmar(vista, "Cancelar entrada " + e.id(), "Se cancela la entrada completa de «"
                + e.proveedor() + "» (" + e.documento() + ") y sale del almacén lo que metió. El registro se conserva "
                + "como cancelado.", "Cancelar entrada", true, () -> p.ejecutar(() -> {
                    p.entradas.cancelar(e.id());
                    return e.id();
                }, id -> {
                    DialogosFX.notificar(vista, "Entrada " + id + " cancelada.");
                    // sigue en pantalla, atenuada y en solo consulta (la lista pasa a mostrar las canceladas)
                    if (chkCanceladas.isSelected()) {
                        recargar(id);
                    } else {
                        chkCanceladas.setSelected(true);
                    }
                }, "cancelar la entrada"));
    }
}
