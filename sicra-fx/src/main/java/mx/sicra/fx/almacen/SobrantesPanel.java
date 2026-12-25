package mx.sicra.fx.almacen;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.core.almacen.Inventario;
import mx.sicra.core.almacen.SobrantesServicio;
import mx.sicra.core.almacen.SobrantesServicio.Captura;
import mx.sicra.core.almacen.SobrantesServicio.InsumoSalida;
import mx.sicra.core.almacen.SobrantesServicio.Linea;
import mx.sicra.core.almacen.SobrantesServicio.Renglon;
import mx.sicra.core.almacen.SobrantesServicio.SalidaSobrable;
import mx.sicra.core.almacen.SobrantesServicio.Sobrante;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Sobrantes»: lo que sobró en campo y regresa al almacén. Siempre de UNA salida a campo de este almacén: la
 * ficha muestra todos los insumos de la salida y se captura lo que regresa. Las reglas (tope por lo que salió menos lo
 * ya regresado; lo que baja debe seguir en el almacén; todo o nada) son del núcleo {@link SobrantesServicio}.
 */
final class SobrantesPanel implements AlmacenPantalla.PanelAlmacen {

    /** Un insumo de la salida en la ficha. */
    static final class FilaInsumo {
        final int idInsumo;
        final String insumo, categoria;
        final double salio, regresadoOtros, existencia, guardada;
        final boolean enSalida;
        final ObjectProperty<Number> cantidad = new SimpleObjectProperty<>(this, "cantidad");

        FilaInsumo(int idInsumo, String insumo, String categoria, double salio, double regresadoOtros,
                double existencia, double guardada, boolean enSalida) {
            this.idInsumo = idInsumo;
            this.insumo = insumo;
            this.categoria = categoria;
            this.salio = salio;
            this.regresadoOtros = regresadoOtros;
            this.existencia = existencia;
            this.guardada = guardada;
            this.enSalida = enSalida;
            cantidad.set(guardada > 0 ? guardada : null);
        }

        double valor() {
            return cantidad.get() == null ? 0 : cantidad.get().doubleValue();
        }

        double pendiente() {
            return Math.max(0, salio - regresadoOtros);
        }

        /** Qué impide la cantidad capturada; null = se puede. */
        String problema(double v) {
            if (v > 0 && !enSalida) {
                return "No salió en la salida elegida: deje la cantidad vacía.";
            }
            if (v > pendiente() + Inventario.TOLERANCIA) {
                return "Pueden regresar hasta " + AjustesPanel.formato(pendiente()) + " (salieron "
                        + AjustesPanel.formato(salio)
                        + (regresadoOtros > 0 ? " y ya regresaron " + AjustesPanel.formato(regresadoOtros) : "")
                        + ").";
            }
            if (guardada - v > existencia + Inventario.TOLERANCIA) {
                return "Ya no está en el almacén: de lo regresado solo quedan " + AjustesPanel.formato(existencia)
                        + ".";
            }
            return null;
        }
    }

    /** Filtro de lote del combo (0 = todos). */
    private record LoteFiltro(int id, String nombre) {
        @Override
        public String toString() {
            return nombre;
        }
    }

    private static final LoteFiltro TODOS = new LoteFiltro(0, "Todos los lotes");

    private final AlmacenPantalla p;
    private final SplitPane vista = new SplitPane();
    private FichaAlmacen almacen;
    private boolean cargado;

    // ---- lista
    private final TablaFX<Sobrante> lista = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final DatePicker dpDesde = new DatePicker(LocalDate.now().minusMonths(6));
    private final DatePicker dpHasta = new DatePicker(LocalDate.now());
    private final CheckBox chkCanceladas = new CheckBox("Ver cancelados");
    private final Label lblConteo = new Label();

    // ---- ficha
    private final Label lblFicha = new Label();
    private final Label lblEstado = new Label();
    private final ComboBox<LoteFiltro> cmbLote = new ComboBox<>();
    private final ComboBox<SalidaSobrable> cmbSalida = new ComboBox<>();
    private final DatePicker dpFecha = new DatePicker(LocalDate.now());
    private final TextField txtObs = new TextField();
    private final TablaFX<FilaInsumo> insumos = new TablaFX<>();
    private final ObservableList<FilaInsumo> filas = insumos.getDatos();
    private final Label lblInsumos = new Label();
    private final Button btnNuevo = new Button("Nuevo sobrante");
    private final Button btnGuardar = new Button("Guardar");
    private final Button btnCancelar = new Button("Cancelar sobrante");
    private final Button btnImprimir = new Button("Imprimir");

