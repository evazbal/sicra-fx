package mx.sicra.fx.cosecha;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.beans.Observable;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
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
import mx.sicra.core.cosecha.Bloque;
import mx.sicra.core.cosecha.CalculoCosecha;
import mx.sicra.core.cosecha.CapturaEmbarque;
import mx.sicra.core.cosecha.CosechaServicio;
import mx.sicra.core.cosecha.Destino;
import mx.sicra.core.cosecha.Embarque;
import mx.sicra.core.cosecha.ReglasCosecha;
import mx.sicra.core.cosecha.ResumenEmbarque;
import mx.sicra.core.cosecha.TamanoFruta;
import mx.sicra.core.cosecha.Transporte;
import mx.sicra.core.lotes.Lote;
import mx.sicra.core.lotes.LotesDAO;
import mx.sicra.core.lotes.Melga;
import mx.sicra.core.lotes.Predio;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.cosecha.FilaBloque.Ubicacion;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Cosecha: arriba la lista de embarques de la empresa; abajo el embarque elegido con sus bloques (fruta por melga y
 * tamaño). Los totales (piezas, importe, peso promedio y kg repartidos por bloque) salen del núcleo
 * {@code mx.sicra.core.cosecha.CalculoCosecha}, la misma fuente que la pantalla Swing y los reportes. «Guardar» graba
 * cabecera y bloques juntos, solo lo que cambió.
 */
final class CosechaPantalla {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormatSymbols MX = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-MX"));
    private static final DecimalFormat DINERO = new DecimalFormat("$#,##0.00;-$#,##0.00", MX);
    private static final DecimalFormat PIEZAS = new DecimalFormat("#,##0", MX);
    private static final DecimalFormat KG3 = new DecimalFormat("#,##0.000", MX);

    private final OpcionesCosecha opciones;
    private final CosechaServicio servicio = new CosechaServicio();
    private final LotesDAO lotesDao = new LotesDAO();
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();
    private final BooleanProperty enEdicion = new SimpleBooleanProperty();
    private final BooleanProperty pendiente = new SimpleBooleanProperty();
    private final BooleanProperty guardado = new SimpleBooleanProperty();
    /** Lo leído (o el embarque nuevo vacío); null = nada en edición. */
    private CapturaEmbarque original;
    private boolean pintando;
    private boolean regresando;

    private final ObservableList<TamanoFruta> tamanos = FXCollections.observableArrayList();
    private final Set<Integer> porPieza = new HashSet<>();
    private final List<Predio> predios = new ArrayList<>();
    private Ubicacion ultimaUbicacion;

    // ------------------------------------------------------------------ lista
    private final TablaFX<ResumenEmbarque> lista = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final Label lblConteo = new Label();

    // ------------------------------------------------------------------ embarque
    private final DatePicker dpFecha = new DatePicker();
    private final TextField txtPeso = new TextField();
    private final TextField txtPrecio = new TextField();
    private final ComboBox<Destino> cmbDestino = new ComboBox<>(FXCollections.observableArrayList(Destino.values()));
    private final ComboBox<Transporte> cmbTransporte = new ComboBox<>(FXCollections.observableArrayList(
            Transporte.values()));
    private final TextField txtComprador = new TextField();
    private final TextField txtChofer = new TextField();
    private final TextField txtPlacas = new TextField();
    private final TextField txtObservacion = new TextField();
    private final Label lblPiezas = cifra();
    private final Label lblImporte = cifra();
    private final Label lblPromedio = cifra();
    private final Label lblEstado = new Label();
    private final Label lblAviso = new Label();
    private final Label lblTitulo = new Label("Embarque");

    // ------------------------------------------------------------------ bloques
    private final TablaFX<FilaBloque> tblBloques = new TablaFX<>();
    private final DoubleProperty pesoNeto = new SimpleDoubleProperty();
    private final DoubleProperty totalPiezas = new SimpleDoubleProperty();

