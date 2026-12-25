package mx.sicra.fx.almacen;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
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
import mx.sicra.core.almacen.DevolucionesServicio;
import mx.sicra.core.almacen.DevolucionesServicio.Captura;
import mx.sicra.core.almacen.DevolucionesServicio.Devolucion;
import mx.sicra.core.almacen.DevolucionesServicio.EntradaDevolvible;
import mx.sicra.core.almacen.DevolucionesServicio.InsumoEntrada;
import mx.sicra.core.almacen.DevolucionesServicio.Linea;
import mx.sicra.core.almacen.DevolucionesServicio.Renglon;
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.core.almacen.Inventario;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.proveedores.SelectorProveedorFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Devoluciones»: mercancía que regresa al proveedor. Siempre de UNA entrada (compra) de ese proveedor que
 * llegó al almacén de arriba: la ficha muestra todos los insumos de la entrada y se captura lo que se devuelve. Las
 * reglas (topes por lo recibido menos lo devuelto y por la existencia; todo o nada) son del núcleo
 * {@link DevolucionesServicio}.
 */
final class DevolucionesPanel implements AlmacenPantalla.PanelAlmacen {

    /** Un insumo de la entrada en la ficha. */
    static final class FilaInsumo {
        final int idInsumo;
        final String insumo, categoria;
        final double recibido, devueltoOtras, existencia, guardada;
        final boolean enEntrada;
        final ObjectProperty<Number> cantidad = new SimpleObjectProperty<>(this, "cantidad");

        FilaInsumo(int idInsumo, String insumo, String categoria, double recibido, double devueltoOtras,
                double existencia, double guardada, boolean enEntrada) {
            this.idInsumo = idInsumo;
            this.insumo = insumo;
            this.categoria = categoria;
            this.recibido = recibido;
            this.devueltoOtras = devueltoOtras;
            this.existencia = existencia;
            this.guardada = guardada;
            this.enEntrada = enEntrada;
            cantidad.set(guardada > 0 ? guardada : null);
        }

        double valor() {
            return cantidad.get() == null ? 0 : cantidad.get().doubleValue();
        }

        double pendiente() {
            return Math.max(0, recibido - devueltoOtras);
        }

        /** Qué impide la cantidad capturada; null = se puede. */
        String problema(double v) {
            if (v <= 0) {
                return null;
            }
            if (!enEntrada) {
                return "No viene en la entrada elegida: deje la cantidad vacía.";
            }
            if (v > pendiente() + Inventario.TOLERANCIA) {
                return "Puede devolver hasta " + AjustesPanel.formato(pendiente()) + " (se recibieron "
                        + AjustesPanel.formato(recibido)
                        + (devueltoOtras > 0 ? " y ya se devolvieron " + AjustesPanel.formato(devueltoOtras) : "")
                        + ").";
            }
            if (v - guardada > existencia + Inventario.TOLERANCIA) {
                return "No alcanza: en el almacén hay " + AjustesPanel.formato(existencia)
                        + (guardada > 0 ? " además de las " + AjustesPanel.formato(guardada) + " ya devueltas" : "")
                        + ".";
            }
            return null;
        }
    }

    private final AlmacenPantalla p;
    private final SplitPane vista = new SplitPane();
    private FichaAlmacen almacen;
    private boolean cargado;

    // ---- lista
    private final TablaFX<Devolucion> lista = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final DatePicker dpDesde = new DatePicker(LocalDate.now().minusMonths(6));
    private final DatePicker dpHasta = new DatePicker(LocalDate.now());
    private final CheckBox chkCanceladas = new CheckBox("Ver canceladas");
    private final Label lblConteo = new Label();

