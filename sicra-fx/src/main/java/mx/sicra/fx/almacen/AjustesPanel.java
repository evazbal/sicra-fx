package mx.sicra.fx.almacen;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.DoubleBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.almacen.AjustesServicio;
import mx.sicra.core.almacen.AjustesServicio.AjusteHecho;
import mx.sicra.core.almacen.AjustesServicio.Conteo;
import mx.sicra.core.almacen.AjustesServicio.DetalleAjuste;
import mx.sicra.core.almacen.AjustesServicio.Diferencia;
import mx.sicra.core.almacen.AjustesServicio.LineaConteo;
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Ajustes de inventario»: hoja de conteo físico del almacén elegido arriba (existencia real por insumo) y el
 * historial de ajustes (solo consulta: un ajuste no se cancela, un error se corrige con otro ajuste). La diferencia
 * la calcula el núcleo contra la existencia AL PROCESAR.
 */
final class AjustesPanel implements AlmacenPantalla.PanelAlmacen {

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DecimalFormat NUM = new DecimalFormat("#,##0.00");

    static String formato(double d) {
        return NUM.format(d);
    }

    /** Un renglón de la hoja: lo que dice el sistema y lo que se contó (vacío = no se contó). */
    static final class FilaConteo {
        final LineaConteo linea;
        final ObjectProperty<Number> real = new SimpleObjectProperty<>(this, "real");
        final DoubleBinding diferencia;

        FilaConteo(LineaConteo linea) {
            this.linea = linea;
            diferencia = Bindings.createDoubleBinding(() -> real.get() == null ? 0
                    : real.get().doubleValue() - linea.existencia(), real);
        }

        boolean contado() {
            return real.get() != null;
        }
    }

    private final AlmacenPantalla p;
    private final BorderPane vista = new BorderPane();
    private FichaAlmacen almacen;
    private boolean historialCargado;

    // ---- nuevo conteo
    private final TablaFX<FilaConteo> hoja = new TablaFX<>();
    /** Los renglones de la hoja (la lista de la tabla; el filtro de búsqueda va aparte). */
    private final ObservableList<FilaConteo> filas = hoja.getDatos();
    private final TextField txtBuscar = new TextField();
    private final ComboBox<String> cmbMotivo = new ComboBox<>(FXCollections.observableArrayList(AjustesServicio.MOTIVOS));
    private final DatePicker dpFecha = new DatePicker(LocalDate.now());
    private final TextArea txtObs = new TextArea();
    private final Label lblResumen = new Label();
    private final Button btnCargar = new Button("Cargar el almacén");
    private final Button btnAgregar = new Button("Agregar insumos…");
    private final Button btnQuitar = new Button("Quitar");
    private final Button btnLimpiar = new Button("Limpiar");
    private final Button btnProcesar = new Button("Procesar ajuste…");

    // ---- historial
    private final TablaFX<AjusteHecho> historial = new TablaFX<>();
    private final TablaFX<DetalleAjuste> detalle = new TablaFX<>();
    private final DatePicker dpDesde = new DatePicker(LocalDate.now().minusYears(1));
    private final DatePicker dpHasta = new DatePicker(LocalDate.now());
    private final Label lblHistorial = new Label();
    private final Label lblDetalle = new Label();
    private final ToggleGroup grupo = new ToggleGroup();
    private final ToggleButton tbHistorial = new ToggleButton("Ajustes anteriores");
    /** Ajuste a mostrar en cuanto llegue el historial (doble clic en el kardex de Existencias). */
    private int folioPendiente;

    AjustesPanel(AlmacenPantalla p) {
        this.p = p;
        construir();
    }

    @Override
    public Node vista() {
        return vista;
    }

    @Override
    public void alMostrar() {
    }

    @Override
    public void alCambiarAlmacen(FichaAlmacen a) {
        almacen = a;
        filas.clear();
        hoja.setMensajeVacio(a == null ? "Elija el almacén arriba."
                : "Cargue la existencia del almacén o agregue los insumos que va a contar.");
        historialCargado = false;
        if (a != null) {
            cargarHistorial();
        } else {
            historial.setDatos(List.of());
        }
    }

    // =================================================================================== armado