    /** Lo que muestra la ficha: null = sobrante nuevo. */
    private Sobrante enFicha;
    /** Salidas sobrables del almacén (todas; el combo muestra las del lote filtrado). */
    private List<SalidaSobrable> salidas = List.of();
    private Map<Integer, Linea> guardadas = Map.of();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private boolean llenando;
    private boolean regresando;
    private int folioPendiente;

    SobrantesPanel(AlmacenPantalla p) {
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
        nuevo();
        lista.setDatos(List.of());
        lista.setMensajeVacio(a == null ? "Elija el almacén arriba." : "Cargando los sobrantes…");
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
        txtBuscar.setPromptText("Buscar por folio, salida, predio, lote u OT");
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

        lista.columnaId("Folio", Sobrante::id);
        TableColumn<Sobrante, String> f = lista.columnaTexto("Fecha", e -> AjustesPanel.FECHA.format(e.fecha()));
        f.setComparator((x, y) -> LocalDate.parse(x, AjustesPanel.FECHA).compareTo(LocalDate.parse(y, AjustesPanel.FECHA)));
        f.setPrefWidth(92);
        TableColumn<Sobrante, String> sal = lista.columnaTexto("Salida",
                e -> e.idSalida() > 0 ? "S-" + e.idSalida() : "Sin salida");
        sal.setPrefWidth(100);
        sal.setCellFactory(c -> new TableCell<>() {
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
        lista.columnaTexto("Lote", e -> e.lote().isBlank() ? "" : e.predio() + " · " + e.lote()).setPrefWidth(170);
        lista.columnaTexto("OT", Sobrante::ordenTecnica).setPrefWidth(80);
        lista.columnaEntero("Insumos", Sobrante::insumos).setPrefWidth(78);
        TableColumn<Sobrante, String> est = lista.columnaTexto("Estado", e -> e.activo() ? "Activo" : "Cancelado");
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
                lbl.getStyleClass().add("Activo".equals(s) ? "verde" : "rojo");
                setGraphic(lbl);
            }
        });
        est.visibleProperty().bind(chkCanceladas.selectedProperty());
        lista.filtrarCon(txtBuscar.textProperty(), e -> e.id() + " S-" + e.idSalida() + " " + e.predio() + " "
                + e.lote() + " " + e.ordenTecnica());
        lista.setFilaAtenuada(e -> !e.activo());
        lista.setMensajeVacio("Elija el almacén arriba.");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = lista.filasVisibles().get();
            return n + (n == 1 ? " sobrante" : " sobrantes");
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
        btnNuevo.setGraphic(new FontIcon("mdi2p-plus"));
        HBox cabeza = new HBox(8, lblFicha, esp, btnNuevo);
        cabeza.setAlignment(Pos.CENTER_LEFT);