    // ---- ficha
    private final Label lblFicha = new Label();
    private final Label lblEstado = new Label();
    private final TextField txtProveedor = new TextField();
    private final Button btnProveedor = new Button("Elegir…");
    private final ComboBox<EntradaDevolvible> cmbEntrada = new ComboBox<>();
    private final DatePicker dpFecha = new DatePicker(LocalDate.now());
    private final TextField txtReferencia = new TextField();
    private final TextField txtObs = new TextField();
    private final TablaFX<FilaInsumo> insumos = new TablaFX<>();
    private final ObservableList<FilaInsumo> filas = insumos.getDatos();
    private final Label lblInsumos = new Label();
    private final Button btnNueva = new Button("Nueva devolución");
    private final Button btnGuardar = new Button("Guardar");
    private final Button btnCancelar = new Button("Cancelar devolución");
    private final Button btnImprimir = new Button("Imprimir");

    /** Lo que muestra la ficha: null = devolución nueva. */
    private Devolucion enFicha;
    private int idProveedor;
    /** Líneas guardadas de la devolución en ficha (idInsumo → cantidad). */
    private Map<Integer, Linea> guardadas = Map.of();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private boolean llenando;
    private boolean regresando;
    /** Folio a seleccionar en la próxima carga de la lista («Ir a corregir»). */
    private int folioPendiente;

    DevolucionesPanel(AlmacenPantalla p) {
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
        lista.setMensajeVacio(a == null ? "Elija el almacén arriba." : "Cargando las devoluciones…");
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
        vista.setDividerPositions(0.47);
        p.fijarAlmacenMientras(sucio);
    }

