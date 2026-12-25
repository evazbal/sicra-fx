package mx.sicra.fx.almacen;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuItem;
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
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.core.almacen.Inventario;
import mx.sicra.core.almacen.SalidasServicio;
import mx.sicra.core.almacen.SalidasServicio.Captura;
import mx.sicra.core.almacen.SalidasServicio.Linea;
import mx.sicra.core.almacen.SalidasServicio.LoteDestino;
import mx.sicra.core.almacen.SalidasServicio.Opcion;
import mx.sicra.core.almacen.SalidasServicio.OrdenDelLote;
import mx.sicra.core.almacen.SalidasServicio.Renglon;
import mx.sicra.core.almacen.SalidasServicio.Salida;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Salidas»: lo que sale del almacén elegido arriba a un lote (predio → ciclo → lote). Lista a la izquierda y
 * ficha a la derecha. Las reglas (todo o nada, existencia del almacén, destino válido, sobrantes ligados) son del
 * núcleo {@link SalidasServicio}.
 */
final class SalidasPanel implements AlmacenPantalla.PanelAlmacen {

    /**
     * Un insumo en la ficha: la cantidad capturada, la guardada (0 = renglón nuevo), la existencia actual del almacén y
     * lo que ya regresó como sobrante de esta salida.
     */
    static final class FilaInsumo {
        final int idInsumo;
        final String insumo, categoria;
        final double guardada, sobrante;
        double existencia;
        final ObjectProperty<Number> cantidad = new SimpleObjectProperty<>(this, "cantidad");

        FilaInsumo(int idInsumo, String insumo, String categoria, double guardada, double sobrante, double existencia) {
            this.idInsumo = idInsumo;
            this.insumo = insumo;
            this.categoria = categoria;
            this.guardada = guardada;
            this.sobrante = sobrante;
            this.existencia = existencia;
            cantidad.set(guardada > 0 ? guardada : null);
        }

        double valor() {
            return cantidad.get() == null ? 0 : cantidad.get().doubleValue();
        }

        /** Lo más que puede llevar: lo guardado más lo que hay en el almacén. */
        double maximo() {
            return guardada + existencia;
        }
    }

    private final AlmacenPantalla p;
    private final SplitPane vista = new SplitPane();
    private FichaAlmacen almacen;
    private boolean cargado;

    // ---- lista
    private final TablaFX<Salida> lista = new TablaFX<>();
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
    private final ComboBox<Opcion> cmbPredio = new ComboBox<>();
    private final ComboBox<Opcion> cmbCiclo = new ComboBox<>();
    private final ComboBox<LoteDestino> cmbLote = new ComboBox<>();
    private final Label lblCultivo = new Label();
    private final DatePicker dpFecha = new DatePicker(LocalDate.now());
    private final TextField txtOrden = new TextField();
    private final Button btnOrden = new Button("Elegir…");
    private final TextField txtObs = new TextField();
    private final TablaFX<FilaInsumo> insumos = new TablaFX<>();
    private final ObservableList<FilaInsumo> filas = insumos.getDatos();
    private final Label lblInsumos = new Label();
    private final Button btnAgregar = new Button("Agregar insumos…");
    private final Button btnQuitar = new Button("Quitar");
    private final Button btnNueva = new Button("Nueva salida");
    private final Button btnGuardar = new Button("Guardar");
    private final Button btnCancelar = new Button("Cancelar salida");
    private final Button btnImprimir = new Button("Imprimir");
    private final Button btnSobrante = new Button("Registrar sobrante…");

    /** Lo que muestra la ficha: null = salida nueva. */
    private Salida enFicha;
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private final BooleanProperty conSobrantes = new SimpleBooleanProperty();
    private boolean llenando;
    private boolean regresando;
    private boolean prediosCargados;

    SalidasPanel(AlmacenPantalla p) {
        this.p = p;
        construir();
    }

    @Override
    public Node vista() {
        return vista;
    }

