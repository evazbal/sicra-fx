package mx.sicra.fx.cobranza;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.cobranza.CobranzaServicio;
import mx.sicra.core.cobranza.CobranzaServicio.Resultado;
import mx.sicra.core.cobranza.CuentaEmbarque;
import mx.sicra.core.cobranza.EstadoCobro;
import mx.sicra.core.cobranza.LoteCobranza;
import mx.sicra.core.cobranza.MedioPago;
import mx.sicra.core.cobranza.Pago;
import mx.sicra.core.cobranza.ReglasCobranza;
import mx.sicra.core.cobranza.ReporteCobranza;
import mx.sicra.core.cobranza.ReporteCobranza.EstadoFiltro;
import mx.sicra.core.cobranza.ResumenCobranza;
import mx.sicra.core.cobranza.SolicitudReporteCobranza;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Cobranza de embarques: arriba los embarques de la empresa con lo facturado, cobrado, saldo y estado (de la vista
 * {@code v_embarque_cobranza}, la misma fuente que los reportes); abajo los abonos del embarque elegido y el formulario
 * del abono. El saldo se vuelve a revisar en la base al guardar ({@link CobranzaServicio}).
 */
final class CobranzaPantalla {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormatSymbols MX = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-MX"));
    private static final DecimalFormat DINERO = new DecimalFormat("$#,##0.00;-$#,##0.00", MX);

    /** Filtro de la lista por estado de cobro. */
    private enum Vista {
        TODOS("Todos", r -> true),
        CON_SALDO("Con saldo", ResumenCobranza::conSaldo),
        PENDIENTES("Pendientes", r -> r.estado() == EstadoCobro.PENDIENTE),
        PARCIALES("Parciales", r -> r.estado() == EstadoCobro.PARCIAL),
        PAGADOS("Pagados", r -> r.estado() == EstadoCobro.PAGADO);

        final String etiqueta;
        final Predicate<ResumenCobranza> cual;

        Vista(String etiqueta, Predicate<ResumenCobranza> cual) {
            this.etiqueta = etiqueta;
            this.cual = cual;
        }

        @Override
        public String toString() {
            return etiqueta;
        }
    }

    private final OpcionesCobranza opciones;
    private final CobranzaServicio servicio = new CobranzaServicio();
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();
    /** Hay un embarque elegido. */
    private final BooleanProperty conEmbarque = new SimpleBooleanProperty();
    /** El formulario difiere de lo leído (o del abono nuevo en blanco). */
    private final BooleanProperty pendiente = new SimpleBooleanProperty();
    /** El formulario tiene un abono ya guardado (se puede eliminar). */
    private final BooleanProperty guardado = new SimpleBooleanProperty();
    private CuentaEmbarque cuenta;
    /** El abono del formulario tal como se leyó, o el nuevo en blanco; null = sin embarque. */
    private Pago base;
    private boolean pintando;
    private boolean regresando;

    // ------------------------------------------------------------------ lista
    private final TablaFX<ResumenCobranza> lista = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final ComboBox<Vista> cmbVista = new ComboBox<>(FXCollections.observableArrayList(Vista.values()));
    private final Label lblConteo = new Label();
    private final Label lblTotFacturado = cifra();
    private final Label lblTotCobrado = cifra();
    private final Label lblTotSaldo = cifra();

    // ------------------------------------------------------------------ embarque y abonos
    private final Label lblTitulo = new Label();
    private final Label lblEstadoEmb = new Label();
    private final Label lblFacturado = cifra();
    private final Label lblCobrado = cifra();
    private final Label lblSaldo = cifra();
    private final TablaFX<Pago> tblPagos = new TablaFX<>();

    // ------------------------------------------------------------------ formulario del abono
    private final Label lblForm = new Label();
    private final Label lblCambios = new Label();
    private final DatePicker dpFecha = new DatePicker();
    private final ComboBox<MedioPago> cmbMedio = new ComboBox<>(FXCollections.observableArrayList(MedioPago.values()));
    private final TextField txtImporte = new TextField();
    private final TextField txtReferencia = new TextField();
    private final TextField txtComentarios = new TextField();
    private final Label lblDisponible = new Label();
    private final Button btLiquidar = new Button("Liquidar saldo");