    private Node construirLista() {
        txtBuscar.setPromptText("Buscar por folio, proveedor, entrada o referencia");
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

        lista.columnaId("Folio", Devolucion::id);
        TableColumn<Devolucion, String> f = lista.columnaTexto("Fecha", e -> AjustesPanel.FECHA.format(e.fecha()));
        f.setComparator((x, y) -> LocalDate.parse(x, AjustesPanel.FECHA).compareTo(LocalDate.parse(y, AjustesPanel.FECHA)));
        f.setPrefWidth(92);
        lista.columnaTexto("Proveedor", Devolucion::proveedor).setPrefWidth(170);
        TableColumn<Devolucion, String> ent = lista.columnaTexto("Entrada",
                e -> e.idEntrada() > 0 ? "E-" + e.idEntrada() : "Sin entrada");
        ent.setPrefWidth(110);
        ent.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.setMinWidth(Region.USE_PREF_SIZE);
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
                lbl.getStyleClass().setAll("label");
                if (s.startsWith("Sin")) {
                    lbl.getStyleClass().addAll("pildora-mtto", "amarillo");
                }
                setGraphic(lbl);
            }
        });
        lista.columnaTexto("Referencia", Devolucion::referencia).setPrefWidth(110);
        lista.columnaEntero("Insumos", Devolucion::insumos).setPrefWidth(78);
        TableColumn<Devolucion, String> est = lista.columnaTexto("Estado", e -> e.activa() ? "Activa" : "Cancelada");
        est.setPrefWidth(105);
        est.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.setMinWidth(Region.USE_PREF_SIZE);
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
        lista.filtrarCon(txtBuscar.textProperty(), e -> e.id() + " " + e.proveedor() + " E-" + e.idEntrada() + " "
                + e.documentoEntrada() + " " + e.referencia());
        lista.setFilaAtenuada(e -> !e.activa());
        lista.setMensajeVacio("Elija el almacén arriba.");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = lista.filasVisibles().get();
            return n + (n == 1 ? " devolución" : " devoluciones");
        }, lista.filasVisibles()));
        lista.seleccionado().addListener((o, a, b) -> alElegir(a, b));
        dpDesde.valueProperty().addListener((o, a, b) -> recargar(0));
        dpHasta.valueProperty().addListener((o, a, b) -> recargar(0));
        chkCanceladas.selectedProperty().addListener((o, a, b) -> recargar(0));

        VBox caja = new VBox(8, periodo, busca, lista);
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
        cmbEntrada.setPromptText("Entrada (compra) de la que se devuelve");
        cmbEntrada.setMaxWidth(Double.MAX_VALUE);
        cmbEntrada.setCellFactory(l -> new CeldaEntrada());
        cmbEntrada.setButtonCell(new CeldaEntrada());
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        txtReferencia.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= DevolucionesServicio.MAX_REFERENCIA ? c : null));
        txtReferencia.setPromptText("Opcional (nota de crédito, folio del proveedor…)");
        txtObs.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= DevolucionesServicio.MAX_OBSERVACIONES ? c : null));
        txtObs.setPromptText("Opcional (motivo: caducidad, defecto, error de compra…)");
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, AlmacenPantalla.etiqueta("Proveedor"), prov);
        g.addRow(1, AlmacenPantalla.etiqueta("Entrada"), cmbEntrada);
        g.addRow(2, AlmacenPantalla.etiqueta("Fecha"), dpFecha);
        g.addRow(3, AlmacenPantalla.etiqueta("Referencia"), txtReferencia);
        g.addRow(4, AlmacenPantalla.etiqueta("Observaciones"), txtObs);
        GridPane.setHgrow(prov, Priority.ALWAYS);
        GridPane.setHgrow(cmbEntrada, Priority.ALWAYS);
        GridPane.setHgrow(txtReferencia, Priority.ALWAYS);
        GridPane.setHgrow(txtObs, Priority.ALWAYS);

        insumos.columnaId("Folio", x -> x.idInsumo);
        insumos.columnaTexto("Insumo", x -> x.insumo).setPrefWidth(190);
        insumos.columnaTexto("Categoría", x -> x.categoria).setPrefWidth(100);
        var cant = insumos.columnaEditableDecimalOpcional("Devuelve", x -> x.cantidad, 2);
        cant.validar((x, v) -> {
            if (v == null) {
                return null;
            }
            if (v.doubleValue() < 0) {
                return "La cantidad no puede ser negativa.";
            }
            return x.problema(v.doubleValue());
        });
        cant.editableSi(x -> editable() && x.enEntrada);
        cant.columna().setPrefWidth(100);
        TableColumn<FilaInsumo, String> rec = insumos.columnaTexto("Recibido", x -> x.enEntrada
                ? AjustesPanel.formato(x.recibido) : "—");
        rec.setPrefWidth(85);
        rec.getStyleClass().add("alinear-derecha");
        TableColumn<FilaInsumo, String> dev = insumos.columnaTexto("Ya devuelto", x -> AjustesPanel.formato(x.devueltoOtras));
        dev.setPrefWidth(90);
        dev.getStyleClass().add("alinear-derecha");
        TableColumn<FilaInsumo, String> ex = insumos.columnaTexto("Existencia", x -> AjustesPanel.formato(x.existencia));
        ex.setPrefWidth(90);
        ex.getStyleClass().add("alinear-derecha");
        insumos.setMensajeVacio("Elija el proveedor y la entrada: aquí aparecen sus insumos.");
        lblInsumos.getStyleClass().add("text-muted");
        HBox barraIns = new HBox(8, AlmacenPantalla.etiqueta("Insumos de la entrada"), lblInsumos);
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
        HBox botones = new HBox(8, btnCancelar, btnImprimir, esp3, btnGuardar);
        botones.setAlignment(Pos.CENTER_LEFT);

        VBox ficha = new VBox(10, cabeza, lblEstado, g, barraIns, insumos, botones);
        VBox.setVgrow(insumos, Priority.ALWAYS);
        ficha.setPadding(new Insets(0, 0, 0, 10));

        Runnable marcar = () -> {
            if (!llenando) {
                sucio.set(true);
            }
            actualizar();
        };
        txtReferencia.textProperty().addListener((o, a, b) -> marcar.run());
        txtObs.textProperty().addListener((o, a, b) -> marcar.run());
        dpFecha.valueProperty().addListener((o, a, b) -> marcar.run());
        javafx.beans.value.ChangeListener<Number> alCapturar = (o, a, b) -> marcar.run();
        filas.addListener((ListChangeListener<FilaInsumo>) c -> {
            while (c.next()) {
                c.getRemoved().forEach(x -> x.cantidad.removeListener(alCapturar));
                c.getAddedSubList().forEach(x -> x.cantidad.addListener(alCapturar));
            }
            actualizar();
        });
        cmbEntrada.valueProperty().addListener((o, a, b) -> {
            if (!llenando && b != null && (a == null || a.id() != b.id())) {
                sucio.set(true);
                cargarInsumosDe(b, null);
            }
            actualizar();
        });
        p.ocupado.addListener((o, a, b) -> actualizar());

        btnProveedor.setOnAction(e -> elegirProveedor());
        btnNueva.setOnAction(e -> pedirDescartar(this::nueva, null));
        btnGuardar.setOnAction(e -> guardar());
        btnCancelar.setOnAction(e -> cancelar());
        btnImprimir.setOnAction(e -> {
            Devolucion x = enFicha;
            if (x != null) {
                p.enSwing(w -> p.opciones().anfitrion().imprimirDevolucion(w, x.id()));
            }
        });
        nueva();
        return ficha;
    }

    private static final class CeldaEntrada extends ListCell<EntradaDevolvible> {
        @Override
        protected void updateItem(EntradaDevolvible e, boolean vacio) {
            super.updateItem(e, vacio);
            setText(vacio || e == null ? null : "E-" + e.id() + " · " + AjustesPanel.FECHA.format(e.fecha())
                    + (e.documento().isBlank() ? "" : " · doc. " + e.documento()) + " · " + e.insumos()
                    + (e.insumos() == 1 ? " insumo" : " insumos"));
        }
    }

    // =================================================================================== estado

    private boolean editable() {
        return !p.ocupado.get() && almacen != null && (enFicha == null || enFicha.activa());
    }

    private void actualizar() {
        boolean ed = editable();
        boolean ocupado = p.ocupado.get();
        boolean legado = enFicha != null && enFicha.idEntrada() == 0;
        btnProveedor.setDisable(!ed || enFicha != null);
        cmbEntrada.setDisable(!ed || (enFicha != null && !legado) || cmbEntrada.getItems().isEmpty());
        dpFecha.setDisable(!ed);
        txtReferencia.setEditable(ed);
        txtObs.setEditable(ed);
        int n = 0;
        for (FilaInsumo x : filas) {
            if (x.valor() > 0) {
                n++;
            }
        }
        btnGuardar.setDisable(!ed || !sucio.get() || cmbEntrada.getValue() == null || n == 0);
        btnGuardar.setText(enFicha == null ? "Guardar devolución" : "Guardar cambios");
        btnCancelar.setDisable(ocupado || enFicha == null || !enFicha.activa() || sucio.get());
        btnImprimir.setDisable(ocupado || enFicha == null || sucio.get());
        btnNueva.setDisable(ocupado || almacen == null);
        lblInsumos.setText(filas.isEmpty() ? "" : n + " de " + filas.size() + " con cantidad a devolver");
        insumos.refresh();
    }

    private void nueva() {
        llenando = true;
        enFicha = null;
        guardadas = Map.of();
        idProveedor = 0;
        lista.getSelectionModel().clearSelection();
        lblFicha.setText("Nueva devolución");
        lblEstado.setText(almacen == null ? "Elija el almacén arriba."
                : "Sale de «" + almacen.nombre() + "». Elija proveedor y entrada; capture lo que se devuelve.");
        txtProveedor.setText("");
        cmbEntrada.getItems().clear();
        cmbEntrada.setValue(null);
        dpFecha.setValue(LocalDate.now());
        txtReferencia.setText("");
        txtObs.setText("");
        filas.clear();
        llenando = false;
        sucio.set(false);
        actualizar();
    }

    /** Devolución nueva de esa entrada (botón «Devolver al proveedor…» de Entradas). */
    void devolverDe(int idEntrada) {
        pedirDescartar(() -> {
            nueva();
            p.ejecutar(() -> p.devoluciones.entrada(idEntrada), e -> {
                if (almacen == null || e.idAlmacen() != almacen.id()) {
                    DialogosFX.avisar(vista, "Otro almacén", "La entrada " + idEntrada + " llegó a «" + e.almacen()
                            + "»: elija ese almacén arriba.");
                    return;
                }
                idProveedor = e.idProveedor();
                txtProveedor.setText(e.proveedor());
                cargarEntradas(idEntrada);
            }, "leer la entrada");
        }, null);
    }

    /** Muestra esa devolución («Ir a corregir»): cambia al almacén y al periodo que haga falta. */
    void irA(int idDevolucion) {
        p.ejecutar(() -> p.devoluciones.listar(p.opciones().idEmpresa(), 0, null, null, true).stream()
                .filter(d -> d.id() == idDevolucion).findFirst().orElse(null), d -> {
                    if (d == null) {
                        DialogosFX.avisar(vista, "No está", "La devolución " + idDevolucion + " ya no existe.");
                        return;
                    }
                    folioPendiente = d.id();
                    if (dpDesde.getValue() != null && d.fecha().isBefore(dpDesde.getValue())) {
                        dpDesde.setValue(null);
                    }
                    if (!d.activa() && !chkCanceladas.isSelected()) {
                        chkCanceladas.setSelected(true);
                    }
                    if (almacen == null || almacen.id() != d.idAlmacen()) {
                        if (!p.elegirAlmacen(d.idAlmacen())) {
                            DialogosFX.avisar(vista, "Almacén inactivo", "La devolución " + d.id() + " es del almacén «"
                                    + d.almacen() + "», que está inactivo.");
                        }
                    } else {
                        recargar(d.id());
                    }
                }, "buscar la devolución");
    }

    private void alElegir(Devolucion antes, Devolucion e) {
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
        DialogosFX.confirmar(vista, "Cambios sin guardar", "La devolución en pantalla tiene cambios que no se han "
                + "guardado. ¿Descartarlos?", "Descartar", true, seguir, regresar);
    }

    private record Carga(List<Linea> lineas, List<EntradaDevolvible> entradas, List<InsumoEntrada> deEntrada,
            Map<Integer, Double> existencias) {
    }

    private void mostrar(Devolucion e) {
        p.ejecutar(() -> {
            List<Linea> l = p.devoluciones.detalle(e.id());
            List<EntradaDevolvible> ents = new ArrayList<>();
            List<InsumoEntrada> deEnt = List.of();
            Map<Integer, Double> exist = new HashMap<>();
            if (e.idEntrada() > 0) {
                ents.add(p.devoluciones.entrada(e.idEntrada()));
                deEnt = p.devoluciones.insumosDeEntrada(e.idEntrada(), e.id());
            } else if (e.activa()) {
                ents.addAll(p.devoluciones.entradasDevolvibles(p.opciones().idEmpresa(), e.idAlmacen(), e.idProveedor()));
            }
            if (e.idEntrada() == 0) {
                List<Integer> ids = new ArrayList<>();
                l.forEach(x -> ids.add(x.idInsumo()));
                exist = p.traspasos.existencias(e.idAlmacen(), ids);
            }
            return new Carga(l, ents, deEnt, exist);
        }, k -> {
            llenando = true;
            enFicha = e;
            idProveedor = e.idProveedor();
            Map<Integer, Linea> g = new HashMap<>();
            k.lineas().forEach(x -> g.put(x.idInsumo(), x));
            guardadas = g;
            lblFicha.setText("Devolución " + e.id());
            String reg = e.registrada() == null ? "" : AjustesPanel.FECHA_HORA.format(e.registrada());
            lblEstado.setText(!e.activa()
                    ? "Cancelada el " + (e.fechaCancelado() == null ? "" : AjustesPanel.FECHA.format(e.fechaCancelado()))
                    + ". Solo consulta."
                    : e.idEntrada() == 0
                    ? "Registrada " + reg + " sin entrada (anterior a la regla). Elija la entrada de la que se devolvió "
                    + "y guarde para ligarla."
                    : "Registrada " + reg + ". Puede corregirla: lo que suba sale del almacén; lo que baje regresa al "
                    + "almacén.");
            txtProveedor.setText(e.proveedor());
            cmbEntrada.getItems().setAll(k.entradas());
            cmbEntrada.setValue(e.idEntrada() > 0 && !k.entradas().isEmpty() ? k.entradas().get(0) : null);
            dpFecha.setValue(e.fecha());
            txtReferencia.setText(e.referencia());
            txtObs.setText(e.observaciones());
            if (e.idEntrada() > 0) {
                filas.setAll(filasDe(k.deEntrada(), g));
            } else {
                List<FilaInsumo> l = new ArrayList<>();
                for (Linea x : k.lineas()) {
                    l.add(new FilaInsumo(x.idInsumo(), x.insumo(), x.categoria(), x.cantidad(), 0,
                            k.existencias().getOrDefault(x.idInsumo(), 0.0), x.cantidad(), true));
                }
                filas.setAll(l);
            }
            llenando = false;
            sucio.set(false);
            actualizar();
        }, "leer la devolución");
    }

    /** Filas = todos los insumos de la entrada; los guardados que no vienen en ella, al final (marcados). */
    private List<FilaInsumo> filasDe(List<InsumoEntrada> deEntrada, Map<Integer, Linea> g) {
        List<FilaInsumo> l = new ArrayList<>();
        java.util.Set<Integer> vistos = new java.util.HashSet<>();
        for (InsumoEntrada x : deEntrada) {
            Linea gl = g.get(x.idInsumo());
            l.add(new FilaInsumo(x.idInsumo(), x.insumo(), x.categoria(), x.recibido(), x.devuelto(), x.existencia(),
                    gl == null ? 0 : gl.cantidad(), true));
            vistos.add(x.idInsumo());
        }
        for (Linea gl : g.values()) {
            if (!vistos.contains(gl.idInsumo())) {
                l.add(new FilaInsumo(gl.idInsumo(), gl.insumo(), gl.categoria(), 0, 0, 0, gl.cantidad(), false));
            }
        }
        return l;
    }

    private void recargar(int seleccionar) {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        LocalDate desde = dpDesde.getValue(), hasta = dpHasta.getValue();
        boolean can = chkCanceladas.isSelected();
        p.ejecutar(() -> p.devoluciones.listar(p.opciones().idEmpresa(), a.id(), desde, hasta, can), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            int mantener = seleccionar > 0 ? seleccionar : folioPendiente > 0 ? folioPendiente
                    : enFicha != null ? enFicha.id() : 0;
            regresando = true;
            lista.setDatos(l);
            lista.setMensajeVacio("Sin devoluciones en el periodo.");
            regresando = false;
            if (mantener > 0) {
                Devolucion e = l.stream().filter(x -> x.id() == mantener).findFirst().orElse(null);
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
        }, "leer las devoluciones");
    }

    // =================================================================================== proveedor y entrada

    private void elegirProveedor() {
        int actual = idProveedor;
        p.enSwing(w -> {
            var r = SelectorProveedorFX.seleccionar(w, TemaFX.tema(), actual);
            Platform.runLater(() -> r.ifPresent(f -> {
                if (f.id() != idProveedor) {
                    idProveedor = f.id();
                    txtProveedor.setText(f.razonSocial());
                    sucio.set(true);
                    llenando = true;
                    cmbEntrada.getItems().clear();
                    cmbEntrada.setValue(null);
                    llenando = false;
                    filas.clear();
                    cargarEntradas(0);
                }
            }));
        });
    }

    /** Llena el combo con las entradas devolvibles del proveedor en este almacén; elige {@code elegir} o la única. */
    private void cargarEntradas(int elegir) {
        FichaAlmacen a = almacen;
        int prov = idProveedor;
        if (a == null || prov <= 0) {
            return;
        }
        p.ejecutar(() -> p.devoluciones.entradasDevolvibles(p.opciones().idEmpresa(), a.id(), prov), l -> {
            if (idProveedor != prov) {
                return;
            }
            llenando = true;
            cmbEntrada.getItems().setAll(l);
            cmbEntrada.setValue(null);
            llenando = false;
            if (l.isEmpty()) {
                lblEstado.setText("«" + txtProveedor.getText() + "» no tiene entradas en «" + a.nombre() + "» con algo "
                        + "por devolver.");
                actualizar();
                return;
            }
            EntradaDevolvible sel = l.stream().filter(e -> e.id() == elegir).findFirst()
                    .orElse(l.size() == 1 ? l.get(0) : null);
            if (elegir > 0 && sel == null) {
                DialogosFX.avisar(vista, "Nada por devolver", "De la entrada " + elegir + " ya se devolvió todo lo "
                        + "recibido.");
            }
            if (sel != null) {
                cmbEntrada.setValue(sel); // dispara la carga de sus insumos
            }
            actualizar();
        }, "leer las entradas del proveedor");
    }

    /** Carga los insumos de la entrada; conserva lo capturado de los que siguen ({@code previas}). */
    private void cargarInsumosDe(EntradaDevolvible e, Map<Integer, Double> previas) {
        int excluir = enFicha == null ? 0 : enFicha.id();
        Map<Integer, Linea> g = guardadas;
        p.ejecutar(() -> p.devoluciones.insumosDeEntrada(e.id(), excluir), l -> {
            if (cmbEntrada.getValue() == null || cmbEntrada.getValue().id() != e.id()) {
                return;
            }
            filas.setAll(filasDe(l, g));
            if (previas != null) {
                filas.forEach(x -> {
                    if (previas.containsKey(x.idInsumo)) {
                        x.cantidad.set(previas.get(x.idInsumo));
                    }
                });
            }
            actualizar();
        }, "leer los insumos de la entrada");
    }

    // =================================================================================== acciones

    private Captura captura() {
        List<Renglon> r = new ArrayList<>();
        for (FilaInsumo x : filas) {
            if (x.valor() > 0) {
                r.add(new Renglon(x.idInsumo, x.valor()));
            }
        }
        EntradaDevolvible e = cmbEntrada.getValue();
        return new Captura(e == null ? 0 : e.id(), dpFecha.getValue(), txtReferencia.getText(), txtObs.getText(), r);
    }

    private void guardar() {
        if (!insumos.confirmarEdicion() || almacen == null) {
            return;
        }
        Captura k = captura();
        try {
            DevolucionesServicio.validar(k);
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(vista, "Revise la devolución", e.getMessage());
            return;
        }
        List<String> problemas = new ArrayList<>();
        for (FilaInsumo x : filas) {
            String pr = x.problema(x.valor());
            if (pr != null) {
                problemas.add("• " + x.insumo + ": " + pr);
            }
        }
        if (!problemas.isEmpty()) {
            DialogosFX.avisar(vista, "Revise las cantidades", String.join("\n", problemas));
            return;
        }
        Devolucion e = enFicha;
        if (e == null) {
            p.ejecutar(() -> p.devoluciones.guardar(p.opciones().idEmpresa(), k), id -> {
                sucio.set(false);
                DialogosFX.notificar(vista, "Devolución " + id + " registrada.");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar la devolución");
        } else {
            int id = e.id();
            p.ejecutar(() -> p.devoluciones.modificar(id, k), c -> {
                sucio.set(false);
                if (!c.hubo()) {
                    DialogosFX.notificar(vista, "No había cambios que guardar.");
                    recargar(id);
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
                DialogosFX.notificar(vista, "Devolución " + id + ": " + String.join(", ", partes) + ".");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar los cambios");
        }
    }

    private void imprimirTrasGuardar(int id) {
        if (p.opciones().anfitrion() != null) {
            p.enSwing(w -> p.opciones().anfitrion().imprimirDevolucion(w, id));
        }
    }

    private void cancelar() {
        Devolucion e = enFicha;
        if (e == null || !e.activa()) {
            return;
        }
        DialogosFX.confirmar(vista, "Cancelar devolución " + e.id(), "Se cancela la devolución a «" + e.proveedor()
                + "» y la mercancía regresa al almacén «" + e.almacen() + "». El registro se conserva como cancelado.",
                "Cancelar devolución", true, () -> p.ejecutar(() -> {
                    p.devoluciones.cancelar(e.id());
                    return e.id();
                }, id -> {
                    DialogosFX.notificar(vista, "Devolución " + id + " cancelada.");
                    if (chkCanceladas.isSelected()) {
                        recargar(id);
                    } else {
                        chkCanceladas.setSelected(true);
                    }
                }, "cancelar la devolución"));
    }
}