    @Override
    public void alMostrar() {
        if (!prediosCargados) {
            cargarPredios();
        }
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
        lista.setMensajeVacio(a == null ? "Elija el almacén arriba." : "Cargando las salidas…");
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
        vista.setDividerPositions(0.48);
        p.fijarAlmacenMientras(sucio);
    }

    private Node construirLista() {
        txtBuscar.setPromptText("Buscar por folio, lote, predio u orden técnica");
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

        lista.columnaId("Folio", Salida::id);
        TableColumn<Salida, String> f = lista.columnaTexto("Fecha", e -> AjustesPanel.FECHA.format(e.fecha()));
        f.setComparator((x, y) -> LocalDate.parse(x, AjustesPanel.FECHA).compareTo(LocalDate.parse(y, AjustesPanel.FECHA)));
        f.setPrefWidth(92);
        lista.columnaTexto("Lote", Salida::lote).setPrefWidth(110);
        lista.columnaTexto("Predio", Salida::predio).setPrefWidth(110);
        lista.columnaTexto("Ciclo", Salida::ciclo).setPrefWidth(80);
        lista.columnaTexto("Orden técnica", Salida::ordenTecnica).setPrefWidth(100);
        lista.columnaEntero("Insumos", Salida::insumos).setPrefWidth(70);
        TableColumn<Salida, String> est = lista.columnaTexto("Estado", e -> e.activa() ? "Activa" : "Cancelada");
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
        lista.filtrarCon(txtBuscar.textProperty(),
                e -> e.id() + " " + e.lote() + " " + e.predio() + " " + e.ordenTecnica());
        lista.setFilaAtenuada(e -> !e.activa());
        lista.setMensajeVacio("Elija el almacén arriba.");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = lista.filasVisibles().get();
            return n + (n == 1 ? " salida" : " salidas");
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

        cmbPredio.setPromptText("Predio");
        cmbCiclo.setPromptText("Ciclo");
        cmbLote.setPromptText("Lote");
        cmbPredio.setPrefWidth(190);
        cmbPredio.setMaxWidth(Double.MAX_VALUE);
        cmbCiclo.setPrefWidth(130);
        cmbLote.setPrefWidth(170);
        HBox.setHgrow(cmbPredio, Priority.ALWAYS);
        cmbLote.setCellFactory(c -> new ListCell<>() {
            @Override
            protected void updateItem(LoteDestino l, boolean vacio) {
                super.updateItem(l, vacio);
                if (vacio || l == null) {
                    setText(null);
                    setDisable(false);
                    return;
                }
                setText(l.nombre() + (l.cultivo().isBlank() ? "" : "  ·  " + l.cultivo())
                        + (l.melgas() == 0 ? "  (sin melgas)" : l.activo() ? "" : "  (inactivo)"));
                setDisable(l.melgas() == 0);
            }
        });
        lblCultivo.getStyleClass().addAll("pildora-mtto", "sin-datos");
        lblCultivo.setMinWidth(Region.USE_PREF_SIZE);
        lblCultivo.visibleProperty().bind(lblCultivo.textProperty().isNotEmpty());
        lblCultivo.managedProperty().bind(lblCultivo.visibleProperty());
        HBox destino = new HBox(6, cmbPredio, cmbCiclo, cmbLote, lblCultivo);
        destino.setAlignment(Pos.CENTER_LEFT);

        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        txtOrden.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= SalidasServicio.MAX_ORDEN_TECNICA ? c : null));
        txtOrden.setPromptText("Folio de la orden técnica (p. ej. OT-151)");
        HBox.setHgrow(txtOrden, Priority.ALWAYS);
        HBox orden = new HBox(6, txtOrden, btnOrden);
        txtObs.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= SalidasServicio.MAX_OBSERVACIONES ? c : null));
        txtObs.setPromptText("Opcional");
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, AlmacenPantalla.etiqueta("Destino"), destino);
        g.addRow(1, AlmacenPantalla.etiqueta("Fecha"), dpFecha);
        g.addRow(2, AlmacenPantalla.etiqueta("Orden técnica"), orden);
        g.addRow(3, AlmacenPantalla.etiqueta("Observaciones"), txtObs);
        GridPane.setHgrow(destino, Priority.ALWAYS);
        GridPane.setHgrow(orden, Priority.ALWAYS);
        GridPane.setHgrow(txtObs, Priority.ALWAYS);

        insumos.columnaId("Folio", x -> x.idInsumo);
        insumos.columnaTexto("Insumo", x -> x.insumo).setPrefWidth(200);
        insumos.columnaTexto("Categoría", x -> x.categoria).setPrefWidth(110);
        var cant = insumos.columnaEditableDecimalOpcional("Cantidad", x -> x.cantidad, 2);
        cant.validar((x, v) -> {
            if (v == null) {
                return null;
            }
            double d = v.doubleValue();
            if (d <= 0) {
                return "La cantidad debe ser mayor que cero.";
            }
            if (d > x.maximo() + Inventario.TOLERANCIA) {
                return "No alcanza: en el almacén hay " + AjustesPanel.formato(x.existencia)
                        + (x.guardada > 0 ? " además de las " + AjustesPanel.formato(x.guardada) + " ya guardadas" : "")
                        + ".";
            }
            if (d + Inventario.TOLERANCIA < x.sobrante) {
                return "Ya regresaron " + AjustesPanel.formato(x.sobrante) + " como sobrante de esta salida.";
            }
            return null;
        });
        cant.editableSi(x -> editable());
        cant.columna().setPrefWidth(105);
        TableColumn<FilaInsumo, String> exis = insumos.columnaTexto("Existencia", x -> AjustesPanel.formato(x.existencia));
        exis.setPrefWidth(95);
        exis.getStyleClass().add("alinear-derecha");
        TableColumn<FilaInsumo, String> antes = insumos.columnaTexto("Guardada", x -> x.guardada > 0
                ? AjustesPanel.formato(x.guardada) : "nuevo");
        antes.setPrefWidth(90);
        antes.getStyleClass().add("alinear-derecha");
        antes.visibleProperty().bind(Bindings.createBooleanBinding(() -> enFicha != null, sucio));
        TableColumn<FilaInsumo, String> sob = insumos.columnaTexto("Sobrante", x -> x.sobrante > 0
                ? AjustesPanel.formato(x.sobrante) : "");
        sob.setPrefWidth(90);
        sob.getStyleClass().add("alinear-derecha");
        sob.visibleProperty().bind(conSobrantes);
        insumos.setMensajeVacio("Agregue los insumos que salen.");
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
        btnSobrante.setGraphic(new FontIcon("mdi2a-arrow-u-left-top"));
        btnSobrante.setVisible(p.tienePestana(OpcionesAlmacen.Pestana.SOBRANTES));
        btnSobrante.managedProperty().bind(btnSobrante.visibleProperty());
        btnSobrante.setTooltip(new javafx.scene.control.Tooltip("Registrar lo que sobró en campo de esta salida"));
        HBox botones = new HBox(8, btnCancelar, btnSobrante, btnImprimir, esp3, btnGuardar);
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
        txtOrden.textProperty().addListener((o, a, b) -> marcar.run());
        txtObs.textProperty().addListener((o, a, b) -> marcar.run());
        dpFecha.valueProperty().addListener((o, a, b) -> marcar.run());
        cmbPredio.valueProperty().addListener((o, a, b) -> {
            if (!llenando) {
                alCambiarPredio(b);
                marcar.run();
            }
        });
        cmbCiclo.valueProperty().addListener((o, a, b) -> {
            if (!llenando) {
                alCambiarCiclo(b);
                marcar.run();
            }
        });
        cmbLote.valueProperty().addListener((o, a, b) -> {
            lblCultivo.setText(b == null ? "" : b.cultivo());
            if (!llenando) {
                marcar.run();
            }
        });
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

        btnOrden.setOnAction(e -> elegirOrden());
        btnAgregar.setOnAction(e -> agregar());
        btnQuitar.setOnAction(e -> quitar());
        btnNueva.setOnAction(e -> pedirDescartar(this::nueva, null));
        btnGuardar.setOnAction(e -> guardar());
        btnCancelar.setOnAction(e -> cancelar());
        btnSobrante.setOnAction(e -> {
            Salida x = enFicha;
            if (x != null) {
                p.registrarSobrante(x.id());
            }
        });
        btnImprimir.setOnAction(e -> {
            Salida x = enFicha;
            if (x != null) {
                p.enSwing(w -> p.opciones().anfitrion().imprimirSalida(w, x.id()));
            }
        });
        nueva();
        return ficha;
    }

    // =================================================================================== estado

    /** La ficha admite cambios: salida nueva o activa. */
    private boolean editable() {
        return !p.ocupado.get() && almacen != null && (enFicha == null || enFicha.activa());
    }

    private void actualizar() {
        boolean ed = editable();
        boolean ocupado = p.ocupado.get();
        boolean destinoFijo = enFicha != null && enFicha.sobrantes() > 0;
        cmbPredio.setDisable(!ed || destinoFijo);
        cmbCiclo.setDisable(!ed || destinoFijo || cmbPredio.getValue() == null);
        cmbLote.setDisable(!ed || destinoFijo || cmbCiclo.getValue() == null);
        btnOrden.setDisable(!ed || cmbLote.getValue() == null);
        dpFecha.setDisable(!ed);
        txtOrden.setEditable(ed);
        txtObs.setEditable(ed);
        btnAgregar.setDisable(!ed);
        btnQuitar.setDisable(!ed || insumos.getSelectionModel().getSelectedItems().isEmpty());
        btnGuardar.setDisable(!ed || !sucio.get() || filas.isEmpty());
        btnGuardar.setText(enFicha == null ? "Guardar salida" : "Guardar cambios");
        btnCancelar.setDisable(ocupado || enFicha == null || !enFicha.activa() || sucio.get());
        btnSobrante.setDisable(ocupado || enFicha == null || !enFicha.activa() || sucio.get());
        btnImprimir.setDisable(ocupado || enFicha == null || sucio.get());
        btnNueva.setDisable(ocupado || almacen == null);
        int n = 0;
        for (FilaInsumo x : filas) {
            if (x.valor() > 0) {
                n++;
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
        lblFicha.setText("Nueva salida");
        lblEstado.setText(almacen == null ? "Elija el almacén arriba."
                : "Sale de «" + almacen.nombre() + "». Elija el destino (predio, ciclo y lote), la orden técnica y "
                + "los insumos.");
        cmbPredio.setValue(null);
        cmbCiclo.getItems().clear();
        cmbLote.getItems().clear();
        lblCultivo.setText("");
        dpFecha.setValue(LocalDate.now());
        txtOrden.setText("");
        txtObs.setText("");
        filas.clear();
        conSobrantes.set(false);
        llenando = false;
        sucio.set(false);
        actualizar();
    }

    private void alElegir(Salida antes, Salida e) {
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
        DialogosFX.confirmar(vista, "Cambios sin guardar", "La salida en pantalla tiene cambios que no se han "
                + "guardado. ¿Descartarlos?", "Descartar", true, seguir, regresar);
    }

    /** Lo que trae {@link #mostrar}: el detalle, la existencia actual y los combos del destino. */
    private record Carga(List<Linea> lineas, Map<Integer, Double> existencias, List<Opcion> ciclos,
            List<LoteDestino> lotes) {
    }

    private void mostrar(Salida e) {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        p.ejecutar(() -> {
            List<Linea> l = p.salidas.detalle(e.id());
            List<Integer> ids = new ArrayList<>();
            l.forEach(x -> ids.add(x.idInsumo()));
            return new Carga(l, p.salidas.existencias(a.id(), ids), p.salidas.ciclos(e.idPredio()),
                    p.salidas.lotes(e.idPredio(), e.idCiclo()));
        }, k -> {
            llenando = true;
            enFicha = e;
            lblFicha.setText("Salida " + e.id());
            String reg = e.registrada() == null ? "" : AjustesPanel.FECHA_HORA.format(e.registrada());
            lblEstado.setText(!e.activa()
                    ? "Cancelada el " + (e.fechaCancelado() == null ? "" : AjustesPanel.FECHA.format(e.fechaCancelado()))
                    + ". Solo consulta."
                    : e.sobrantes() > 0
                    ? "Registrada " + reg + ". Tiene " + (e.sobrantes() == 1 ? "un sobrante" : e.sobrantes()
                    + " sobrantes") + ": el destino queda fijo y no se cancela mientras el sobrante esté activo."
                    : "Registrada " + reg + ". Puede corregirla: lo que suba sale del almacén y lo que baje regresa.");
            seleccionarEn(cmbPredio, e.idPredio(), new Opcion(e.idPredio(), e.predio()));
            cmbCiclo.getItems().setAll(k.ciclos());
            seleccionarEn(cmbCiclo, e.idCiclo(), new Opcion(e.idCiclo(), e.ciclo()));
            cmbLote.getItems().setAll(k.lotes());
            LoteDestino lote = k.lotes().stream().filter(x -> x.id() == e.idLote()).findFirst()
                    .orElse(new LoteDestino(e.idLote(), e.lote(), "", 1, true));
            if (!cmbLote.getItems().contains(lote)) {
                cmbLote.getItems().add(lote);
            }
            cmbLote.setValue(lote);
            dpFecha.setValue(e.fecha());
            txtOrden.setText(e.ordenTecnica());
            txtObs.setText(e.observaciones());
            List<FilaInsumo> l = new ArrayList<>();
            boolean haySob = false;
            for (Linea x : k.lineas()) {
                l.add(new FilaInsumo(x.idInsumo(), x.insumo(), x.categoria(), x.cantidad(), x.sobrante(),
                        k.existencias().getOrDefault(x.idInsumo(), 0.0)));
                haySob |= x.sobrante() > 0;
            }
            conSobrantes.set(haySob);
            filas.setAll(l);
            llenando = false;
            sucio.set(false);
            actualizar();
        }, "leer la salida");
    }

    private static void seleccionarEn(ComboBox<Opcion> cmb, int id, Opcion siFalta) {
        Opcion o = cmb.getItems().stream().filter(x -> x.id() == id).findFirst().orElse(null);
        if (o == null) {
            o = siFalta;
            cmb.getItems().add(o);
        }
        cmb.setValue(o);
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
        p.ejecutar(() -> p.salidas.listar(p.opciones().idEmpresa(), a.id(), desde, hasta, can), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            int mantener = seleccionar > 0 ? seleccionar : folioPendiente > 0 ? folioPendiente
                    : enFicha != null ? enFicha.id() : 0;
            regresando = true;
            lista.setDatos(l);
            lista.setMensajeVacio("Sin salidas en el periodo.");
            regresando = false;
            if (mantener > 0) {
                Salida e = l.stream().filter(x -> x.id() == mantener).findFirst().orElse(null);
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
        }, "leer las salidas");
    }

    // =================================================================================== destino

    private void cargarPredios() {
        prediosCargados = true;
        p.ejecutar(() -> p.salidas.predios(p.opciones().idEmpresa()), l -> {
            boolean antes = llenando;
            llenando = true;
            Opcion actual = cmbPredio.getValue();
            cmbPredio.getItems().setAll(l);
            if (actual != null) {
                seleccionarEn(cmbPredio, actual.id(), actual);
            }
            llenando = antes;
            actualizar();
        }, "leer los predios");
    }

    private void alCambiarPredio(Opcion predio) {
        cmbCiclo.getItems().clear();
        cmbLote.getItems().clear();
        if (predio == null) {
            return;
        }
        p.ejecutar(() -> p.salidas.ciclos(predio.id()), l -> {
            if (cmbPredio.getValue() == null || cmbPredio.getValue().id() != predio.id()) {
                return;
            }
            cmbCiclo.getItems().setAll(l);
            if (l.size() == 1) {
                cmbCiclo.setValue(l.get(0));
            } else if (l.isEmpty()) {
                DialogosFX.avisar(vista, "Sin lotes", "El predio «" + predio.nombre() + "» no tiene lotes.");
            }
            actualizar();
        }, "leer los ciclos");
    }

    private void alCambiarCiclo(Opcion ciclo) {
        cmbLote.getItems().clear();
        Opcion predio = cmbPredio.getValue();
        if (ciclo == null || predio == null) {
            return;
        }
        p.ejecutar(() -> p.salidas.lotes(predio.id(), ciclo.id()), l -> {
            if (cmbCiclo.getValue() == null || cmbCiclo.getValue().id() != ciclo.id()) {
                return;
            }
            cmbLote.getItems().setAll(l);
            List<LoteDestino> conMelgas = l.stream().filter(x -> x.melgas() > 0).toList();
            if (conMelgas.size() == 1) {
                cmbLote.setValue(conMelgas.get(0));
            } else if (!l.isEmpty() && conMelgas.isEmpty()) {
                DialogosFX.avisar(vista, "Lotes sin melgas", "Los lotes de este predio y ciclo no tienen melgas. "
                        + "Si requiere asignarles insumos, cree la melga M-00 para gastos distribuibles.");
            }
            actualizar();
        }, "leer los lotes");
    }

    private void elegirOrden() {
        LoteDestino lote = cmbLote.getValue();
        if (lote == null) {
            return;
        }
        p.ejecutar(() -> p.salidas.ordenesDelLote(lote.id()), l -> {
            if (l.isEmpty()) {
                DialogosFX.informar(vista, "Sin órdenes técnicas", "El lote «" + lote.nombre() + "» no tiene órdenes "
                        + "técnicas registradas. Escriba la referencia a mano.");
                return;
            }
            ContextMenu menu = new ContextMenu();
            for (OrdenDelLote o : l.subList(0, Math.min(l.size(), 20))) {
                String t = o.clave() + "  ·  " + (o.fecha() == null ? "sin fecha" : AjustesPanel.FECHA.format(o.fecha()))
                        + (o.aplicacion().isBlank() ? "" : "  ·  " + o.aplicacion());
                MenuItem mi = new MenuItem(t);
                mi.setOnAction(ev -> txtOrden.setText(o.clave()));
                menu.getItems().add(mi);
            }
            menu.show(btnOrden, Side.BOTTOM, 0, 0);
        }, "leer las órdenes técnicas");
    }

    // =================================================================================== insumos

    private void agregar() {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        Set<Integer> ya = new HashSet<>();
        filas.forEach(x -> ya.add(x.idInsumo));
        var op = new OpcionesSelectorInsumos(List.of(), p.opciones().idEmpresa(), a.id(), true, true, true, true,
                false, ya, "SalidaAlmacen", p.opciones().idUsuario());
        p.enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos a la salida", op);
            Platform.runLater(() -> r.ifPresent(this::anadir));
        });
    }

    private void anadir(List<InsumoElegible> elegidos) {
        Set<Integer> ya = new HashSet<>();
        filas.forEach(x -> ya.add(x.idInsumo));
        List<FilaInsumo> nuevas = new ArrayList<>();
        for (InsumoElegible e : elegidos) {
            if (ya.add(e.id())) {
                nuevas.add(new FilaInsumo(e.id(), e.nombre(), e.categoria(), 0, 0, e.existencia()));
            }
        }
        filas.addAll(nuevas);
        if (!nuevas.isEmpty()) {
            insumos.getSelectionModel().clearSelection();
            insumos.getSelectionModel().select(nuevas.get(0));
            insumos.scrollTo(nuevas.get(0));
        }
    }

    private void quitar() {
        List<FilaInsumo> sel = new ArrayList<>(insumos.getSelectionModel().getSelectedItems());
        List<String> conSob = new ArrayList<>();
        for (FilaInsumo x : sel) {
            if (x.sobrante > 0) {
                conSob.add(x.insumo);
            }
        }
        if (!conSob.isEmpty()) {
            DialogosFX.avisar(vista, "No se puede quitar", "Ya regresó sobrante de esta salida de: "
                    + String.join(", ", conSob) + ". Si el sobrante estaba mal, corríjalo primero.");
            return;
        }
        filas.removeAll(sel);
    }

    // =================================================================================== acciones

    private Captura captura() {
        List<Renglon> r = new ArrayList<>();
        for (FilaInsumo x : filas) {
            r.add(new Renglon(x.idInsumo, x.valor()));
        }
        Opcion pr = cmbPredio.getValue(), ci = cmbCiclo.getValue();
        LoteDestino lo = cmbLote.getValue();
        return new Captura(pr == null ? 0 : pr.id(), ci == null ? 0 : ci.id(), lo == null ? 0 : lo.id(),
                dpFecha.getValue(), txtOrden.getText(), txtObs.getText(), r);
    }

    private void guardar() {
        if (!insumos.confirmarEdicion() || almacen == null) {
            return;
        }
        Captura k = captura();
        try {
            SalidasServicio.validar(k);
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(vista, "Revise la salida", e.getMessage());
            return;
        }
        List<String> noAlcanza = new ArrayList<>();
        for (FilaInsumo x : filas) {
            if (x.valor() > x.maximo() + Inventario.TOLERANCIA) {
                noAlcanza.add("• " + x.insumo + ": pide " + AjustesPanel.formato(x.valor()) + ", puede llevar hasta "
                        + AjustesPanel.formato(x.maximo()));
            }
        }
        if (!noAlcanza.isEmpty()) {
            DialogosFX.avisar(vista, "No alcanza la existencia", "Ajuste las cantidades marcadas:\n\n"
                    + String.join("\n", noAlcanza));
            return;
        }
        Salida e = enFicha;
        FichaAlmacen a = almacen;
        if (e == null) {
            p.ejecutar(() -> p.salidas.guardar(p.opciones().idEmpresa(), a.id(), k), id -> {
                sucio.set(false);
                DialogosFX.notificar(vista, "Salida " + id + " registrada.");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar la salida");
        } else {
            int idSalida = e.id();
            p.ejecutar(() -> p.salidas.modificar(p.opciones().idEmpresa(), idSalida, k), c -> {
                sucio.set(false);
                if (!c.hubo()) {
                    DialogosFX.notificar(vista, "No había cambios que guardar.");
                    recargar(idSalida);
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
                DialogosFX.notificar(vista, "Salida " + idSalida + ": " + String.join(", ", partes) + ".");
                recargar(idSalida);
                imprimirTrasGuardar(idSalida);
            }, "guardar los cambios");
        }
    }

    /** Como la pantalla anterior: al guardar se abre el formato de la salida. */
    private void imprimirTrasGuardar(int id) {
        if (p.opciones().anfitrion() != null) {
            p.enSwing(w -> p.opciones().anfitrion().imprimirSalida(w, id));
        }
    }

    private void cancelar() {
        Salida e = enFicha;
        if (e == null || !e.activa()) {
            return;
        }
        DialogosFX.confirmar(vista, "Cancelar salida " + e.id(), "Se cancela la salida completa al lote «" + e.lote()
                + "» (" + e.ordenTecnica() + ") y regresa al almacén lo que sacó. El registro se conserva como "
                + "cancelado.", "Cancelar salida", true, () -> p.ejecutar(() -> {
                    p.salidas.cancelar(e.id());
                    return e.id();
                }, id -> {
                    DialogosFX.notificar(vista, "Salida " + id + " cancelada.");
                    // sigue en pantalla, atenuada y en solo consulta (la lista pasa a mostrar las canceladas)
                    if (chkCanceladas.isSelected()) {
                        recargar(id);
                    } else {
                        chkCanceladas.setSelected(true);
                    }
                }, "cancelar la salida"));
    }
}