    private void construir() {
        vista.setPadding(new Insets(10, 2, 2, 2));
        ToggleButton tbConteo = new ToggleButton("Nuevo conteo");
        tbConteo.setGraphic(new FontIcon("mdi2c-clipboard-check-outline"));
        tbHistorial.setGraphic(new FontIcon("mdi2h-history"));
        tbConteo.getStyleClass().add("left-pill");
        tbHistorial.getStyleClass().add("right-pill");
        tbConteo.setToggleGroup(grupo);
        tbHistorial.setToggleGroup(grupo);
        HBox selector = new HBox(tbConteo, tbHistorial);
        selector.setPadding(new Insets(0, 0, 10, 0));
        vista.setTop(selector);
        Node conteo = construirConteo();
        Node anteriores = construirHistorial();
        grupo.selectedToggleProperty().addListener((o, a, b) -> {
            if (b == null) {
                grupo.selectToggle(a);
                return;
            }
            vista.setCenter(b == tbConteo ? conteo : anteriores);
        });
        grupo.selectToggle(tbConteo);
    }

    private Node construirConteo() {
        // ---- datos del ajuste
        cmbMotivo.setPromptText("Motivo");
        cmbMotivo.setValue(AjustesServicio.MOTIVOS.get(0));
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        HBox datos = new HBox(10, AlmacenPantalla.etiqueta("Motivo"), cmbMotivo,
                AlmacenPantalla.etiqueta("Fecha"), dpFecha);
        datos.setAlignment(Pos.CENTER_LEFT);

        // ---- barra de la hoja
        txtBuscar.setPromptText("Buscar insumo por folio, nombre, fabricante o categoría");
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);
        btnCargar.setGraphic(new FontIcon("mdi2p-package-variant-closed"));
        btnAgregar.setGraphic(new FontIcon("mdi2p-package-variant-plus"));
        btnQuitar.setGraphic(new FontIcon("mdi2d-delete-outline"));
        HBox barra = new HBox(8, txtBuscar, btnCargar, btnAgregar, btnQuitar, btnLimpiar);
        barra.setAlignment(Pos.CENTER_LEFT);