    CobranzaPantalla(OpcionesCobranza opciones) {
        this.opciones = opciones;
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1360, 860);
        FontIcon icono = new FontIcon("mdi2c-cash-multiple");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Cobranza de embarques");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Lo facturado, cobrado y por cobrar de cada embarque, y los abonos recibidos.");
        sub.getStyleClass().add("text-muted");
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 8, 0));
        raiz.setTop(cabeza);

        SplitPane split = new SplitPane(panelLista(), panelEmbarque());
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.45);
        raiz.setCenter(split);
        raiz.setBottom(pie());

        KeyCombination ctrlS = new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN);
        raiz.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (ctrlS.match(e)) {
                e.consume();
                if (pendiente.get() && !ocupado.get()) {
                    guardar(null);
                }
            }
        });
        for (Observable o : List.of(dpFecha.valueProperty(), cmbMedio.valueProperty(), txtImporte.textProperty(),
                txtReferencia.textProperty(), txtComentarios.textProperty())) {
            o.addListener(x -> refrescar());
        }
    }

    private Node panelLista() {
        lista.columnaId("Folio", ResumenCobranza::id);
        lista.columnaTexto("Fecha", r -> r.fecha() == null ? "" : DIA.format(r.fecha())).setMaxWidth(110);
        lista.columnaTexto("Comprador", ResumenCobranza::comprador);
        lista.columnaTexto("Lote / Ciclo", ResumenCobranza::loteCiclo);
        lista.columnaDecimal("Facturado", ResumenCobranza::facturado, 2);
        lista.columnaDecimal("Cobrado", ResumenCobranza::cobrado, 2);
        lista.columnaDecimal("Saldo", ResumenCobranza::saldo, 2);
        lista.columnaEntero("Abonos", ResumenCobranza::pagos).setMaxWidth(80);
        TableColumn<ResumenCobranza, String> est = lista.columnaTexto("Estado",
                r -> r.estado() == null ? "" : r.estado().etiqueta());
        pildora(est);
        est.setMaxWidth(120);
        lista.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        lista.setMensajeVacio("Sin embarques con este filtro.");
        txtBuscar.setPromptText("Buscar por folio, comprador, lote o fecha");
        txtBuscar.setPrefColumnCount(26);
        lista.filtrarCon(txtBuscar.textProperty(), r -> r.id() + " " + (r.fecha() == null ? "" : DIA.format(r.fecha()))
                + " " + r.comprador() + " " + r.loteCiclo());
        cmbVista.setValue(Vista.TODOS);
        lista.filtrarTambien(Bindings.createObjectBinding(() -> cmbVista.getValue() == null ? x -> true
                : cmbVista.getValue().cual, cmbVista.valueProperty()));
        lblConteo.getStyleClass().add("text-muted");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> lista.filasVisibles().get() + " de "
                + lista.getDatos().size() + " embarque(s)", lista.filasVisibles(), lista.getDatos()));
        lista.getItems().addListener((javafx.collections.ListChangeListener<ResumenCobranza>) c -> totales());
        lista.seleccionado().addListener((o, antes, ahora) -> {
            if (regresando || ahora == null) {
                return;
            }
            if (cuenta != null && cuenta.resumen().id() == ahora.id()) {
                return;
            }
            siSinCambios(() -> cargar(ahora.id(), 0), () -> regresar(() -> {
                if (antes != null) {
                    lista.seleccionar(x -> x.id() == antes.id());
                } else {
                    lista.getSelectionModel().clearSelection();
                }
            }));
        });
        Label t = new Label("Embarques");
        t.getStyleClass().add("title-4");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox arriba = new HBox(8, t, hueco, etiqueta("Estado"), cmbVista, etiqueta("Buscar"), txtBuscar, lblConteo);
        arriba.setAlignment(Pos.CENTER_LEFT);
        HBox tot = new HBox(8, tarjeta("Facturado (lo visible)", lblTotFacturado),
                tarjeta("Cobrado (lo visible)", lblTotCobrado), tarjeta("Por cobrar (lo visible)", lblTotSaldo));
        VBox v = new VBox(6, arriba, lista, tot);
        VBox.setVgrow(lista, Priority.ALWAYS);
        v.setPadding(new Insets(0, 0, 8, 0));
        return v;
    }

    private Node panelEmbarque() {
        lblTitulo.getStyleClass().add("title-4");
        lblEstadoEmb.getStyleClass().add("pildora-mtto");
        lblEstadoEmb.setVisible(false);
        HBox cab = new HBox(8, lblTitulo, lblEstadoEmb);
        cab.setAlignment(Pos.CENTER_LEFT);
        HBox tarjetas = new HBox(8, tarjeta("Facturado", lblFacturado), tarjeta("Cobrado", lblCobrado),
                tarjeta("Saldo", lblSaldo));
        tblPagos.columnaId("ID", Pago::id);
        tblPagos.columnaTexto("Fecha", p -> p.fecha() == null ? "" : DIA.format(p.fecha())).setMaxWidth(110);
        tblPagos.columnaTexto("Medio", p -> p.medio() == null ? "" : p.medio().etiqueta()).setMaxWidth(130);
        tblPagos.columnaTexto("Referencia", Pago::referencia);
        tblPagos.columnaDecimal("Importe", Pago::importe, 2);
        tblPagos.columnaTexto("Comentarios", Pago::comentarios);
        tblPagos.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tblPagos.setMensajeVacio("Sin abonos. Capture el primero en el formulario de la derecha.");
        tblPagos.seleccionado().addListener((o, antes, ahora) -> {
            if (regresando || ahora == null) {
                return;
            }
            if (base != null && base.id() == ahora.id()) {
                return;
            }
            siSinCambios(() -> pintarPago(ahora), () -> regresar(() -> {
                if (antes != null) {
                    tblPagos.seleccionar(x -> x.id() == antes.id());
                } else {
                    tblPagos.getSelectionModel().clearSelection();
                }
            }));
        });
        Label tp = new Label("Abonos del embarque");
        tp.getStyleClass().add("title-4");
        VBox izquierda = new VBox(8, cab, tarjetas, tp, tblPagos);
        VBox.setVgrow(tblPagos, Priority.ALWAYS);
        HBox.setHgrow(izquierda, Priority.ALWAYS);

        dpFecha.setPrefWidth(150);
        FormatosFX.hastaHoy(dpFecha);
        cmbMedio.setMaxWidth(Double.MAX_VALUE);
        FormatosFX.aplicar(txtImporte, FormatosFX.decimal(2, false));
        txtImporte.setAlignment(Pos.CENTER_RIGHT);
        txtImporte.setPrefColumnCount(12);
        FormatosFX.aplicar(txtReferencia, FormatosFX.texto(ReglasCobranza.MAX_REFERENCIA, true));
        FormatosFX.aplicar(txtComentarios, FormatosFX.texto(ReglasCobranza.MAX_COMENTARIOS, true));
        btLiquidar.setTooltip(new Tooltip("Pone en el importe todo lo que falta por cobrar"));
        btLiquidar.setMinWidth(Region.USE_PREF_SIZE);
        btLiquidar.setOnAction(e -> {
            if (cuenta != null && base != null) {
                txtImporte.setText(numero(cuenta.disponiblePara(base)));
            }
        });
        lblDisponible.getStyleClass().add("text-muted");
        HBox importe = new HBox(8, txtImporte, btLiquidar);
        importe.setAlignment(Pos.CENTER_LEFT);
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        ColumnConstraints ce = new ColumnConstraints();
        ColumnConstraints cc = new ColumnConstraints();
        cc.setHgrow(Priority.ALWAYS);
        cc.setFillWidth(true);
        g.getColumnConstraints().addAll(ce, cc);
        int f = 0;
        g.addRow(f++, etiqueta("Fecha *"), dpFecha);
        g.addRow(f++, etiqueta("Medio de pago *"), cmbMedio);
        g.addRow(f++, etiqueta("Importe *"), importe);
        g.add(lblDisponible, 1, f++);
        g.addRow(f++, etiqueta("Referencia"), txtReferencia);
        g.addRow(f, etiqueta("Comentarios"), txtComentarios);
        lblForm.getStyleClass().add("title-4");
        lblCambios.getStyleClass().addAll("pildora-mtto", "amarillo");
        lblCambios.setVisible(false);
        HBox cf = new HBox(8, lblForm, lblCambios);
        cf.setAlignment(Pos.CENTER_LEFT);
        Label nota = new Label("El importe no puede rebasar lo que falta por cobrar. Un abono con fecha anterior al "
                + "embarque se acepta como anticipo, con aviso.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        VBox derecha = new VBox(8, cf, g, nota);
        derecha.setPrefWidth(430);
        derecha.setMinWidth(380);
        derecha.disableProperty().bind(conEmbarque.not());

        HBox h = new HBox(14, izquierda, derecha);
        h.setPadding(new Insets(8, 0, 0, 0));
        return h;
    }

    private Node pie() {
        Button reportes = new Button("Reportes…", new FontIcon("mdi2f-file-chart-outline"));
        reportes.setTooltip(new Tooltip("Los 12 reportes de cobranza (RP-130..141)"));
        reportes.setOnAction(e -> dialogoReportes(null));
        Button cuentaBt = new Button("Estado de cuenta", new FontIcon("mdi2f-file-document-outline"));
        cuentaBt.setTooltip(new Tooltip("Estado de cuenta del embarque elegido (RP-134)"));
        cuentaBt.setOnAction(e -> {
            if (cuenta != null) {
                pedirReporte(new SolicitudReporteCobranza(ReporteCobranza.ESTADO_CUENTA, 0, null, null, null, null,
                        0, cuenta.resumen()));
            }
        });
        cuentaBt.disableProperty().bind(conEmbarque.not());
        boolean hayReportes = opciones.anfitrion() != null;
        for (Button b : List.of(reportes, cuentaBt)) {
            b.setVisible(hayReportes);
            b.setManaged(hayReportes);
        }
        BarraAccionesFX barra = new BarraAccionesFX();
        barra.getNuevo().setText("Nuevo abono");
        barra.getBorrar().setText("Eliminar abono");
        barra.getGuardar().setText("Guardar abono");
        barra.getGuardar().setTooltip(new Tooltip("Graba el abono (Ctrl+S)"));
        barra.nuevoHabilitadoProperty().bind(conEmbarque.and(ocupado.not()));
        barra.borrarHabilitadoProperty().bind(guardado.and(ocupado.not()));
        barra.guardarHabilitadoProperty().bind(pendiente.and(ocupado.not()));
        barra.setOnNuevo(() -> siSinCambios(this::nuevoPago, null));
        barra.setOnBorrar(this::eliminar);
        barra.setOnGuardar(() -> guardar(null));
        barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        trabajando.ocupadoProperty().bind(ocupado);
        HBox pie = new HBox(8, reportes, cuentaBt, trabajando, hueco, barra);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        return pie;
    }

    // =================================================================================== carga

    void iniciar() {
        int ir = opciones.idEmbarque();
        ejecutar(() -> servicio.embarques(opciones.idEmpresa()), e -> {
            regresar(() -> lista.setDatos(e));
            limpiar();
            if (ir > 0) {
                irA(ir);
            }
        }, "leer los embarques");
    }

    /** Elige el embarque (p. ej. al abrir desde Cosecha); respeta los cambios sin guardar. */
    void irA(int idEmbarque) {
        if (cuenta != null && cuenta.resumen().id() == idEmbarque) {
            return;
        }
        siSinCambios(() -> {
            if (lista.getDatos().stream().noneMatch(x -> x.id() == idEmbarque)) {
                DialogosFX.avisar(raiz, "Cobranza", "No se encontró el embarque folio " + idEmbarque + ".");
                return;
            }
            if (!lista.seleccionar(x -> x.id() == idEmbarque)) {
                // oculto por el filtro o la búsqueda: se quitan para mostrarlo
                txtBuscar.clear();
                cmbVista.setValue(Vista.TODOS);
                lista.seleccionar(x -> x.id() == idEmbarque);
            }
        }, null);
    }

    private void recargarLista(int seleccionarId) {
        ejecutar(() -> servicio.embarques(opciones.idEmpresa()), e -> regresar(() -> {
            lista.setDatos(e);
            if (seleccionarId > 0) {
                lista.seleccionar(x -> x.id() == seleccionarId);
            }
        }), "leer los embarques");
    }

    /** Lee el embarque y sus abonos; deja en el formulario el abono {@code idPago} (0 = uno nuevo). */
    private void cargar(int idEmbarque, int idPago) {
        ejecutar(() -> servicio.cuenta(idEmbarque).orElse(null), c -> {
            if (c == null) {
                DialogosFX.avisar(raiz, "Embarque", "El embarque ya no existe: otro lo eliminó.");
                limpiar();
                recargarLista(0);
                return;
            }
            pintarCuenta(c);
            Pago p = idPago <= 0 ? null : c.pagos().stream().filter(x -> x.id() == idPago).findFirst().orElse(null);
            if (p != null) {
                pintarPago(p);
            } else {
                nuevoPago();
            }
        }, "leer el embarque");
    }

    // =================================================================================== pintar / leer

    private void pintarCuenta(CuentaEmbarque c) {
        cuenta = c;
        ResumenCobranza r = c.resumen();
        conEmbarque.set(true);
        lblTitulo.setText("Embarque folio " + r.id() + " · " + (r.fecha() == null ? "?" : DIA.format(r.fecha()))
                + " · " + r.comprador() + (r.loteCiclo().isEmpty() ? "" : " · " + r.loteCiclo()));
        lblFacturado.setText(DINERO.format(r.facturado()));
        lblCobrado.setText(DINERO.format(r.cobrado()));
        lblSaldo.setText(DINERO.format(r.saldo()));
        pildora(lblEstadoEmb, r.estado());
        regresar(() -> {
            tblPagos.setDatos(c.pagos());
            lista.getDatos().replaceAll(x -> x.id() == r.id() ? r : x);   // la fila, con lo recién leído
            lista.seleccionar(x -> x.id() == r.id());
        });
        totales();
    }

    private void pintarPago(Pago p) {
        pintando = true;
        base = p;
        dpFecha.setValue(p.fecha());
        cmbMedio.setValue(p.medio());
        txtImporte.setText(numero(p.importe()));
        txtReferencia.setText(p.referencia());
        txtComentarios.setText(p.comentarios());
        pintando = false;
        guardado.set(!p.esNuevo());
        lblForm.setText(p.esNuevo() ? "Abono nuevo" : "Abono ID " + p.id());
        if (p.esNuevo()) {
            regresar(() -> tblPagos.getSelectionModel().clearSelection());
        } else {
            regresar(() -> tblPagos.seleccionar(x -> x.id() == p.id()));
        }
        refrescar();
    }

    private void nuevoPago() {
        if (cuenta == null) {
            return;
        }
        pintarPago(Pago.nuevo(cuenta.resumen().id(), LocalDate.now()));
        txtImporte.requestFocus();
    }

    private void limpiar() {
        cuenta = null;
        base = null;
        pintando = true;
        dpFecha.setValue(null);
        cmbMedio.setValue(null);
        for (TextField t : List.of(txtImporte, txtReferencia, txtComentarios)) {
            t.clear();
        }
        pintando = false;
        conEmbarque.set(false);
        guardado.set(false);
        lblTitulo.setText("Elija un embarque de la lista");
        lblForm.setText("Abono");
        for (Label l : List.of(lblFacturado, lblCobrado, lblSaldo)) {
            l.setText("—");
        }
        lblEstadoEmb.setVisible(false);
        regresar(() -> tblPagos.setDatos(List.of()));
        refrescar();
    }

    private Pago leerPago() {
        BigDecimal v = FormatosFX.leerDecimal(txtImporte.getText());
        return new Pago(base.id(), base.idEmbarque(), dpFecha.getValue(), cmbMedio.getValue(), txtReferencia.getText(),
                v == null ? 0 : v.doubleValue(), txtComentarios.getText());
    }

    private static String numero(double v) {
        return v == 0 ? "" : BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    /** Marca de pendiente y lo disponible para el abono. */
    private void refrescar() {
        if (pintando) {
            return;
        }
        if (base == null || cuenta == null) {
            pendiente.set(false);
            lblCambios.setVisible(false);
            lblDisponible.setText("");
            btLiquidar.setDisable(true);
            return;
        }
        boolean cambios = !leerPago().mismoContenido(base);
        pendiente.set(cambios);
        lblCambios.setText(base.esNuevo() ? "Sin guardar" : "Cambios sin guardar");
        lblCambios.setVisible(cambios);
        double disp = cuenta.disponiblePara(base);
        lblDisponible.setText(disp > 0 ? "Por cobrar en este abono: hasta " + DINERO.format(disp)
                : "El embarque ya está liquidado.");
        btLiquidar.setDisable(disp <= 0);
    }

    /** Totales de las filas visibles (filtro y búsqueda). */
    private void totales() {
        double f = 0, c = 0, s = 0;
        for (ResumenCobranza r : lista.getItems()) {
            f += r.facturado();
            c += r.cobrado();
            s += Math.max(0, r.saldo());
        }
        lblTotFacturado.setText(DINERO.format(f));
        lblTotCobrado.setText(DINERO.format(c));
        lblTotSaldo.setText(DINERO.format(s));
    }

    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        refrescar();
        if (!pendiente.get()) {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", "El abono tiene cambios sin guardar. «Guardar» lo graba y "
                + "continúa; «Descartar» continúa sin guardarlo. Esc regresa a la edición.",
                "Guardar", () -> guardar(seguir), "Descartar", true, () -> {
                    if (base != null) {
                        pintarPago(base);
                    }
                    seguir.run();
                }, cancelar == null ? () -> { } : cancelar);
    }

    void antesDeCerrar(Runnable cerrar) {
        siSinCambios(cerrar, null);
    }

    private void regresar(Runnable r) {
        boolean antes = regresando;
        regresando = true;
        try {
            r.run();
        } finally {
            regresando = antes;
        }
    }

    // =================================================================================== acciones

    /** Graba el abono; {@code despues} solo si quedó guardado (o no había cambios). */
    private void guardar(Runnable despues) {
        if (base == null || cuenta == null) {
            return;
        }
        Pago nuevo = leerPago();
        try {
            ReglasCobranza.validar(nuevo, LocalDate.now());
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(raiz, "No se puede guardar el abono", e.getMessage());
            return;
        }
        LocalDate fEmb = cuenta.resumen().fecha();
        if (ReglasCobranza.esAnticipo(nuevo, fEmb) && !nuevo.fecha().equals(base.fecha())) {
            DialogosFX.confirmar(raiz, "Abono antes del embarque", "La fecha del abono (" + DIA.format(nuevo.fecha())
                    + ") es anterior a la del embarque (" + DIA.format(fEmb) + "). ¿Es un anticipo? Si fue un error, "
                    + "corrija la fecha.", "Sí, es anticipo", false, () -> grabar(nuevo, despues));
            return;
        }
        grabar(nuevo, despues);
    }

    private void grabar(Pago nuevo, Runnable despues) {
        Pago antes = base;
        int idEmb = nuevo.idEmbarque();
        ejecutar(() -> servicio.guardar(antes.esNuevo() ? null : antes, nuevo, LocalDate.now()), r -> {
            if (r instanceof Resultado.Hecho h) {
                pintarCuenta(h.cuenta());
                nuevoPago();
                DialogosFX.notificar(raiz, "Abono de " + DINERO.format(h.pago().importe()) + " guardado (ID "
                        + h.pago().id() + ")");
                if (despues != null) {
                    despues.run();
                }
            } else if (r instanceof Resultado.SinCambios) {
                refrescar();
                if (despues != null) {
                    despues.run();
                }
            } else if (r instanceof Resultado.ExcedeSaldo x) {
                if (x.disponible() <= 0) {
                    DialogosFX.avisar(raiz, "Embarque liquidado", "El embarque ya no tiene saldo por cobrar"
                            + (antes.esNuevo() ? "" : " para aumentar este abono") + "; no se guardó.");
                    cargar(idEmb, antes.id());
                } else {
                    DialogosFX.confirmar(raiz, "El importe rebasa el saldo", "El importe " + DINERO.format(
                            nuevo.importe()) + " rebasa lo que falta por cobrar (" + DINERO.format(x.disponible())
                            + "). ¿Ajustarlo al saldo y guardar?", "Ajustar a " + DINERO.format(x.disponible())
                            + " y guardar", false, () -> grabar(nuevo.conImporte(x.disponible()), despues));
                }
            } else if (r instanceof Resultado.EnConflicto k) {
                DialogosFX.avisar(raiz, k.actual() == null ? "Abono eliminado" : "Cambiado en otra ventana",
                        (k.actual() == null ? "Otra ventana u otro equipo eliminó este abono"
                        : "Otra ventana u otro equipo cambió este abono") + " mientras lo editaba; no se guardó. Se "
                        + "muestran los datos actuales.");
                cargar(idEmb, k.actual() == null ? 0 : k.actual().id());
                recargarLista(idEmb);
            }
        }, "guardar el abono");
    }

    private void eliminar() {
        if (base == null || base.esNuevo()) {
            return;
        }
        Pago p = base;
        DialogosFX.confirmar(raiz, "Eliminar abono", "¿Eliminar el abono ID " + p.id() + " del "
                + (p.fecha() == null ? "?" : DIA.format(p.fecha())) + " por " + DINERO.format(p.importe())
                + "? No se puede deshacer.", "Eliminar", true, () -> ejecutar(() -> servicio.eliminar(p), r -> {
                    if (r instanceof Resultado.Hecho) {
                        DialogosFX.notificar(raiz, "Abono eliminado");
                    } else {
                        DialogosFX.avisar(raiz, "No se eliminó", "Otra ventana u otro equipo cambió o eliminó este "
                                + "abono; se muestran los datos actuales.");
                    }
                    cargar(p.idEmbarque(), 0);
                }, "eliminar el abono"));
    }

    // ------------------------------------------------------------------ reportes

    /** Selector de los 12 reportes con los filtros de cada uno. */
    private void dialogoReportes(ReporteCobranza inicial) {
        ejecutar(() -> servicio.lotes(opciones.idEmpresa()), lotes -> {
            ComboBox<ReporteCobranza> cRep = new ComboBox<>(FXCollections.observableArrayList(
                    ReporteCobranza.values()));
            cRep.setMaxWidth(Double.MAX_VALUE);
            ComboBox<LoteCobranza> cLote = new ComboBox<>();
            cLote.getItems().add(new LoteCobranza(0, SolicitudReporteCobranza.TODOS_LOS_LOTES));
            cLote.getItems().addAll(lotes);
            cLote.setValue(cLote.getItems().get(0));
            cLote.setMaxWidth(Double.MAX_VALUE);
            ComboBox<EstadoFiltro> cEst = new ComboBox<>(FXCollections.observableArrayList(EstadoFiltro.values()));
            cEst.setValue(EstadoFiltro.TODOS);
            cEst.setMaxWidth(Double.MAX_VALUE);
            DatePicker dIni = new DatePicker();
            DatePicker dFin = new DatePicker();
            dIni.setPromptText("Desde (opcional)");
            dFin.setPromptText("Hasta (opcional)");
            HBox periodo = new HBox(6, dIni, new Label("al"), dFin);
            periodo.setAlignment(Pos.CENTER_LEFT);
            int hoy = Year.now().getValue();
            Spinner<Integer> sAnio = new Spinner<>(hoy - 15, hoy + 1, hoy);
            sAnio.setEditable(true);
            sAnio.setPrefWidth(110);
            Label info = new Label();
            info.getStyleClass().add("text-muted");
            info.setWrapText(true);
            Label eLote = etiqueta("Lote");
            Label eEst = etiqueta("Estado");
            Label ePer = etiqueta("Periodo");
            Label eAnio = etiqueta("Año");
            GridPane g = new GridPane();
            g.setHgap(10);
            g.setVgap(8);
            ColumnConstraints ce = new ColumnConstraints();
            ColumnConstraints cc = new ColumnConstraints();
            cc.setHgrow(Priority.ALWAYS);
            cc.setFillWidth(true);
            g.getColumnConstraints().addAll(ce, cc);
            g.addRow(0, etiqueta("Reporte"), cRep);
            g.addRow(1, eLote, cLote);
            g.addRow(2, eEst, cEst);
            g.addRow(3, ePer, periodo);
            g.addRow(4, eAnio, sAnio);
            g.add(info, 0, 5, 2, 1);
            Runnable ver = () -> {
                ReporteCobranza r = cRep.getValue();
                ReporteCobranza.Filtro fl = r == null ? null : r.filtro();
                mostrar(fl != null && fl.pideLote(), eLote, cLote);
                mostrar(fl == ReporteCobranza.Filtro.LOTE_ESTADO, eEst, cEst);
                mostrar(fl == ReporteCobranza.Filtro.LOTE_PERIODO, ePer, periodo);
                mostrar(fl == ReporteCobranza.Filtro.LOTE_ANIO, eAnio, sAnio);
                info.setText(fl == ReporteCobranza.Filtro.EMBARQUE ? (cuenta == null
                        ? "Elija antes un embarque de la lista." : "Del embarque folio " + cuenta.resumen().id() + ".")
                        : fl == ReporteCobranza.Filtro.NINGUNO ? "Incluye todos los lotes de la empresa." : "");
                info.setVisible(!info.getText().isEmpty());
                info.setManaged(info.isVisible());
            };
            cRep.valueProperty().addListener((o, a, b) -> ver.run());
            cRep.setValue(inicial == null ? ReporteCobranza.GENERAL : inicial);
            ver.run();
            var puede = Bindings.createBooleanBinding(() -> cRep.getValue() != null
                    && (cRep.getValue().filtro() != ReporteCobranza.Filtro.EMBARQUE || cuenta != null),
                    cRep.valueProperty());
            DialogosFX.formulario(raiz, "Reportes de cobranza", g, "Generar", puede, () -> {
                LoteCobranza l = cLote.getValue();
                pedirReporte(new SolicitudReporteCobranza(cRep.getValue(), l == null ? 0 : l.id(),
                        l == null ? null : l.nombre(), cEst.getValue(), dIni.getValue(), dFin.getValue(),
                        sAnio.getValue(), cuenta == null ? null : cuenta.resumen()));
            }, null, 560);
        }, "leer los lotes");
    }

    /** Revisa la solicitud aquí (mensaje inmediato) y la manda a Swing, que genera el Jasper. */
    private void pedirReporte(SolicitudReporteCobranza s) {
        if (opciones.anfitrion() == null) {
            return;
        }
        try {
            s.parametros();
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(raiz, "Reporte", e.getMessage());
            return;
        }
        java.awt.Window w = VentanaFX.de(raiz).map(v -> (java.awt.Window) v).orElse(null);
        javax.swing.SwingUtilities.invokeLater(() -> opciones.anfitrion().reporte(w, s));
    }

    private static void mostrar(boolean si, Node... nodos) {
        for (Node n : nodos) {
            n.setVisible(si);
            n.setManaged(si);
        }
    }

    // =================================================================================== utilidades

    private static String clase(EstadoCobro e) {
        return e == null ? "sin-datos" : switch (e) {
            case PAGADO -> "verde";
            case PARCIAL -> "amarillo";
            case PENDIENTE -> "rojo";
        };
    }

    private static void pildora(Label l, EstadoCobro e) {
        l.getStyleClass().removeAll("verde", "amarillo", "rojo", "sin-datos");
        l.getStyleClass().add(clase(e));
        l.setText(e == null ? "" : e.etiqueta());
        l.setVisible(e != null);
    }

    /** La columna de estado como píldora del semáforo (Paleta OK / ALERTA / RIESGO). */
    private static void pildora(TableColumn<ResumenCobranza, String> col) {
        col.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.getStyleClass().add("pildora-mtto");
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                ResumenCobranza r = vacio || getTableRow() == null ? null : getTableRow().getItem();
                if (vacio || r == null || r.estado() == null) {
                    setGraphic(null);
                    return;
                }
                pildora(lbl, r.estado());
                setGraphic(lbl);
            }
        });
        col.setStyle("-fx-alignment: CENTER;");
    }

    private static Label etiqueta(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static Label cifra() {
        Label l = new Label("—");
        l.getStyleClass().add("cifra");
        return l;
    }

    private static Node tarjeta(String titulo, Label valor) {
        Label t = new Label(titulo);
        t.getStyleClass().add("text-muted");
        VBox caja = new VBox(2, t, valor);
        caja.getStyleClass().addAll("tarjeta-reporte", "tarjeta-flujo");
        caja.setPadding(new Insets(8, 12, 8, 12));
        HBox.setHgrow(caja, Priority.ALWAYS);
        caja.setMaxWidth(Double.MAX_VALUE);
        return caja;
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        trabajando.setMensaje(IndicadorTrabajoFX.gerundio(accion) + "…");
        pendientes++;
        ocupado.set(true);
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(--pendientes > 0);
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(--pendientes > 0);
            if (error instanceof ErrorNegocio e) {
                DialogosFX.avisar(raiz, "No se puede " + accion, e.getMessage());
            } else {
                DialogosFX.fallo(raiz, accion, error);
            }
        });
    }
}