    CosechaPantalla(OpcionesCosecha opciones) {
        this.opciones = opciones;
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1360, 880);
        FontIcon icono = new FontIcon("mdi2t-truck-outline");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Cosecha");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Embarques de fruta y su detalle por melga y tamaño: piezas, importe, peso promedio y "
                + "reparto de los kilos entre bloques.");
        sub.getStyleClass().add("text-muted");
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 8, 0));
        raiz.setTop(cabeza);

        SplitPane split = new SplitPane(panelLista(), panelEmbarque());
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.36);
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
        vigilarCampos();
    }

    private Node panelLista() {
        lista.columnaTexto("Fecha", r -> r.fecha() == null ? "" : DIA.format(r.fecha())).setMaxWidth(110);
        lista.columnaId("Folio", ResumenEmbarque::id);
        lista.columnaTexto("Comprador", ResumenEmbarque::comprador);
        lista.columnaTexto("Destino", r -> r.destino() == null ? "" : r.destino().etiqueta()).setMaxWidth(110);
        lista.columnaTexto("Transporte", r -> r.transporte() == null ? "" : r.transporte().etiqueta())
                .setMaxWidth(110);
        lista.columnaDecimal("Peso neto (kg)", ResumenEmbarque::pesoNeto, 2);
        lista.columnaDecimal("Precio ($/kg)", ResumenEmbarque::precio, 2);
        lista.columnaDecimal("Importe", ResumenEmbarque::importe, 2);
        lista.columnaEntero("Piezas", r -> Math.round(r.piezas()));
        lista.columnaTexto("Lote / Ciclo", ResumenEmbarque::lotes);
        lista.columnaEntero("Abonos", ResumenEmbarque::abonos).setMaxWidth(80);
        lista.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        lista.setMensajeVacio("Sin embarques. «Nuevo embarque» captura el primero.");
        txtBuscar.setPromptText("Buscar por folio, comprador, lote, destino o fecha");
        txtBuscar.setPrefColumnCount(30);
        lista.filtrarCon(txtBuscar.textProperty(), r -> r.id() + " " + (r.fecha() == null ? "" : DIA.format(r.fecha())) + " "
                + r.comprador() + " " + r.lotes() + " " + (r.destino() == null ? "" : r.destino().etiqueta()));
        lblConteo.getStyleClass().add("text-muted");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> lista.filasVisibles().get() + " de "
                + lista.getDatos().size() + " embarque(s)", lista.filasVisibles(), lista.getDatos()));
        lista.seleccionado().addListener((o, antes, ahora) -> {
            if (regresando || ahora == null) {
                return;
            }
            if (original != null && original.embarque().id() == ahora.id()) {
                return;
            }
            siSinCambios(() -> cargar(ahora.id()), () -> regresar(() -> {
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
        HBox arriba = new HBox(8, t, hueco, etiqueta("Buscar"), txtBuscar, lblConteo);
        arriba.setAlignment(Pos.CENTER_LEFT);
        VBox v = new VBox(6, arriba, lista);
        VBox.setVgrow(lista, Priority.ALWAYS);
        v.setPadding(new Insets(0, 0, 8, 0));
        return v;
    }

    private Node panelEmbarque() {
        dpFecha.setPrefWidth(150);
        FormatosFX.hastaHoy(dpFecha);
        FormatosFX.aplicar(txtPeso, FormatosFX.decimal(2, false));
        FormatosFX.aplicar(txtPrecio, FormatosFX.decimal(2, false));
        FormatosFX.aplicar(txtComprador, FormatosFX.texto(ReglasCosecha.MAX_COMPRADOR, true));
        FormatosFX.aplicar(txtChofer, FormatosFX.texto(ReglasCosecha.MAX_CHOFER, true));
        FormatosFX.aplicar(txtPlacas, FormatosFX.texto(ReglasCosecha.MAX_PLACAS, true));
        FormatosFX.aplicar(txtObservacion, FormatosFX.texto(ReglasCosecha.MAX_OBSERVACION, true));
        for (TextField x : List.of(txtPeso, txtPrecio)) {
            x.setPrefColumnCount(10);
            x.setAlignment(Pos.CENTER_RIGHT);
        }
        cmbDestino.setMaxWidth(Double.MAX_VALUE);
        cmbTransporte.setMaxWidth(Double.MAX_VALUE);
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        ColumnConstraints e = new ColumnConstraints();
        ColumnConstraints c = new ColumnConstraints();
        c.setHgrow(Priority.ALWAYS);
        c.setFillWidth(true);
        g.getColumnConstraints().addAll(e, c);
        int f = 0;
        g.addRow(f++, etiqueta("Fecha *"), dpFecha);
        g.addRow(f++, etiqueta("Peso neto (kg) *"), txtPeso);
        g.addRow(f++, etiqueta("Precio ($/kg) *"), txtPrecio);
        g.addRow(f++, etiqueta("Destino *"), cmbDestino);
        g.addRow(f++, etiqueta("Transporte *"), cmbTransporte);
        g.addRow(f++, etiqueta("Comprador *"), txtComprador);
        g.addRow(f++, etiqueta("Chofer"), txtChofer);
        g.addRow(f++, etiqueta("Placas"), txtPlacas);
        g.addRow(f, etiqueta("Observación"), txtObservacion);
        lblTitulo.getStyleClass().add("title-4");
        lblEstado.getStyleClass().add("pildora-mtto");
        lblEstado.setVisible(false);
        HBox cab = new HBox(8, lblTitulo, lblEstado);
        cab.setAlignment(Pos.CENTER_LEFT);
        HBox tarjetas = new HBox(8, tarjeta("Piezas", lblPiezas), tarjeta("Importe", lblImporte),
                tarjeta("Peso prom. (kg/pieza)", lblPromedio));
        VBox izquierda = new VBox(8, cab, g, tarjetas);
        izquierda.setPrefWidth(430);
        izquierda.setMinWidth(380);

        tblBloques.columnaTexto("Predio", x -> x.predio.get()).setCellValueFactory(x -> x.getValue().predio);
        tblBloques.columnaTexto("Lote", x -> x.lote.get()).setCellValueFactory(x -> x.getValue().lote);
        tblBloques.columnaTexto("Melga", x -> x.melga.get()).setCellValueFactory(x -> x.getValue().melga);
        tblBloques.columnaEditableCombo("Tamaño", x -> x.tamano, tamanos, TamanoFruta::nombre);
        tblBloques.columnaEditableDecimal("Estibas", x -> x.estibas, 2);
        tblBloques.columnaEditableDecimal("Alto (tendidos)", x -> x.alto, 2);
        tblBloques.columnaEditableEntero("Piezas/tendido", x -> x.tendido);
        tblBloques.columnaCalculada("Piezas", x -> x.piezas, 0);
        tblBloques.columnaCalculada("Kg (reparto)", x -> Bindings.createDoubleBinding(
                () -> CalculoCosecha.kgDeBloque(pesoNeto.get(), x.piezas.get(), totalPiezas.get()),
                pesoNeto, totalPiezas, x.piezas), 2);
        TableColumn<FilaBloque, ?> ult = tblBloques.columnaCasilla("Último corte", x -> x.ultimo).columna();
        ult.setMaxWidth(100);
        tblBloques.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tblBloques.setMensajeVacio("Sin bloques. «Agregar bloque…» elige la melga y captura tamaño y estibas.");
        tblBloques.getDatos().addListener((ListChangeListener<FilaBloque>) ch -> {
            while (ch.next()) {
                for (FilaBloque x : ch.getAddedSubList()) {
                    for (Observable o : x.propiedades()) {
                        o.addListener(z -> refrescar());
                    }
                }
            }
            refrescar();
        });
        Button agregar = new Button("Agregar bloque…", new FontIcon("mdi2p-plus"));
        agregar.setOnAction(ev -> dialogoBloque(null));
        Button cambiar = new Button("Cambiar melga…", new FontIcon("mdi2m-map-marker-outline"));
        cambiar.setOnAction(ev -> dialogoBloque(tblBloques.seleccionado().get()));
        Button quitar = new Button("Quitar", new FontIcon("mdi2m-minus"));
        quitar.setOnAction(ev -> {
            tblBloques.confirmarEdicion();
            tblBloques.getDatos().remove(tblBloques.seleccionado().get());
        });
        for (Button b : List.of(cambiar, quitar)) {
            b.disableProperty().bind(tblBloques.seleccionado().isNull());
        }
        for (Button b : List.of(agregar, cambiar, quitar)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        Label nota = new Label("Piezas = estibas × alto × piezas por tendido. Los kilos del embarque se reparten "
                + "entre bloques según sus piezas. «Último corte» marca la melga como cosechada al guardar.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        nota.setMinWidth(0);
        HBox.setHgrow(nota, Priority.ALWAYS);
        HBox botones = new HBox(8, agregar, cambiar, quitar, nota);
        botones.setAlignment(Pos.CENTER_LEFT);
        lblAviso.getStyleClass().add("texto-riesgo");
        lblAviso.setWrapText(true);
        lblAviso.setVisible(false);
        lblAviso.managedProperty().bind(lblAviso.visibleProperty());
        Label tb = new Label("Bloques de cosecha");
        tb.getStyleClass().add("title-4");
        VBox derecha = new VBox(8, tb, tblBloques, botones, lblAviso);
        VBox.setVgrow(tblBloques, Priority.ALWAYS);
        HBox h = new HBox(14, izquierda, derecha);
        HBox.setHgrow(derecha, Priority.ALWAYS);
        h.setPadding(new Insets(8, 0, 0, 0));
        h.disableProperty().bind(enEdicion.not());
        return h;
    }

    private Node pie() {
        Button cobranza = new Button("Cobranza…", new FontIcon("mdi2c-cash-multiple"));
        cobranza.setTooltip(new Tooltip("Abonos y saldos de los embarques"));
        cobranza.setOnAction(e -> {
            int id = original == null || original.embarque().esNuevo() ? 0 : original.embarque().id();
            anfitrion(w -> opciones.anfitrion().cobranza(w, id));
        });
        cobranza.setVisible(opciones.anfitrion() != null);
        cobranza.setManaged(opciones.anfitrion() != null);
        BarraAccionesFX barra = new BarraAccionesFX();
        barra.getNuevo().setText("Nuevo embarque");
        barra.getBorrar().setText("Eliminar embarque");
        barra.getGuardar().setTooltip(new Tooltip("Graba el embarque y sus bloques juntos (Ctrl+S)"));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.borrarHabilitadoProperty().bind(guardado.and(ocupado.not()));
        barra.guardarHabilitadoProperty().bind(pendiente.and(ocupado.not()));
        barra.setOnNuevo(() -> siSinCambios(this::nuevoEmbarque, null));
        barra.setOnBorrar(this::eliminar);
        barra.setOnGuardar(() -> guardar(null));
        barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        trabajando.ocupadoProperty().bind(ocupado);
        HBox pie = new HBox(8, cobranza, trabajando, hueco, barra);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        return pie;
    }

    // =================================================================================== carga

    void iniciar() {
        int idEmpresa = opciones.idEmpresa();
        ejecutar(() -> new Object[]{servicio.tamanos(), servicio.cultivosPorPieza(), lotesDao.predios(idEmpresa),
            servicio.embarques(idEmpresa)}, r -> {
                @SuppressWarnings("unchecked")
                List<TamanoFruta> t = (List<TamanoFruta>) r[0];
                @SuppressWarnings("unchecked")
                Set<Integer> p = (Set<Integer>) r[1];
                @SuppressWarnings("unchecked")
                List<Predio> pr = (List<Predio>) r[2];
                @SuppressWarnings("unchecked")
                List<ResumenEmbarque> e = (List<ResumenEmbarque>) r[3];
                tamanos.setAll(t);
                porPieza.clear();
                porPieza.addAll(p);
                predios.clear();
                predios.addAll(pr);
                regresar(() -> lista.setDatos(e));
                limpiar();
            }, "leer los embarques");
    }

    private void recargarLista(int seleccionarId) {
        ejecutar(() -> servicio.embarques(opciones.idEmpresa()), e -> regresar(() -> {
            lista.setDatos(e);
            if (seleccionarId > 0) {
                lista.seleccionar(x -> x.id() == seleccionarId);
            }
        }), "leer los embarques");
    }

    private void cargar(int idEmbarque) {
        ejecutar(() -> servicio.captura(idEmbarque).orElse(null), c -> {
            if (c == null) {
                DialogosFX.avisar(raiz, "Embarque", "El embarque ya no existe: otro lo eliminó.");
                limpiar();
                recargarLista(0);
                return;
            }
            pintar(c);
        }, "leer el embarque");
    }

    // =================================================================================== pintar / leer

    private void pintar(CapturaEmbarque c) {
        pintando = true;
        original = c;
        Embarque e = c.embarque();
        dpFecha.setValue(e.fecha());
        txtPeso.setText(numero(e.pesoNeto()));
        txtPrecio.setText(numero(e.precio()));
        cmbDestino.setValue(e.destino());
        cmbTransporte.setValue(e.transporte());
        txtComprador.setText(e.comprador());
        txtChofer.setText(e.chofer());
        txtPlacas.setText(e.placas());
        txtObservacion.setText(e.observacion());
        List<FilaBloque> filas = new ArrayList<>();
        for (Bloque b : c.bloques()) {
            filas.add(FilaBloque.de(b, tamanos));
        }
        tblBloques.setDatos(filas);
        pintando = false;
        enEdicion.set(true);
        guardado.set(!e.esNuevo());
        lblTitulo.setText(e.esNuevo() ? "Embarque nuevo (el folio se asigna al guardar)" : "Embarque folio " + e.id()
                + " · " + (e.fecha() == null ? "?" : DIA.format(e.fecha())));
        refrescar();
        if (!e.esNuevo()) {
            regresar(() -> lista.seleccionar(x -> x.id() == e.id()));
        }
    }

    private void limpiar() {
        pintando = true;
        original = null;
        dpFecha.setValue(null);
        for (TextField t : List.of(txtPeso, txtPrecio, txtComprador, txtChofer, txtPlacas, txtObservacion)) {
            t.clear();
        }
        cmbDestino.setValue(null);
        cmbTransporte.setValue(null);
        tblBloques.setDatos(List.of());
        pintando = false;
        enEdicion.set(false);
        guardado.set(false);
        lblTitulo.setText("Elija un embarque de la lista o «Nuevo embarque»");
        refrescar();
    }

    private CapturaEmbarque leerCaptura() {
        Embarque e = new Embarque(original.embarque().id(), dpFecha.getValue(), decimal(txtPeso), decimal(txtPrecio),
                cmbDestino.getValue(), cmbTransporte.getValue(), txtComprador.getText(), txtChofer.getText(),
                txtPlacas.getText(), txtObservacion.getText());
        return new CapturaEmbarque(e, tblBloques.getDatos().stream().map(FilaBloque::registro).toList());
    }

    private static double decimal(TextField t) {
        BigDecimal v = FormatosFX.leerDecimal(t.getText());
        return v == null ? 0 : v.doubleValue();
    }

    private static String numero(double v) {
        return v == 0 ? "" : BigDecimal.valueOf(v).setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    // =================================================================================== pendientes y totales

    private void vigilarCampos() {
        for (Observable o : List.of(dpFecha.valueProperty(), txtPeso.textProperty(), txtPrecio.textProperty(),
                cmbDestino.valueProperty(), cmbTransporte.valueProperty(), txtComprador.textProperty(),
                txtChofer.textProperty(), txtPlacas.textProperty(), txtObservacion.textProperty())) {
            o.addListener(x -> refrescar());
        }
    }

    /** Totales, marca de pendiente y aviso de cultivo, a partir de lo capturado. */
    private void refrescar() {
        if (pintando) {
            return;
        }
        if (original == null) {
            pendiente.set(false);
            pesoNeto.set(0);
            totalPiezas.set(0);
            lblPiezas.setText("—");
            lblImporte.setText("—");
            lblPromedio.setText("—");
            lblEstado.setVisible(false);
            lblAviso.setVisible(false);
            return;
        }
        CapturaEmbarque c = leerCaptura();
        pesoNeto.set(c.embarque().pesoNeto());
        totalPiezas.set(c.piezas());
        lblPiezas.setText(PIEZAS.format(c.piezas()));
        lblImporte.setText(DINERO.format(c.importe()));
        lblPromedio.setText(KG3.format(c.pesoPromedio()));
        boolean cambios = !c.mismoContenido(original);
        pendiente.set(cambios);
        lblEstado.getStyleClass().removeAll("amarillo", "verde");
        if (cambios) {
            lblEstado.setText(original.embarque().esNuevo() ? "Sin guardar" : "Cambios sin guardar");
            lblEstado.getStyleClass().add("amarillo");
        }
        lblEstado.setVisible(cambios);
        List<String> otros = new ArrayList<>();
        for (Bloque b : c.bloques()) {
            if (b.idCultivo() > 0 && !porPieza.contains(b.idCultivo()) && !otros.contains(b.melga())) {
                otros.add(b.melga());
            }
        }
        lblAviso.setText(otros.isEmpty() ? "" : "Aviso: el cultivo de " + (otros.size() == 1 ? "la melga " : "las "
                + "melgas ") + String.join(", ", otros) + " no se cosecha por piezas; la captura por estibas y tendidos "
                + "está pensada para cultivos que se cuentan por fruta (piña). Revise que el dato sea correcto.");
        lblAviso.setVisible(!otros.isEmpty());
    }

    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        tblBloques.confirmarEdicion();
        refrescar();
        if (!pendiente.get()) {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", "El embarque tiene cambios sin guardar. «Guardar» los graba y "
                + "continúa; «Descartar» continúa sin guardarlos. Esc regresa a la edición.",
                "Guardar", () -> guardar(seguir), "Descartar", true, () -> {
                    if (original != null) {
                        pintar(original);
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

    private void nuevoEmbarque() {
        regresar(() -> lista.getSelectionModel().clearSelection());
        pintar(CosechaServicio.nueva(LocalDate.now()));
        dpFecha.requestFocus();
    }

    /** Graba cabecera y bloques juntos; {@code despues} solo si quedó guardado (o no había cambios). */
    private void guardar(Runnable despues) {
        if (!tblBloques.confirmarEdicion() || original == null) {
            return;
        }
        CapturaEmbarque antes = original;
        CapturaEmbarque nueva = leerCaptura();
        ejecutar(() -> servicio.guardar(opciones.idEmpresa(), antes.embarque().esNuevo() ? null : antes, nueva), g -> {
            if (g instanceof CosechaServicio.Guardado.Hecho h) {
                pintar(h.captura());
                recargarLista(h.captura().embarque().id());
                DialogosFX.notificar(raiz, "Embarque folio " + h.captura().embarque().id() + " guardado");
                if (despues != null) {
                    despues.run();
                }
            } else if (g instanceof CosechaServicio.Guardado.SinCambios) {
                refrescar();
                if (despues != null) {
                    despues.run();
                }
            } else if (g instanceof CosechaServicio.Guardado.EnConflicto k) {
                if (k.actual() == null) {
                    DialogosFX.avisar(raiz, "Embarque eliminado", "Otra ventana u otro equipo eliminó este embarque "
                            + "mientras lo editaba; no se guardó nada.");
                    limpiar();
                    recargarLista(0);
                } else {
                    DialogosFX.confirmar(raiz, "Cambiado en otra ventana", "Otra ventana u otro equipo cambió este "
                            + "embarque mientras lo editaba; no se guardó nada. ¿Volver a leerlo? (se pierde lo "
                            + "capturado aquí)", "Volver a leer", true, () -> {
                                pintar(k.actual());
                                recargarLista(k.actual().embarque().id());
                            });
                }
            }
        }, "guardar el embarque");
    }

    private void eliminar() {
        if (original == null || original.embarque().esNuevo()) {
            return;
        }
        Embarque e = original.embarque();
        ResumenEmbarque r = lista.getDatos().stream().filter(x -> x.id() == e.id()).findFirst().orElse(null);
        if (r != null && r.abonos() > 0) {
            // Aviso inmediato; el servicio lo vuelve a revisar al eliminar (los abonos pudieron capturarse después).
            DialogosFX.avisar(raiz, "No se puede eliminar el embarque", "El embarque folio " + e.id() + " tiene "
                    + r.abonos() + " abono(s) de cobranza. Quítelos primero en Cobranza y después elimine el embarque.");
            return;
        }
        DialogosFX.confirmar(raiz, "Eliminar embarque", "¿Eliminar el embarque folio " + e.id() + " del "
                + (e.fecha() == null ? "?"
                : DIA.format(e.fecha())) + " a " + e.comprador() + " con sus " + original.bloques().size()
                + " bloque(s)? Las melgas marcadas como cosechadas siguen así (se corrigen en Lotes). No se puede "
                + "deshacer.", "Eliminar", true, () -> ejecutar(() -> {
                    servicio.eliminar(e.id());
                    return null;
                }, x -> {
                    limpiar();
                    recargarLista(0);
                    DialogosFX.notificar(raiz, "Embarque eliminado");
                }, "eliminar el embarque"));
    }

    // ------------------------------------------------------------------ bloque: elegir melga

    /** Opción de un combo con su texto. */
    private record Op<T>(T dato, String texto) {

        @Override
        public String toString() {
            return texto;
        }
    }

    /**
     * Agregar un bloque ({@code fila} null: melga + tamaño + estibas) o cambiar la melga de {@code fila}. Recuerda el
     * último predio y lote para capturar seguido.
     */
    private void dialogoBloque(FilaBloque fila) {
        ComboBox<Op<Predio>> cPredio = new ComboBox<>();
        ComboBox<Op<Lote>> cLote = new ComboBox<>();
        ComboBox<Op<Melga>> cMelga = new ComboBox<>();
        for (ComboBox<?> c : List.of(cPredio, cLote, cMelga)) {
            c.setMaxWidth(Double.MAX_VALUE);
        }
        cPredio.setPromptText("Seleccione un predio");
        cLote.setPromptText("Seleccione un lote");
        cMelga.setPromptText("Seleccione una melga");
        Label aviso = new Label();
        aviso.getStyleClass().add("texto-riesgo");
        aviso.setWrapText(true);
        aviso.setVisible(false);
        aviso.managedProperty().bind(aviso.visibleProperty());
        Ubicacion previa = fila != null ? fila.ubicacion : ultimaUbicacion;
        for (Predio p : predios) {
            cPredio.getItems().add(new Op<>(p, p.nombre()));
        }
        cPredio.valueProperty().addListener((o, a, p) -> {
            cLote.getItems().clear();
            cMelga.getItems().clear();
            if (p == null) {
                return;
            }
            ejecutar(() -> lotesDao.lotes(p.dato().id()), l -> {
                for (Lote x : l) {
                    cLote.getItems().add(new Op<>(x, x.nombre() + " (" + x.ciclo() + ")"));
                }
                if (previa != null) {
                    cLote.getItems().stream().filter(x -> x.dato().id() == previa.idLote()).findFirst()
                            .ifPresent(cLote::setValue);
                }
            }, "leer los lotes");
        });
        cLote.valueProperty().addListener((o, a, l) -> {
            cMelga.getItems().clear();
            aviso.setVisible(false);
            if (l == null) {
                return;
            }
            if (!porPieza.contains(l.dato().idCultivo())) {
                aviso.setText("El cultivo de este lote no se cosecha por piezas: la captura por estibas y tendidos "
                        + "está pensada para cultivos que se cuentan por fruta (piña).");
                aviso.setVisible(true);
            }
            ejecutar(() -> lotesDao.melgas(l.dato().id()), m -> {
                for (Melga x : m) {
                    cMelga.getItems().add(new Op<>(x, x.identificacion() + (x.cosechada() ? "  · cosechada" : "")));
                }
                if (fila != null) {
                    cMelga.getItems().stream().filter(x -> x.dato().id() == previa.idMelga()).findFirst()
                            .ifPresent(cMelga::setValue);
                }
            }, "leer las melgas");
        });
        if (previa != null) {
            cPredio.getItems().stream().filter(x -> x.dato().id() == previa.idPredio()).findFirst()
                    .ifPresent(cPredio::setValue);
        }
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        ColumnConstraints ce = new ColumnConstraints();
        ColumnConstraints cc = new ColumnConstraints();
        cc.setHgrow(Priority.ALWAYS);
        cc.setFillWidth(true);
        g.getColumnConstraints().addAll(ce, cc);
        int f = 0;
        g.addRow(f++, etiqueta("Predio"), cPredio);
        g.addRow(f++, etiqueta("Lote"), cLote);
        g.addRow(f++, etiqueta("Melga"), cMelga);
        ComboBox<TamanoFruta> cTamano = new ComboBox<>(tamanos);
        TextField tEstibas = new TextField();
        TextField tAlto = new TextField();
        TextField tTendido = new TextField();
        CheckBox chUltimo = new CheckBox("Es el último corte de esta melga");
        javafx.beans.binding.BooleanBinding puede;
        if (fila == null) {
            cTamano.setMaxWidth(Double.MAX_VALUE);
            cTamano.setPromptText("Seleccione el tamaño");
            FormatosFX.aplicar(tEstibas, FormatosFX.decimal(2, false));
            FormatosFX.aplicar(tAlto, FormatosFX.decimal(2, false));
            FormatosFX.aplicar(tTendido, FormatosFX.entero(6));
            g.addRow(f++, etiqueta("Tamaño"), cTamano);
            g.addRow(f++, etiqueta("Estibas"), tEstibas);
            g.addRow(f++, etiqueta("Alto (tendidos)"), tAlto);
            g.addRow(f++, etiqueta("Piezas por tendido"), tTendido);
            g.add(chUltimo, 1, f++);
            puede = Bindings.createBooleanBinding(() -> cMelga.getValue() != null && cTamano.getValue() != null
                    && decimal(tEstibas) > 0 && decimal(tAlto) > 0 && decimal(tTendido) > 0,
                    cMelga.valueProperty(), cTamano.valueProperty(), tEstibas.textProperty(), tAlto.textProperty(),
                    tTendido.textProperty());
        } else {
            puede = Bindings.createBooleanBinding(() -> cMelga.getValue() != null, cMelga.valueProperty());
        }
        g.add(aviso, 0, f, 2, 1);
        DialogosFX.formulario(raiz, fila == null ? "Agregar bloque de cosecha" : "Cambiar la melga del bloque", g,
                fila == null ? "Agregar" : "Cambiar", puede, () -> {
                    Predio p = cPredio.getValue().dato();
                    Lote l = cLote.getValue().dato();
                    Melga m = cMelga.getValue().dato();
                    Ubicacion u = new Ubicacion(p.id(), p.nombre(), l.id(), l.nombre(), l.idCultivo(), m.id(),
                            m.identificacion());
                    ultimaUbicacion = u;
                    if (fila == null) {
                        FilaBloque nueva = new FilaBloque(0, u);
                        nueva.tamano.set(cTamano.getValue());
                        nueva.estibas.set(decimal(tEstibas));
                        nueva.alto.set(decimal(tAlto));
                        nueva.tendido.set((int) decimal(tTendido));
                        nueva.ultimo.set(chUltimo.isSelected());
                        tblBloques.getDatos().add(nueva);
                        tblBloques.seleccionar(x -> x == nueva);
                    } else {
                        fila.ubicar(u);
                        refrescar();
                    }
                }, null, 460);
    }

    // =================================================================================== utilidades

    private void anfitrion(Consumer<java.awt.Window> accion) {
        if (opciones.anfitrion() == null) {
            return;
        }
        java.awt.Window w = VentanaFX.de(raiz).map(v -> (java.awt.Window) v).orElse(null);
        javax.swing.SwingUtilities.invokeLater(() -> accion.accept(w));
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