        // ---- hoja
        hoja.columnaId("Folio", f -> f.linea.idInsumo());
        hoja.columnaTexto("Insumo", f -> f.linea.insumo()).setPrefWidth(260);
        hoja.columnaTexto("Fabricante", f -> f.linea.fabricante()).setPrefWidth(150);
        hoja.columnaTexto("Categoría", f -> f.linea.categoria()).setPrefWidth(140);
        hoja.columnaDecimal("Existencia en sistema", f -> f.linea.existencia(), 2).setPrefWidth(150);
        var real = hoja.columnaEditableDecimalOpcional("Existencia real", f -> f.real, 2);
        real.validar((f, v) -> v != null && v.doubleValue() < 0 ? "La existencia real no puede ser negativa." : null);
        real.editableSi(f -> !p.ocupado.get());
        real.columna().setPrefWidth(130);
        TableColumn<FilaConteo, Number> dif = hoja.columnaCalculada("Diferencia", f -> f.diferencia, 2);
        dif.setPrefWidth(120);
        dif.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Number n, boolean vacio) {
                super.updateItem(n, vacio);
                getStyleClass().removeAll("revision-ok", "revision-error");
                FilaConteo f = vacio || getTableRow() == null ? null : getTableRow().getItem();
                if (vacio || n == null || f == null || !f.contado()
                        || Math.abs(n.doubleValue()) < 0.005) {
                    setText(vacio || f == null || !f.contado() ? null : "—");
                    return;
                }
                setText((n.doubleValue() > 0 ? "+" : "") + NUM.format(n));
                getStyleClass().add(n.doubleValue() > 0 ? "revision-ok" : "revision-error");
            }
        });
        dif.getStyleClass().add("alinear-derecha");
        hoja.filtrarCon(txtBuscar.textProperty(), f -> f.linea.idInsumo() + " " + f.linea.insumo() + " "
                + f.linea.fabricante() + " " + f.linea.categoria());
        hoja.setMensajeVacio("Elija el almacén arriba.");
        hoja.getSelectionModel().setSelectionMode(javafx.scene.control.SelectionMode.MULTIPLE);

        // ---- observaciones y procesar
        txtObs.setPromptText("Obligatorio: por qué se hace el ajuste (quién contó, qué se encontró…)");
        txtObs.setPrefRowCount(2);
        txtObs.setWrapText(true);
        txtObs.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= AjustesServicio.MAX_OBSERVACIONES ? c : null));
        lblResumen.getStyleClass().add("text-muted");
        lblResumen.setWrapText(true);
        btnProcesar.setGraphic(new FontIcon("mdi2c-check-all"));
        btnProcesar.getStyleClass().add("accent");
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox pie = new HBox(10, lblResumen, esp, btnProcesar);
        pie.setAlignment(Pos.CENTER_LEFT);
        VBox abajo = new VBox(8, AlmacenPantalla.etiqueta("Observaciones"), txtObs, pie);

        VBox caja = new VBox(10, datos, barra, hoja, abajo);
        VBox.setVgrow(hoja, Priority.ALWAYS);

        // ---- estado
        Runnable resumir = () -> {
            int n = 0, cambian = 0;
            double entra = 0, sale = 0;
            for (FilaConteo f : filas) {
                if (f.contado()) {
                    n++;
                    double d = f.diferencia.get();
                    if (Math.abs(d) > 1e-9) {
                        cambian++;
                        if (d > 0) {
                            entra += d;
                        } else {
                            sale -= d;
                        }
                    }
                }
            }
            lblResumen.setText(filas.isEmpty() ? "Capture la existencia real de lo que contó; lo que deje vacío no "
                    + "se toca."
                    : filas.size() + " en la hoja · " + n + (n == 1 ? " contado" : " contados") + " · " + cambian
                    + (cambian == 1 ? " con diferencia" : " con diferencia") + (cambian == 0 ? ""
                    : " (entran " + NUM.format(entra) + ", salen " + NUM.format(sale) + ")"));
            btnProcesar.setUserData(cambian);
            actualizarBotones();
        };
        javafx.beans.value.ChangeListener<Number> alCapturar = (o, a, b) -> resumir.run();
        filas.addListener((ListChangeListener<FilaConteo>) c -> {
            while (c.next()) {
                c.getRemoved().forEach(f -> f.real.removeListener(alCapturar));
                c.getAddedSubList().forEach(f -> f.real.addListener(alCapturar));
            }
            resumir.run();
        });
        p.ocupado.addListener((o, a, b) -> actualizarBotones());
        txtObs.textProperty().addListener((o, a, b) -> actualizarBotones());
        hoja.getSelectionModel().getSelectedItems().addListener((ListChangeListener<FilaConteo>) c -> actualizarBotones());
        p.fijarAlmacenMientras(Bindings.isNotEmpty(filas));
        resumir.run();

        btnCargar.setOnAction(e -> cargarAlmacen());
        btnAgregar.setOnAction(e -> agregar());
        btnQuitar.setOnAction(e -> filas.removeAll(new ArrayList<>(hoja.getSelectionModel().getSelectedItems())));
        btnLimpiar.setOnAction(e -> limpiar(true));
        btnProcesar.setOnAction(e -> procesar());
        return caja;
    }

    private void actualizarBotones() {
        boolean ocupado = p.ocupado.get();
        boolean hay = almacen != null;
        btnCargar.setDisable(ocupado || !hay);
        btnAgregar.setDisable(ocupado || !hay);
        btnQuitar.setDisable(ocupado || hoja.getSelectionModel().getSelectedItems().isEmpty());
        btnLimpiar.setDisable(ocupado || filas.isEmpty());
        Object n = btnProcesar.getUserData();
        btnProcesar.setDisable(ocupado || !hay || !(n instanceof Integer i && i > 0) || txtObs.getText().isBlank());
    }

    private Node construirHistorial() {
        FormatosFX.hastaHoy(dpDesde);
        FormatosFX.hastaHoy(dpHasta);
        dpDesde.setPrefWidth(140);
        dpHasta.setPrefWidth(140);
        dpDesde.setPromptText("Sin límite");
        dpHasta.setPromptText("Sin límite");
        Button btnTodo = new Button("Todo");
        btnTodo.setOnAction(e -> {
            dpDesde.setValue(null);
            dpHasta.setValue(null);
        });
        lblHistorial.getStyleClass().add("text-muted");
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox barra = new HBox(10, AlmacenPantalla.etiqueta("Desde"), dpDesde, AlmacenPantalla.etiqueta("Hasta"),
                dpHasta, btnTodo, esp, lblHistorial);
        barra.setAlignment(Pos.CENTER_LEFT);
        dpDesde.valueProperty().addListener((o, a, b) -> cargarHistorial());
        dpHasta.valueProperty().addListener((o, a, b) -> cargarHistorial());

        historial.columnaId("Folio", AjusteHecho::id);
        TableColumn<AjusteHecho, String> f = historial.columnaTexto("Fecha", h -> FECHA.format(h.fecha()));
        f.setComparator((x, y) -> LocalDate.parse(x, FECHA).compareTo(LocalDate.parse(y, FECHA)));
        f.setPrefWidth(95);
        historial.columnaTexto("Motivo", AjusteHecho::motivo).setPrefWidth(130);
        historial.columnaEntero("Insumos", AjusteHecho::insumos).setPrefWidth(75);
        historial.columnaDecimal("Entra", AjusteHecho::entra, 2).setPrefWidth(95);
        historial.columnaDecimal("Sale", AjusteHecho::sale, 2).setPrefWidth(95);
        historial.columnaTexto("Usuario", AjusteHecho::usuario).setPrefWidth(120);
        historial.columnaTexto("Registrado", h -> h.registrado() == null ? "" : FECHA_HORA.format(h.registrado()))
                .setPrefWidth(125);
        historial.columnaTexto("Observaciones", AjusteHecho::observaciones).setPrefWidth(320);
        historial.setMensajeVacio("Sin ajustes en el periodo.");
        historial.seleccionado().addListener((o, a, b) -> cargarDetalle(b));

        detalle.columnaId("Folio", DetalleAjuste::idInsumo);
        detalle.columnaTexto("Insumo", DetalleAjuste::insumo).setPrefWidth(300);
        detalle.columnaDecimal("Existencia anterior", DetalleAjuste::anterior, 2).setPrefWidth(140);
        TableColumn<DetalleAjuste, Number> aj = detalle.columnaDecimal("Ajuste", d -> d.signo() * d.cantidad(), 2);
        aj.setPrefWidth(110);
        aj.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Number n, boolean vacio) {
                super.updateItem(n, vacio);
                getStyleClass().removeAll("revision-ok", "revision-error");
                if (vacio || n == null) {
                    setText(null);
                    return;
                }
                setText((n.doubleValue() > 0 ? "+" : "") + NUM.format(n));
                getStyleClass().add(n.doubleValue() > 0 ? "revision-ok" : "revision-error");
            }
        });
        aj.getStyleClass().add("alinear-derecha");
        detalle.columnaDecimal("Quedó en", DetalleAjuste::nueva, 2).setPrefWidth(110);
        detalle.setMensajeVacio("Elija un ajuste para ver sus insumos.");
        lblDetalle.getStyleClass().add("text-muted");
        lblDetalle.setWrapText(true);
        lblDetalle.setText("Un ajuste no se cancela: si hubo un error, se corrige con otro ajuste.");

        VBox arriba = new VBox(8, barra, historial);
        VBox.setVgrow(historial, Priority.ALWAYS);
        VBox abajo = new VBox(6, lblDetalle, detalle);
        VBox.setVgrow(detalle, Priority.ALWAYS);
        SplitPane sp = new SplitPane(arriba, abajo);
        sp.setOrientation(javafx.geometry.Orientation.VERTICAL);
        sp.setDividerPositions(0.58);
        return sp;
    }

    // =================================================================================== conteo

    private void cargarAlmacen() {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        p.ejecutar(() -> p.ajustes.hojaDeConteo(a.id()), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            Set<Integer> ya = enHoja();
            int n = 0;
            for (LineaConteo x : l) {
                if (ya.add(x.idInsumo())) {
                    filas.add(new FilaConteo(x));
                    n++;
                }
            }
            if (l.isEmpty()) {
                hoja.setMensajeVacio("El almacén no tiene insumos registrados. Agregue los que va a contar.");
            }
            if (n == 0 && !l.isEmpty()) {
                DialogosFX.notificar(vista, "Todos los insumos del almacén ya están en la hoja.");
            }
        }, "cargar la existencia del almacén");
    }

    private Set<Integer> enHoja() {
        Set<Integer> s = new HashSet<>();
        filas.forEach(f -> s.add(f.linea.idInsumo()));
        return s;
    }

    private void agregar() {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        var op = new OpcionesSelectorInsumos(List.of(), p.opciones().idEmpresa(), a.id(), true, true, false, true,
                false, enHoja(), "AjusteInventarioUI", p.opciones().idUsuario());
        p.enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos al conteo", op);
            Platform.runLater(() -> r.ifPresent(l -> anadir(a, l)));
        });
    }

    private void anadir(FichaAlmacen a, List<InsumoElegible> elegidos) {
        Set<Integer> ya = enHoja();
        List<Integer> nuevos = new ArrayList<>();
        for (InsumoElegible e : elegidos) {
            if (!ya.contains(e.id())) {
                nuevos.add(e.id());
            }
        }
        if (nuevos.isEmpty()) {
            return;
        }
        p.ejecutar(() -> {
            List<LineaConteo> l = new ArrayList<>();
            for (int id : nuevos) {
                LineaConteo x = p.ajustes.insumo(a.id(), id);
                if (x != null) {
                    l.add(x);
                }
            }
            return l;
        }, l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            List<FilaConteo> agregadas = new ArrayList<>();
            l.forEach(x -> agregadas.add(new FilaConteo(x)));
            filas.addAll(agregadas);
            if (!agregadas.isEmpty()) {
                hoja.getSelectionModel().clearSelection();
                hoja.getSelectionModel().select(agregadas.get(0));
                hoja.scrollTo(agregadas.get(0));
            }
        }, "agregar los insumos");
    }

    private void limpiar(boolean preguntar) {
        boolean capturado = filas.stream().anyMatch(FilaConteo::contado);
        Runnable hacer = () -> {
            filas.clear();
            txtObs.clear();
            txtBuscar.clear();
        };
        if (preguntar && capturado) {
            DialogosFX.confirmar(vista, "Limpiar la hoja", "Se borra lo capturado en la hoja de conteo.", "Limpiar",
                    true, hacer);
        } else {
            hacer.run();
        }
    }

    private List<Conteo> conteos() {
        List<Conteo> l = new ArrayList<>();
        for (FilaConteo f : filas) {
            if (f.contado()) {
                l.add(new Conteo(f.linea.idInsumo(), f.linea.existencia(), f.real.get().doubleValue()));
            }
        }
        return l;
    }

    private void procesar() {
        if (!hoja.confirmarEdicion()) {
            return;
        }
        FichaAlmacen a = almacen;
        String motivo = cmbMotivo.getValue();
        String obs = txtObs.getText();
        if (a == null) {
            return;
        }
        if (motivo == null || motivo.isBlank()) {
            DialogosFX.avisar(vista, "Falta el motivo", "Elija el motivo del ajuste.");
            return;
        }
        if (obs.isBlank()) {
            DialogosFX.avisar(vista, "Faltan las observaciones", "Indique por qué se hace el ajuste.");
            txtObs.requestFocus();
            return;
        }
        List<Conteo> conteos = conteos();
        p.ejecutar(() -> p.ajustes.previsualizar(a.id(), conteos), dif -> {
            if (dif.isEmpty()) {
                DialogosFX.informar(vista, "Sin diferencias", "Lo contado coincide con la existencia actual del "
                        + "almacén: no hay nada que ajustar.");
                return;
            }
            DialogosFX.confirmar(vista, "Procesar ajuste — " + a.nombre(), resumen(dif), "Procesar ajuste", false,
                    () -> guardar(a, motivo, obs, conteos));
        }, "revisar el ajuste");
    }

    private static String resumen(List<Diferencia> dif) {
        StringBuilder sb = new StringBuilder();
        int cambiaron = 0;
        double entra = 0, sale = 0;
        for (Diferencia d : dif) {
            if (d.cambioDesdeConteo()) {
                cambiaron++;
            }
            if (d.diferencia() > 0) {
                entra += d.diferencia();
            } else {
                sale -= d.diferencia();
            }
        }
        sb.append(dif.size()).append(dif.size() == 1 ? " insumo cambia" : " insumos cambian").append(": entran ")
                .append(NUM.format(entra)).append(" y salen ").append(NUM.format(sale)).append(".\n\n");
        int max = 12;
        for (int i = 0; i < Math.min(max, dif.size()); i++) {
            Diferencia d = dif.get(i);
            sb.append("• ").append(d.insumo()).append(": ").append(NUM.format(d.anterior())).append(" → ")
                    .append(NUM.format(d.real())).append(" (").append(d.diferencia() > 0 ? "+" : "")
                    .append(NUM.format(d.diferencia())).append(")").append(d.cambioDesdeConteo() ? " *" : "")
                    .append('\n');
        }
        if (dif.size() > max) {
            sb.append("… y ").append(dif.size() - max).append(" más.\n");
        }
        if (cambiaron > 0) {
            sb.append("\n* La existencia de ").append(cambiaron).append(cambiaron == 1 ? " insumo cambió" :
                    " insumos cambió").append(" desde que se abrió la hoja (hubo movimientos). El ajuste deja lo "
                    + "contado: la diferencia se calcula contra la existencia de este momento.");
        }
        return sb.toString().strip();
    }

    private void guardar(FichaAlmacen a, String motivo, String obs, List<Conteo> conteos) {
        LocalDate fecha = dpFecha.getValue() == null ? LocalDate.now() : dpFecha.getValue();
        p.ejecutar(() -> p.ajustes.procesar(p.opciones().idEmpresa(), a.id(), fecha, motivo, obs,
                p.opciones().idUsuario(), conteos), r -> {
                    if (r.idAjuste() == 0) {
                        DialogosFX.informar(vista, "Sin diferencias", "Al procesar, lo contado ya coincidía con la "
                                + "existencia: no se guardó nada.");
                        return;
                    }
                    limpiar(false);
                    DialogosFX.notificar(vista, "Ajuste " + r.idAjuste() + " procesado: " + r.aplicadas().size()
                            + (r.aplicadas().size() == 1 ? " insumo ajustado." : " insumos ajustados."));
                    cargarHistorial();
                }, "procesar el ajuste");
    }

    // =================================================================================== historial

    /** Muestra ese ajuste en «Ajustes anteriores» (doble clic en el kardex de Existencias); amplía el periodo. */
    void irA(int folio, LocalDate fecha) {
        grupo.selectToggle(tbHistorial);
        folioPendiente = folio;
        boolean cambia = false;
        if (dpDesde.getValue() != null && fecha.isBefore(dpDesde.getValue())) {
            dpDesde.setValue(fecha);
            cambia = true;
        }
        if (dpHasta.getValue() != null && fecha.isAfter(dpHasta.getValue())) {
            dpHasta.setValue(fecha);
            cambia = true;
        }
        if (!cambia) {
            cargarHistorial();
        }
    }

    private void cargarHistorial() {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        LocalDate desde = dpDesde.getValue(), hasta = dpHasta.getValue();
        p.ejecutar(() -> p.ajustes.historial(a.id(), desde, hasta), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            historialCargado = true;
            historial.setDatos(l);
            lblHistorial.setText(l.size() + (l.size() == 1 ? " ajuste" : " ajustes"));
            detalle.setDatos(List.of());
            int f = folioPendiente;
            if (f > 0 && historial.seleccionar(h -> h.id() == f)) {
                folioPendiente = 0;
            }
        }, "leer los ajustes");
    }

    private void cargarDetalle(AjusteHecho h) {
        if (h == null) {
            detalle.setDatos(List.of());
            lblDetalle.setText("Un ajuste no se cancela: si hubo un error, se corrige con otro ajuste.");
            return;
        }
        lblDetalle.setText("Ajuste " + h.id() + " · " + h.motivo() + " · " + h.observaciones());
        p.ejecutar(() -> p.ajustes.detalle(h.id()), detalle::setDatos, "leer el detalle del ajuste");
    }
}