        cmbLote.setMaxWidth(Double.MAX_VALUE);
        cmbSalida.setPromptText("Salida a campo de la que sobró");
        cmbSalida.setMaxWidth(Double.MAX_VALUE);
        cmbSalida.setCellFactory(l -> new CeldaSalida());
        cmbSalida.setButtonCell(new CeldaSalida());
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        txtObs.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= SobrantesServicio.MAX_OBSERVACIONES ? c : null));
        txtObs.setPromptText("Opcional");
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, AlmacenPantalla.etiqueta("Lote"), cmbLote);
        g.addRow(1, AlmacenPantalla.etiqueta("Salida"), cmbSalida);
        g.addRow(2, AlmacenPantalla.etiqueta("Fecha"), dpFecha);
        g.addRow(3, AlmacenPantalla.etiqueta("Observaciones"), txtObs);
        GridPane.setHgrow(cmbLote, Priority.ALWAYS);
        GridPane.setHgrow(cmbSalida, Priority.ALWAYS);
        GridPane.setHgrow(txtObs, Priority.ALWAYS);

        insumos.columnaId("Folio", x -> x.idInsumo);
        insumos.columnaTexto("Insumo", x -> x.insumo).setPrefWidth(190);
        insumos.columnaTexto("Categoría", x -> x.categoria).setPrefWidth(100);
        var cant = insumos.columnaEditableDecimalOpcional("Regresa", x -> x.cantidad, 2);
        cant.validar((x, v) -> {
            if (v == null) {
                return null;
            }
            if (v.doubleValue() < 0) {
                return "La cantidad no puede ser negativa.";
            }
            return x.problema(v.doubleValue());
        });
        cant.editableSi(x -> editable() && x.enSalida);
        cant.columna().setPrefWidth(100);
        TableColumn<FilaInsumo, String> sal = insumos.columnaTexto("Salió", x -> x.enSalida
                ? AjustesPanel.formato(x.salio) : "—");
        sal.setPrefWidth(85);
        sal.getStyleClass().add("alinear-derecha");
        TableColumn<FilaInsumo, String> reg = insumos.columnaTexto("Ya regresó",
                x -> AjustesPanel.formato(x.regresadoOtros));
        reg.setPrefWidth(90);
        reg.getStyleClass().add("alinear-derecha");
        TableColumn<FilaInsumo, String> ex = insumos.columnaTexto("Existencia", x -> AjustesPanel.formato(x.existencia));
        ex.setPrefWidth(90);
        ex.getStyleClass().add("alinear-derecha");
        insumos.setMensajeVacio("Elija la salida: aquí aparecen sus insumos.");
        lblInsumos.getStyleClass().add("text-muted");
        HBox barraIns = new HBox(8, AlmacenPantalla.etiqueta("Insumos de la salida"), lblInsumos);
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
        cmbLote.valueProperty().addListener((o, a, b) -> {
            if (!llenando) {
                filtrarSalidas(0);
            }
        });
        cmbSalida.valueProperty().addListener((o, a, b) -> {
            if (!llenando && b != null && (a == null || a.id() != b.id())) {
                sucio.set(true);
                cargarInsumosDe(b);
            } else if (!llenando && b == null && enFicha == null) {
                filas.clear();
            }
            actualizar();
        });
        p.ocupado.addListener((o, a, b) -> actualizar());

        btnNuevo.setOnAction(e -> pedirDescartar(this::nuevo, null));
        btnGuardar.setOnAction(e -> guardar());
        btnCancelar.setOnAction(e -> cancelar());
        btnImprimir.setOnAction(e -> {
            Sobrante x = enFicha;
            if (x != null) {
                p.enSwing(w -> p.opciones().anfitrion().imprimirSobrante(w, x.id()));
            }
        });
        nuevo();
        return ficha;
    }

    private static final class CeldaSalida extends ListCell<SalidaSobrable> {
        @Override
        protected void updateItem(SalidaSobrable s, boolean vacio) {
            super.updateItem(s, vacio);
            setText(vacio || s == null ? null : "S-" + s.id() + " · " + AjustesPanel.FECHA.format(s.fecha()) + " · "
                    + s.predio() + " · " + s.lote() + (s.ordenTecnica().isBlank() ? "" : " · " + s.ordenTecnica())
                    + " · " + s.insumos() + (s.insumos() == 1 ? " insumo" : " insumos"));
        }
    }

    // =================================================================================== estado

    private boolean editable() {
        return !p.ocupado.get() && almacen != null && (enFicha == null || enFicha.activo());
    }

    private void actualizar() {
        boolean ed = editable();
        boolean ocupado = p.ocupado.get();
        boolean legado = enFicha != null && enFicha.idSalida() == 0;
        boolean eligeSalida = enFicha == null || legado;
        cmbLote.setDisable(!ed || !eligeSalida);
        cmbSalida.setDisable(!ed || !eligeSalida || cmbSalida.getItems().isEmpty());
        dpFecha.setDisable(!ed);
        txtObs.setEditable(ed);
        int n = 0;
        for (FilaInsumo x : filas) {
            if (x.valor() > 0) {
                n++;
            }
        }
        btnGuardar.setDisable(!ed || !sucio.get() || cmbSalida.getValue() == null || n == 0);
        btnGuardar.setText(enFicha == null ? "Guardar sobrante" : "Guardar cambios");
        btnCancelar.setDisable(ocupado || enFicha == null || !enFicha.activo() || sucio.get());
        btnImprimir.setDisable(ocupado || enFicha == null || sucio.get());
        btnNuevo.setDisable(ocupado || almacen == null);
        lblInsumos.setText(filas.isEmpty() ? "" : n + " de " + filas.size() + " con cantidad que regresa");
        insumos.refresh();
    }

    private void nuevo() {
        llenando = true;
        enFicha = null;
        guardadas = Map.of();
        lista.getSelectionModel().clearSelection();
        lblFicha.setText("Nuevo sobrante");
        lblEstado.setText(almacen == null ? "Elija el almacén arriba."
                : "Regresa a «" + almacen.nombre() + "». Elija la salida y capture lo que sobró.");
        cmbLote.getItems().setAll(TODOS);
        cmbLote.setValue(TODOS);
        cmbSalida.getItems().clear();
        cmbSalida.setValue(null);
        dpFecha.setValue(LocalDate.now());
        txtObs.setText("");
        filas.clear();
        llenando = false;
        sucio.set(false);
        actualizar();
        cargarSalidas(0);
    }

    /** Sobrante nuevo de esa salida (botón «Registrar sobrante…» de Salidas). */
    void sobranteDe(int idSalida) {
        pedirDescartar(() -> {
            llenando = true;
            enFicha = null;
            guardadas = Map.of();
            lista.getSelectionModel().clearSelection();
            lblFicha.setText("Nuevo sobrante");
            lblEstado.setText(almacen == null ? "" : "Regresa a «" + almacen.nombre() + "» lo que sobró de la salida "
                    + idSalida + ".");
            dpFecha.setValue(LocalDate.now());
            txtObs.setText("");
            filas.clear();
            llenando = false;
            sucio.set(false);
            cargarSalidas(idSalida);
        }, null);
    }

    /** Muestra ese sobrante («Ir a corregir»): cambia al almacén y al periodo que haga falta. */
    void irA(int idSobrante) {
        p.ejecutar(() -> p.sobrantes.listar(p.opciones().idEmpresa(), 0, null, null, true).stream()
                .filter(d -> d.id() == idSobrante).findFirst().orElse(null), d -> {
                    if (d == null) {
                        DialogosFX.avisar(vista, "No está", "El sobrante " + idSobrante + " ya no existe.");
                        return;
                    }
                    folioPendiente = d.id();
                    if (dpDesde.getValue() != null && d.fecha().isBefore(dpDesde.getValue())) {
                        dpDesde.setValue(null);
                    }
                    if (!d.activo() && !chkCanceladas.isSelected()) {
                        chkCanceladas.setSelected(true);
                    }
                    if (almacen == null || almacen.id() != d.idAlmacen()) {
                        if (!p.elegirAlmacen(d.idAlmacen())) {
                            DialogosFX.avisar(vista, "Almacén inactivo", "El sobrante " + d.id() + " es del almacén «"
                                    + d.almacen() + "», que está inactivo.");
                        }
                    } else {
                        recargar(d.id());
                    }
                }, "buscar el sobrante");
    }

    private void alElegir(Sobrante antes, Sobrante e) {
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
        DialogosFX.confirmar(vista, "Cambios sin guardar", "El sobrante en pantalla tiene cambios que no se han "
                + "guardado. ¿Descartarlos?", "Descartar", true, seguir, regresar);
    }

    private record Carga(List<Linea> lineas, SalidaSobrable salida, List<SalidaSobrable> salidas,
            List<InsumoSalida> deSalida, Map<Integer, Double> existencias) {
    }

    private void mostrar(Sobrante e) {
        p.ejecutar(() -> {
            List<Linea> l = p.sobrantes.detalle(e.id());
            SalidaSobrable s = null;
            List<SalidaSobrable> sals = List.of();
            List<InsumoSalida> deSal = List.of();
            Map<Integer, Double> exist = new HashMap<>();
            if (e.idSalida() > 0) {
                s = p.sobrantes.salida(e.idSalida());
                deSal = p.sobrantes.insumosDeSalida(e.idSalida(), e.id());
            } else {
                if (e.activo()) {
                    sals = p.sobrantes.salidasSobrables(p.opciones().idEmpresa(), e.idAlmacen(), 0);
                }
                List<Integer> ids = new ArrayList<>();
                l.forEach(x -> ids.add(x.idInsumo()));
                exist = p.traspasos.existencias(e.idAlmacen(), ids);
            }
            return new Carga(l, s, sals, deSal, exist);
        }, k -> {
            llenando = true;
            enFicha = e;
            Map<Integer, Linea> g = new HashMap<>();
            k.lineas().forEach(x -> g.put(x.idInsumo(), x));
            guardadas = g;
            lblFicha.setText("Sobrante " + e.id());
            String reg = e.registrado() == null ? "" : AjustesPanel.FECHA_HORA.format(e.registrado());
            lblEstado.setText(!e.activo()
                    ? "Cancelado el " + (e.fechaCancelado() == null ? "" : AjustesPanel.FECHA.format(e.fechaCancelado()))
                    + ". Solo consulta."
                    : e.idSalida() == 0
                    ? "Registrado " + reg + " sin salida (anterior a la regla). Elija la salida de la que sobró y "
                    + "guarde para ligarla."
                    : "Registrado " + reg + ". Puede corregirlo: lo que suba entra al almacén; lo que baje vuelve a "
                    + "salir, si todavía está.");
            if (k.salida() != null) {
                LoteFiltro lf = new LoteFiltro(k.salida().idLote(), k.salida().predio() + " · " + k.salida().lote());
                cmbLote.getItems().setAll(lf);
                cmbLote.setValue(lf);
                cmbSalida.getItems().setAll(k.salida());
                cmbSalida.setValue(k.salida());
            } else {
                salidas = k.salidas();
                llenarLotes();
                cmbLote.setValue(TODOS);
                cmbSalida.getItems().setAll(salidas);
                cmbSalida.setValue(null);
            }
            dpFecha.setValue(e.fecha());
            txtObs.setText(e.observaciones());
            if (e.idSalida() > 0) {
                filas.setAll(filasDe(k.deSalida(), g));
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
        }, "leer el sobrante");
    }

    private List<FilaInsumo> filasDe(List<InsumoSalida> deSalida, Map<Integer, Linea> g) {
        List<FilaInsumo> l = new ArrayList<>();
        java.util.Set<Integer> vistos = new java.util.HashSet<>();
        for (InsumoSalida x : deSalida) {
            Linea gl = g.get(x.idInsumo());
            l.add(new FilaInsumo(x.idInsumo(), x.insumo(), x.categoria(), x.salio(), x.regresado(), x.existencia(),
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
        p.ejecutar(() -> p.sobrantes.listar(p.opciones().idEmpresa(), a.id(), desde, hasta, can), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            int mantener = seleccionar > 0 ? seleccionar : folioPendiente > 0 ? folioPendiente
                    : enFicha != null ? enFicha.id() : 0;
            regresando = true;
            lista.setDatos(l);
            lista.setMensajeVacio("Sin sobrantes en el periodo.");
            regresando = false;
            if (mantener > 0) {
                Sobrante e = l.stream().filter(x -> x.id() == mantener).findFirst().orElse(null);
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
        }, "leer los sobrantes");
    }

    // =================================================================================== salida

    /** Lee las salidas con algo por regresar de este almacén; elige {@code elegir} (y su lote) si viene. */
    private void cargarSalidas(int elegir) {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        p.ejecutar(() -> p.sobrantes.salidasSobrables(p.opciones().idEmpresa(), a.id(), 0), l -> {
            if (almacen == null || almacen.id() != a.id() || enFicha != null) {
                return;
            }
            salidas = l;
            llenando = true;
            llenarLotes();
            cmbLote.setValue(TODOS);
            if (elegir > 0) {
                l.stream().filter(s -> s.id() == elegir).findFirst().ifPresent(s -> cmbLote.getItems().stream()
                        .filter(x -> x.id() == s.idLote()).findFirst().ifPresent(cmbLote::setValue));
            }
            llenando = false;
            filtrarSalidas(elegir);
            if (elegir > 0 && l.stream().noneMatch(s -> s.id() == elegir)) {
                DialogosFX.avisar(vista, "Nada por regresar", "De la salida " + elegir + " ya regresó todo lo que salió "
                        + "(o es de otro almacén).");
            }
            if (l.isEmpty()) {
                lblEstado.setText("No hay salidas de «" + a.nombre() + "» con algo por regresar.");
            }
        }, "leer las salidas");
    }

    private void llenarLotes() {
        Map<Integer, LoteFiltro> m = new LinkedHashMap<>();
        for (SalidaSobrable s : salidas) {
            m.putIfAbsent(s.idLote(), new LoteFiltro(s.idLote(), s.predio() + " · " + s.lote()));
        }
        List<LoteFiltro> l = new ArrayList<>(m.values());
        l.sort((x, y) -> x.nombre().compareToIgnoreCase(y.nombre()));
        l.add(0, TODOS);
        cmbLote.getItems().setAll(l);
    }

    /** Llena el combo de salidas con las del lote del filtro; elige {@code elegir} o la única. */
    private void filtrarSalidas(int elegir) {
        LoteFiltro lf = cmbLote.getValue();
        List<SalidaSobrable> l = new ArrayList<>();
        for (SalidaSobrable s : salidas) {
            if (lf == null || lf.id() == 0 || s.idLote() == lf.id()) {
                l.add(s);
            }
        }
        llenando = true;
        SalidaSobrable antes = cmbSalida.getValue();
        cmbSalida.getItems().setAll(l);
        cmbSalida.setValue(null);
        llenando = false;
        SalidaSobrable sel = l.stream().filter(s -> s.id() == elegir).findFirst()
                .orElse(antes != null ? l.stream().filter(s -> s.id() == antes.id()).findFirst().orElse(null) : null);
        if (sel == null && l.size() == 1 && lf != null && lf.id() > 0) {
            sel = l.get(0);
        }
        if (sel != null) {
            if (antes != null && antes.id() == sel.id()) {
                llenando = true;
                cmbSalida.setValue(sel);
                llenando = false;
            } else {
                cmbSalida.setValue(sel); // dispara la carga de sus insumos
            }
        } else if (enFicha == null) {
            filas.clear();
        }
        actualizar();
    }

    private void cargarInsumosDe(SalidaSobrable s) {
        int excluir = enFicha == null ? 0 : enFicha.id();
        Map<Integer, Linea> g = guardadas;
        p.ejecutar(() -> p.sobrantes.insumosDeSalida(s.id(), excluir), l -> {
            if (cmbSalida.getValue() == null || cmbSalida.getValue().id() != s.id()) {
                return;
            }
            filas.setAll(filasDe(l, g));
            actualizar();
        }, "leer los insumos de la salida");
    }

    // =================================================================================== acciones

    private Captura captura() {
        List<Renglon> r = new ArrayList<>();
        for (FilaInsumo x : filas) {
            if (x.valor() > 0) {
                r.add(new Renglon(x.idInsumo, x.valor()));
            }
        }
        SalidaSobrable s = cmbSalida.getValue();
        return new Captura(s == null ? 0 : s.id(), dpFecha.getValue(), txtObs.getText(), r);
    }

    private void guardar() {
        if (!insumos.confirmarEdicion() || almacen == null) {
            return;
        }
        Captura k = captura();
        try {
            SobrantesServicio.validar(k);
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(vista, "Revise el sobrante", e.getMessage());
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
        Sobrante e = enFicha;
        if (e == null) {
            p.ejecutar(() -> p.sobrantes.guardar(p.opciones().idEmpresa(), k), id -> {
                sucio.set(false);
                DialogosFX.notificar(vista, "Sobrante " + id + " registrado.");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar el sobrante");
        } else {
            int id = e.id();
            p.ejecutar(() -> p.sobrantes.modificar(id, k), c -> {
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
                DialogosFX.notificar(vista, "Sobrante " + id + ": " + String.join(", ", partes) + ".");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar los cambios");
        }
    }

    private void imprimirTrasGuardar(int id) {
        if (p.opciones().anfitrion() != null) {
            p.enSwing(w -> p.opciones().anfitrion().imprimirSobrante(w, id));
        }
    }

    private void cancelar() {
        Sobrante e = enFicha;
        if (e == null || !e.activo()) {
            return;
        }
        DialogosFX.confirmar(vista, "Cancelar sobrante " + e.id(), "Se cancela el sobrante y lo que regresó vuelve a "
                + "salir de «" + e.almacen() + "». El registro se conserva como cancelado.",
                "Cancelar sobrante", true, () -> p.ejecutar(() -> {
                    p.sobrantes.cancelar(e.id());
                    return e.id();
                }, id -> {
                    DialogosFX.notificar(vista, "Sobrante " + id + " cancelado.");
                    if (chkCanceladas.isSelected()) {
                        recargar(id);
                    } else {
                        chkCanceladas.setSelected(true);
                    }
                }, "cancelar el sobrante"));
    }
}
