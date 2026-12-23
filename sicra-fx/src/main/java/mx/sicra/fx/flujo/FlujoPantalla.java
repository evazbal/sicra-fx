package mx.sicra.fx.flujo;

import java.sql.Connection;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.flujo.ContextoFlujoIA;
import mx.sicra.core.flujo.FlujoEfectivoDAO;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Concepto;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Escenario;
import mx.sicra.core.flujo.FlujoEfectivoDAO.InterpretacionIA;
import mx.sicra.core.flujo.FlujoEfectivoDAO.Opcion;
import mx.sicra.core.flujo.FlujoEfectivoDAO.SiembraPlaneada;
import mx.sicra.core.flujo.FlujoEfectivoLogica.FilaFlujo;
import mx.sicra.core.flujo.FlujoEfectivoLogica.MovimientoManual;
import mx.sicra.core.flujo.FlujoEfectivoLogica.Recurrencia;
import mx.sicra.core.flujo.FlujoEfectivoServicio;
import mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada;
import mx.sicra.core.flujo.GuardadoFlujo;
import mx.sicra.core.flujo.GuardadoFlujo.Cambio;
import mx.sicra.core.flujo.ReglasFlujo;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.flujo.FilasFlujo.Catalogos;
import mx.sicra.fx.flujo.FilasFlujo.Cosecha;
import mx.sicra.fx.flujo.FilasFlujo.Movimiento;
import mx.sicra.fx.flujo.FilasFlujo.Siembra;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Flujo de efectivo: escenario arriba (plegable), fichas Resultado / Otros movimientos / Cosechas estimadas /
 * Siembras planificadas / Interpretaciones IA, y una sola barra con Guardar para todo lo capturado. El cálculo, las
 * reglas y el guardado son del núcleo ({@code mx.sicra.core.flujo}); reportes, plantillas e IA, del anfitrión.
 */
final class FlujoPantalla {

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DecimalFormat DINERO = new DecimalFormat("$#,##0.00;-$#,##0.00",
            DecimalFormatSymbols.getInstance(Locale.of("es", "MX")));
    private static final String[] MODOS = {"No proyectar gastos futuros", "Promedio histórico (todo)",
        "Híbrido: plantilla + distribuibles semanal"};
    private static final String[] CODIGOS_MODO = {"NINGUNO", "PROMEDIO_HISTORICO", "HIBRIDO"};
    /** Partes del PDF elegidas en la sesión (se recuerdan entre reportes). */
    private static final Set<OpcionesFlujo.ParteReporte> PARTES = EnumSet.noneOf(OpcionesFlujo.ParteReporte.class);

    static {
        for (OpcionesFlujo.ParteReporte p : OpcionesFlujo.ParteReporte.values()) {
            if (p.porDefecto()) {
                PARTES.add(p);
            }
        }
    }

    private final OpcionesFlujo opciones;
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    /** Trabajos en curso (varios pueden traslaparse: abrir un escenario lee también sus interpretaciones). */
    private int pendientes;
    private final BooleanProperty guardado = new SimpleBooleanProperty();
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();
    /** Hay un escenario en edición (guardado o nuevo); con «Seleccione un escenario» no. */
    private final BooleanProperty conEscenario = new SimpleBooleanProperty();
    private static final Opcion SELECCIONE = new Opcion(0, "Seleccione un escenario");

    // ------------------------------------------------------------------ escenario
    private final ComboBox<Opcion> cmbEscenario = new ComboBox<>();
    private final TextField txtNombre = new TextField();
    private final ComboBox<Opcion> cmbCultivo = new ComboBox<>();
    private final ComboBox<String> cmbPeriodicidad = new ComboBox<>(
            FXCollections.observableArrayList("MENSUAL", "QUINCENAL", "SEMANAL"));
    private final TextField txtMoneda = new TextField();
    private final DatePicker dpDesde = new DatePicker();
    private final DatePicker dpHasta = new DatePicker();
    private final DatePicker dpCorte = new DatePicker();
    private final TextField txtSaldo = new TextField();
    private final ComboBox<Opcion> cmbUnidad = new ComboBox<>();
    private final ComboBox<String> cmbModo = new ComboBox<>(FXCollections.observableArrayList(MODOS));
    private final Spinner<Integer> spMeses = new Spinner<>(0, ReglasFlujo.MAX_MESES_PROMEDIO, 6);
    private int idEscenario;
    private String huellaEscenario = "";
    private boolean regresando;

    // ------------------------------------------------------------------ catálogos y fichas
    private Catalogos k = new Catalogos(List.of(), List.of(), List.of(), List.of(), List.of());
    private final ObservableList<Concepto> conceptos = FXCollections.observableArrayList();
    private final ObservableList<Opcion> unidades = FXCollections.observableArrayList();
    private final ObservableList<Opcion> cultivosReales = FXCollections.observableArrayList();
    private final ObservableList<Opcion> lotes = FXCollections.observableArrayList();
    private final ObservableList<Opcion> plantillas = FXCollections.observableArrayList();

    private final TablaFX<FilaFlujo> tblResultado = new TablaFX<>();
    private final HBox tarjetas = new HBox(10);
    private final TablaFX<Movimiento> tblMov = new TablaFX<>();
    /** Renglones quitados (como estaban al leerse), pendientes de grabar. */
    private final List<MovimientoManual> movsQuitados = new ArrayList<>();
    private final TablaFX<Cosecha> tblCos = new TablaFX<>();
    private final Label lblCosechas = new Label();
    private final TablaFX<Siembra> tblSie = new TablaFX<>();
    private final List<SiembraPlaneada> siembrasQuitadas = new ArrayList<>();
    // Cambios pendientes por parte (marcan el título de la ficha y habilitan su «Guardar»)
    private final BooleanProperty pendEsc = new SimpleBooleanProperty();
    private final BooleanProperty pendMov = new SimpleBooleanProperty();
    private final BooleanProperty pendCos = new SimpleBooleanProperty();
    private final BooleanProperty pendSie = new SimpleBooleanProperty();
    private TabPane fichas;
    private Tab tabMov;
    private Tab tabCos;
    private Tab tabSie;
    private TitledPane plegable;
    private final TablaFX<InterpretacionIA> tblIA = new TablaFX<>();
    private final TextArea txtIA = new TextArea();
    private final Label lblIA = new Label();

    FlujoPantalla(OpcionesFlujo opciones) {
        this.opciones = opciones;
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1420, 900);
        FontIcon icono = new FontIcon("mdi2c-cash-multiple");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Flujo de efectivo");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Gastos reales hasta el corte, gasto estimado después, cosechas y otros movimientos: "
                + "el saldo de caja por periodo.");
        sub.getStyleClass().add("text-muted");
        Label empresa = new Label(opciones.razonSocial() == null ? "" : "Empresa: " + opciones.razonSocial());
        empresa.getStyleClass().add("text-muted");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub), hueco, empresa);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 8, 0));
        raiz.setTop(new VBox(6, cabeza, escenario()));

        tabMov = tab(MOV, "mdi2s-swap-vertical", fichaMovimientos());
        tabCos = tab(COS, "mdi2f-fruit-pineapple", fichaCosechas());
        tabSie = tab(SIE, "mdi2s-sprout", fichaSiembras());
        fichas = new TabPane(
                tab("Resultado del flujo", "mdi2t-table-large", fichaResultado()),
                tabMov, tabCos, tabSie,
                tab("Interpretaciones IA", "mdi2r-robot-outline", fichaIA()));
        vigilar(tblMov, Movimiento::propiedades);
        vigilar(tblCos, Cosecha::propiedades);
        vigilar(tblSie, Siembra::propiedades);
        // Ctrl+S: guarda la ficha a la vista (en Resultado e Interpretaciones, el escenario)
        javafx.scene.input.KeyCombination ctrlS = new javafx.scene.input.KeyCodeCombination(
                javafx.scene.input.KeyCode.S, javafx.scene.input.KeyCombination.SHORTCUT_DOWN);
        raiz.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (ctrlS.match(e)) {
                e.consume();
                guardarFichaActiva();
            }
        });
        BorderPane.setMargin(fichas, new Insets(8, 0, 0, 0));
        raiz.setCenter(fichas);
        raiz.setBottom(pie());
    }

    private static final String MOV = "Otros movimientos";
    private static final String COS = "Cosechas estimadas";
    private static final String SIE = "Siembras planificadas";
    private static final String DATOS = "Datos del escenario";

    private static Tab tab(String texto, String icono, Node contenido) {
        Tab t = new Tab(texto, contenido);
        t.setGraphic(new FontIcon(icono));
        t.setClosable(false);
        return t;
    }

    private Node escenario() {
        cmbEscenario.setPromptText(SELECCIONE.nombre());
        conEscenario.addListener((o, a, si) -> cmbEscenario.setPromptText(si ? "(escenario nuevo, sin guardar)"
                : SELECCIONE.nombre()));
        cmbEscenario.setPrefWidth(280);
        cmbEscenario.valueProperty().addListener((o, antes, ahora) -> {
            if (regresando || ahora == null) {
                return;
            }
            Runnable volver = () -> regresar(() -> cmbEscenario.setValue(antes));
            if (ahora.id() == 0) {
                if (conEscenario.get()) {
                    siSinCambios(this::sinEscenario, volver);
                }
            } else if (ahora.id() != idEscenario || !conEscenario.get()) {
                siSinCambios(() -> cargarEscenario(ahora.id()), volver);
            }
        });
        txtNombre.setPrefColumnCount(22);
        FormatosFX.aplicar(txtNombre, FormatosFX.texto(100, false));
        FormatosFX.aplicar(txtMoneda, FormatosFX.texto(5, true));
        txtMoneda.setPrefColumnCount(5);
        FormatosFX.aplicar(txtSaldo, FormatosFX.decimal(2, true));
        txtSaldo.setPrefColumnCount(12);
        txtSaldo.setAlignment(Pos.CENTER_RIGHT);
        spMeses.setPrefWidth(80);
        spMeses.setEditable(true);
        spMeses.setTooltip(new Tooltip("Meses hacia atrás desde el corte con los que se promedia el gasto distribuible "
                + "(overhead estimado). 0 = no estimar overhead. Las actividades son estacionales: una ventana corta "
                + "refleja la temporada en curso y una larga la suaviza."));
        cmbModo.setTooltip(new Tooltip("Cómo se estima el gasto del cultivo después del corte real."));
        cmbUnidad.setTooltip(new Tooltip("Unidad de venta que heredan las melgas nuevas al sincronizar."));
        cmbCultivo.setPrefWidth(200);
        cmbModo.setPrefWidth(300);
        cmbUnidad.setPrefWidth(200);
        Button corte = new Button("Última captura", new FontIcon("mdi2c-calendar-search"));
        corte.setTooltip(new Tooltip("Poner como corte la última fecha con gasto capturado del cultivo (mano de obra, "
                + "insumos aplicados o distribuibles)."));
        corte.setOnAction(e -> proponerCorte(true));
        corte.setMinWidth(Region.USE_PREF_SIZE);
        Button plantillasBtn = new Button("Plantillas…", new FontIcon("mdi2c-clipboard-list-outline"));
        plantillasBtn.setTooltip(new Tooltip("Abrir el catálogo de plantillas de protocolo"));
        plantillasBtn.setOnAction(e -> anfitrion(w -> opciones.anfitrion().plantillas(w,
                () -> javafx.application.Platform.runLater(this::generarSiGuardado))));
        Button protocolo = new Button("Protocolo por cultivo…", new FontIcon("mdi2s-source-branch"));
        protocolo.setTooltip(new Tooltip("Qué plantilla de protocolo aplica a cada cultivo en este escenario"));
        protocolo.setOnAction(e -> DialogosFlujo.protocolos(this));
        protocolo.disableProperty().bind(guardado.not().or(ocupado));
        plantillasBtn.setVisible(opciones.anfitrion() != null);
        plantillasBtn.setManaged(opciones.anfitrion() != null);

        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(6);
        int f = 0;
        campo(g, 0, f, "Cultivo", cmbCultivo);
        campo(g, 2, f, "Periodicidad", cmbPeriodicidad);
        campo(g, 4, f, "Moneda", txtMoneda);
        campo(g, 6, f, "Unidad de venta", cmbUnidad);
        f++;
        campo(g, 0, f, "Desde *", dpDesde);
        campo(g, 2, f, "Hasta *", dpHasta);
        campo(g, 4, f, "Corte real", new HBox(6, dpCorte, corte));
        campo(g, 6, f, "Saldo inicial", txtSaldo);
        f++;
        campo(g, 0, f, "Proyección futura", cmbModo);
        campo(g, 2, f, "Meses promedio", spMeses);
        HBox botones = new HBox(6, plantillasBtn, protocolo);
        g.add(botones, 4, f, 4, 1);
        plegable = new TitledPane(DATOS, g);
        plegable.setAnimated(false);
        g.disableProperty().bind(conEscenario.not());
        txtNombre.disableProperty().bind(conEscenario.not());

        Label lEsc = new Label("Escenario");
        lEsc.getStyleClass().add("etiqueta-campo");
        Label lNom = new Label("Nombre *");
        lNom.getStyleClass().add("etiqueta-campo");
        Button guardarEsc = new Button("Guardar escenario", new FontIcon("mdi2c-content-save-outline"));
        guardarEsc.getStyleClass().add("accent");
        guardarEsc.setTooltip(new Tooltip("Graba los datos del escenario (nombre, fechas, corte, saldo, proyección). "
                + "Cada ficha tiene su propio «Guardar»."));
        guardarEsc.disableProperty().bind(pendEsc.not().or(ocupado));
        guardarEsc.setOnAction(e -> guardarEscenario(null));
        HBox fila = new HBox(8, lEsc, cmbEscenario, lNom, txtNombre, guardarEsc);
        fila.setAlignment(Pos.CENTER_LEFT);
        for (javafx.beans.Observable o : List.of(txtNombre.textProperty(), cmbCultivo.valueProperty(),
                cmbPeriodicidad.valueProperty(), txtMoneda.textProperty(), cmbUnidad.valueProperty(),
                dpDesde.valueProperty(), dpHasta.valueProperty(), dpCorte.valueProperty(), txtSaldo.textProperty(),
                cmbModo.valueProperty(), spMeses.valueProperty())) {
            o.addListener(x -> refrescarPendientes());
        }
        return new VBox(6, fila, plegable);
    }

    private static void campo(GridPane g, int col, int fila, String texto, Node control) {
        Label l = new Label(texto);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        g.add(l, col, fila);
        g.add(control, col + 1, fila);
    }

    private Node pie() {
        Button sincronizar = new Button("Sincronizar cosechas", new FontIcon("mdi2s-sync"));
        sincronizar.setTooltip(new Tooltip("Trae al escenario las melgas no cosechadas con su fecha de cosecha "
                + "proyectada; conserva lo capturado"));
        sincronizar.setOnAction(e -> siSinCambios(this::sincronizar, null));
        Button generar = new Button("Generar flujo", new FontIcon("mdi2c-calculator-variant-outline"));
        generar.setOnAction(e -> siSinCambios(this::generar, null));
        Button pdf = new Button("PDF…", new FontIcon("mdi2f-file-pdf-box"));
        pdf.setOnAction(e -> siSinCambios(() -> DialogosFlujo.partesPdf(this, PARTES, elegidas -> anfitrion(
                w -> opciones.anfitrion().pdf(w, idEscenario, elegidas))), null));
        Button excel = new Button("Excel…", new FontIcon("mdi2m-microsoft-excel"));
        excel.setOnAction(e -> siSinCambios(() -> anfitrion(w -> opciones.anfitrion().excel(w, idEscenario)), null));
        for (Button b : List.of(sincronizar, generar, pdf, excel)) {
            b.disableProperty().bind(guardado.not().or(ocupado));
        }
        pdf.setVisible(opciones.anfitrion() != null);
        pdf.setManaged(opciones.anfitrion() != null);
        excel.setVisible(opciones.anfitrion() != null);
        excel.setManaged(opciones.anfitrion() != null);

        BarraAccionesFX barra = new BarraAccionesFX();
        barra.getNuevo().setTooltip(new Tooltip("Nuevo escenario (Ctrl+N)"));
        barra.getBorrar().setText("Eliminar escenario");
        BarraAccionesFX.ocultar(barra.getGuardar());   // cada parte tiene su «Guardar» (Ctrl+S: la ficha a la vista)
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.borrarHabilitadoProperty().bind(guardado.and(ocupado.not()));
        barra.setOnNuevo(() -> siSinCambios(this::nuevoEscenario, null));
        barra.setOnBorrar(this::eliminarEscenario);
        barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));

        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        trabajando.ocupadoProperty().bind(ocupado);
        HBox pie = new HBox(8, sincronizar, generar, pdf, excel, trabajando, hueco, barra);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        return pie;
    }

    // ------------------------------------------------------------------ ficha Resultado

    private Node fichaResultado() {
        tblResultado.columnaEntero("#", f -> tblResultado.getItems().indexOf(f) + 1).setMaxWidth(50);
        tblResultado.columnaTexto("Periodo", f -> f.inicio == null ? "" : f.inicio.format(FECHA));
        dinero("Ing. cosecha", f -> f.ingresoCosecha, false);
        dinero("Otros ing.", f -> f.otrosIngresos, false);
        tblResultado.columnaTexto("Gasto directo", f -> DINERO.format(f.gastoDirecto) + (f.gastoProyectado ? " *" : ""))
                .getStyleClass().add("alinear-derecha");
        tblResultado.columnaTexto("Distribuibles", f -> DINERO.format(f.gastoDistribuible) + (f.gastoProyectado ? " *" : ""))
                .getStyleClass().add("alinear-derecha");
        dinero("Otros gastos", f -> f.otrosGastos, false);
        dinero("Flujo neto", f -> f.flujoNeto, true);
        dinero("Saldo acum.", f -> f.saldoAcumulado, true);
        tblResultado.setMensajeVacio("Guarde el escenario para ver su flujo.");
        tblResultado.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Label nota = new Label("* = gasto estimado (después del corte): directo por plantilla de protocolo, distribuibles "
                + "por promedio semanal. En rojo, flujo o saldo negativo. El # coincide con el eje del gráfico de saldo.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        VBox v = new VBox(8, tarjetas, tblResultado, nota);
        VBox.setVgrow(tblResultado, Priority.ALWAYS);
        v.setPadding(new Insets(8));
        return v;
    }

    private void dinero(String titulo, Function<FilaFlujo, Double> valor, boolean rojoSiNegativo) {
        TableColumn<FilaFlujo, String> c = tblResultado.columnaTexto(titulo, f -> DINERO.format(valor.apply(f)));
        c.getStyleClass().add("alinear-derecha");
        if (rojoSiNegativo) {
            c.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String s, boolean vacio) {
                    super.updateItem(s, vacio);
                    setText(vacio ? null : s);
                    getStyleClass().remove("revision-error");
                    if (!vacio && s != null && s.startsWith("-")) {
                        getStyleClass().add("revision-error");
                    }
                }
            });
        }
    }

    private void mostrarResultado(FlujoEfectivoServicio.Resultado r) {
        tarjetas.getChildren().clear();
        if (r == null || r.flujo == null) {
            tblResultado.setDatos(List.of());
            return;
        }
        tblResultado.setDatos(r.flujo);
        ContextoFlujoIA.Metricas m = ContextoFlujoIA.calcular(r);
        String moneda = m.moneda == null ? "" : " " + m.moneda;
        tarjetas.getChildren().addAll(
                tarjeta("Saldo inicial", DINERO.format(m.saldoInicial), null, m.saldoInicial < 0),
                tarjeta("Entradas", DINERO.format(m.totalEntradas), "cosechas y otros ingresos", false),
                tarjeta("Salidas", DINERO.format(m.totalSalidas), "gasto del cultivo y otros gastos", false),
                tarjeta("Saldo final", DINERO.format(m.saldoFinal), moneda.trim(), m.saldoFinal < 0),
                tarjeta("Saldo mínimo", DINERO.format(m.valle),
                        m.valleFecha == null ? null : "periodo del " + m.valleFecha.format(FECHA), m.valle < 0),
                tarjeta("Caja negativa", m.primerNegativo == null ? "Nunca" : "Desde " + m.primerNegativo.format(FECHA),
                        m.primerNegativo == null ? "el saldo no baja de cero"
                                : m.periodosNegativos + (m.periodosNegativos == 1 ? " periodo" : " periodos")
                                + " · capital de trabajo " + DINERO.format(m.capitalTrabajoPico),
                        m.primerNegativo != null));
    }

    private static Node tarjeta(String titulo, String valor, String detalle, boolean negativo) {
        Label t = new Label(titulo);
        t.getStyleClass().add("text-muted");
        Label v = new Label(valor);
        v.getStyleClass().add("cifra");
        if (negativo) {
            v.getStyleClass().add("revision-error");
        }
        VBox caja = new VBox(2, t, v);
        if (detalle != null && !detalle.isBlank()) {
            Label d = new Label(detalle);
            d.getStyleClass().add("text-muted");
            d.setWrapText(true);
            caja.getChildren().add(d);
        }
        caja.getStyleClass().addAll("tarjeta-reporte", "tarjeta-flujo");
        caja.setPadding(new Insets(8, 12, 8, 12));
        HBox.setHgrow(caja, Priority.ALWAYS);
        caja.setMaxWidth(Double.MAX_VALUE);
        return caja;
    }

    // ------------------------------------------------------------------ ficha Otros movimientos

    private Node fichaMovimientos() {
        tblMov.columnaEditableCombo("Concepto", x -> x.concepto, conceptos, c -> c.toString())
                .validar((x, v) -> v == null ? "Elija el concepto" : null);
        tblMov.columnaEditableDecimal("Monto", x -> x.monto, 2);
        tblMov.columnaEditableFecha("Fecha inicio", x -> x.fecha)
                .validar((x, v) -> v == null ? "Capture la fecha de inicio" : null);
        tblMov.columnaEditableCombo("Recurrencia", x -> x.recurrencia,
                FXCollections.observableArrayList(Recurrencia.values()), Recurrencia::name);
        tblMov.columnaEditableFecha("Fin (término)", x -> x.fin);
        tblMov.columnaCasilla("Activo", x -> x.activo);
        tblMov.setMensajeVacio("Sin otros movimientos. «Agregar» captura renta, crédito, sueldos de oficina…");
        tblMov.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Button concepto = new Button("Concepto nuevo…", new FontIcon("mdi2t-tag-plus-outline"));
        concepto.setOnAction(e -> DialogosFlujo.conceptoNuevo(this));
        Button agregar = new Button("Agregar", new FontIcon("mdi2p-plus"));
        agregar.setOnAction(e -> agregarMovimiento());
        Button quitar = new Button("Quitar", new FontIcon("mdi2m-minus"));
        quitar.disableProperty().bind(tblMov.seleccionado().isNull());
        quitar.setOnAction(e -> {
            Movimiento m = tblMov.seleccionado().get();
            if (m.original != null) {
                movsQuitados.add(m.original);
            }
            tblMov.getDatos().remove(m);
        });
        agregar.disableProperty().bind(ocupado);
        Label nota = new Label("Ingresos y gastos de la empresa que no salen de la captura de campo; valen para todos "
                + "los escenarios. Desactive lo que ya no aplique.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        Button guardarMov = botonGuardar("Guardar movimientos", pendMov.not().or(ocupado), () -> guardarMovimientos(null));
        return fichaTabla(tblMov, nota, concepto, agregar, quitar, guardarMov);
    }

    private void agregarMovimiento() {
        if (opciones.idEmpresa() <= 0) {
            DialogosFX.avisar(raiz, "Otros movimientos", "No hay empresa activa.");
            return;
        }
        if (conceptos.isEmpty()) {
            DialogosFX.avisar(raiz, "Otros movimientos", "Cree primero un concepto («Concepto nuevo…»).");
            return;
        }
        MovimientoManual m = new MovimientoManual();
        m.idEmpresa = opciones.idEmpresa();
        m.idConcepto = conceptos.get(0).id;
        m.fecha = LocalDate.now();
        m.recurrencia = Recurrencia.UNICA;
        m.activo = true;
        Movimiento fila = new Movimiento(m, conceptos);
        tblMov.getDatos().add(fila);
        tblMov.seleccionar(x -> x == fila);
    }

    // ------------------------------------------------------------------ ficha Cosechas estimadas

    private Node fichaCosechas() {
        tblCos.columnaTexto("Lote", c -> etiqueta(c.c.idLote, c.c.nombreLote));
        tblCos.columnaTexto("Melga", c -> etiqueta(c.c.idMelga, c.c.nombreMelga));
        tblCos.columnaEntero("Plantas", c -> Math.round(c.c.plantas));
        tblCos.columnaTexto("Cosecha", c -> c.c.fechaCosecha == null ? "" : c.c.fechaCosecha.format(FECHA))
                .getStyleClass().add("alinear-centro");
        // Sin refresh() al capturar: el ingreso es un enlace y se actualiza solo (refresh reconstruía las celdas a
        // media captura y se perdía lo tecleado).
        tblCos.columnaEditableCombo("Unidad", c -> c.unidad, unidades, Opcion::nombre);
        tblCos.columnaEditableDecimal("Rend./planta", c -> c.rendimiento, 2);
        tblCos.columnaEditableDecimal("Precio/unidad", c -> c.precio, 2);
        tblCos.columnaEditableDecimal("Merma %", c -> c.merma, 2)
                .validar((c, v) -> v != null && v.doubleValue() > 100 ? "La merma va de 0 a 100 %" : null);
        tblCos.columnaCasilla("Incluir", c -> c.incluir);
        tblCos.columnaCalculada("Ingreso", c -> c.ingreso, 2);
        tblCos.setMensajeVacio("Sin cosechas. Guarde el escenario y use «Sincronizar cosechas».");
        tblCos.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Button unidad = new Button("Unidad del escenario a todas", new FontIcon("mdi2f-format-paint"));
        unidad.setTooltip(new Tooltip("Pone la unidad de venta del escenario en todas las cosechas (se graba con Guardar)"));
        unidad.setOnAction(e -> {
            Opcion u = cmbUnidad.getValue();
            if (u == null || u.id() <= 0) {
                DialogosFX.avisar(raiz, "Unidad de venta", "Elija primero la unidad de venta del escenario.");
                return;
            }
            DialogosFX.confirmar(raiz, "Unidad de venta", "¿Poner «" + u.nombre() + "» en las "
                    + tblCos.getDatos().size() + " cosechas? Se graba con «Guardar».", "Aplicar", false, () -> {
                        for (Cosecha c : tblCos.getDatos()) {
                            c.unidad.set(FilasFlujo.buscar(unidades, u.id()));
                        }
                        refrescarPendientes();
                    });
        });
        unidad.disableProperty().bind(javafx.beans.binding.Bindings.isEmpty(tblCos.getDatos()));
        Button revisar = new Button("Melgas sin proyección…", new FontIcon("mdi2a-alert-circle-outline"));
        revisar.setTooltip(new Tooltip("Melgas activas no cosechadas que NO entran al flujo por falta de fecha de cosecha"));
        revisar.setOnAction(e -> DialogosFlujo.melgasSinProyeccion(this));
        lblCosechas.getStyleClass().add("text-muted");
        Button guardarCos = botonGuardar("Guardar cosechas", pendCos.not().or(ocupado).or(guardado.not()),
                () -> guardarCosechas(null));
        return fichaTabla(tblCos, lblCosechas, unidad, revisar, guardarCos);
    }

    private static String etiqueta(int id, String nombre) {
        String n = nombre == null ? "" : nombre.trim();
        return "(" + id + ")" + (n.isEmpty() ? "" : " " + n);
    }

    // ------------------------------------------------------------------ ficha Siembras planificadas

    private Node fichaSiembras() {
        tblSie.columnaEditableCombo("Cultivo", s -> s.cultivo, cultivosReales, Opcion::nombre)
                .validar((s, v) -> v == null ? "Elija el cultivo" : null);
        tblSie.columnaEditableCombo("Lote", s -> s.lote, lotes, Opcion::nombre);
        tblSie.columnaEditableTexto("Melga", s -> s.identificacion, 45, true);
        tblSie.columnaEditableDecimal("Superficie", s -> s.superficie, 2);
        tblSie.columnaEditableEntero("Plantas", s -> s.plantas);
        tblSie.columnaEditableFecha("Siembra", s -> s.siembra)
                .validar((s, v) -> v == null ? "Capture la fecha de siembra" : null);
        tblSie.columnaEditableFecha("Inducción", s -> s.induccion)
                .validar((s, v) -> v != null && s.siembra.get() != null && v.isBefore(s.siembra.get())
                        ? "La inducción no puede ser anterior a la siembra" : null);
        tblSie.columnaEditableCombo("Unidad", s -> s.unidad, unidades, Opcion::nombre);
        tblSie.columnaEditableDecimal("Rend./planta", s -> s.rendimiento, 2);
        tblSie.columnaEditableDecimal("Precio/unidad", s -> s.precio, 2);
        tblSie.columnaEditableDecimal("Merma %", s -> s.merma, 2)
                .validar((s, v) -> v != null && v.doubleValue() > 100 ? "La merma va de 0 a 100 %" : null);
        tblSie.columnaCasilla("Incluir", s -> s.incluir);
        tblSie.columnaEditableCombo("Plantilla", s -> s.protocolo, plantillas, Opcion::nombre);
        tblSie.setMensajeVacio("Sin siembras planificadas en este escenario.");
        Button agregar = new Button("Agregar", new FontIcon("mdi2p-plus"));
        agregar.setOnAction(e -> agregarSiembra());
        agregar.disableProperty().bind(ocupado.or(conEscenario.not()));
        Button quitar = new Button("Quitar", new FontIcon("mdi2m-minus"));
        quitar.disableProperty().bind(tblSie.seleccionado().isNull());
        quitar.setOnAction(e -> {
            Siembra s = tblSie.seleccionado().get();
            if (s.original != null) {
                siembrasQuitadas.add(s.original);
            }
            tblSie.getDatos().remove(s);
        });
        Label nota = new Label("Áreas a sembrar en el periodo: generan gasto desde la siembra (DDS negativos = "
                + "pre-siembra) e ingreso a la inducción + DDTIF.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        Button guardarSie = botonGuardar("Guardar siembras", pendSie.not().or(ocupado).or(conEscenario.not()),
                () -> guardarSiembras(null));
        return fichaTabla(tblSie, nota, agregar, quitar, guardarSie);
    }

    private void agregarSiembra() {
        Opcion cultivo = cmbCultivo.getValue() != null && cmbCultivo.getValue().id() > 0 ? cmbCultivo.getValue()
                : cultivosReales.isEmpty() ? null : cultivosReales.get(0);
        SiembraPlaneada s = new SiembraPlaneada();
        s.idEscenario = idEscenario;
        s.idCultivo = cultivo == null ? 0 : cultivo.id();
        s.fechaSiembra = LocalDate.now();
        s.idUnidadCosecha = cmbUnidad.getValue() == null ? 0 : cmbUnidad.getValue().id();
        s.incluir = true;
        int idCultivo = s.idCultivo;
        int esc = idEscenario;
        if (esc <= 0) {
            anadirSiembra(s);
            return;
        }
        // Hereda la plantilla que el escenario tenga asignada a ese cultivo (editable por fila).
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                Integer p = FlujoEfectivoDAO.listarAsignaciones(esc, c).get(idCultivo);
                return p == null ? 0 : p;
            }
        }, p -> {
            s.idProtocolo = p;
            anadirSiembra(s);
        }, "agregar la siembra");
    }

    private void anadirSiembra(SiembraPlaneada s) {
        Siembra fila = new Siembra(s, k);
        tblSie.getDatos().add(fila);
        tblSie.seleccionar(x -> x == fila);
    }

    // ------------------------------------------------------------------ ficha Interpretaciones IA

    private Node fichaIA() {
        tblIA.columnaTexto("Fecha", i -> i.fecha == null ? "" : i.fecha.format(FECHA_HORA));
        tblIA.columnaTexto("Modelo", i -> i.modelo == null ? "" : i.modelo);
        tblIA.columnaTexto("Verificación", i -> i.verificacionEstado == null ? "" : i.verificacionEstado);
        tblIA.columnaTexto("En reporte", i -> i.seleccionada ? "✓" : "").getStyleClass().add("alinear-centro");
        tblIA.setMensajeVacio("Aún no hay interpretaciones de este escenario. Use «Generar nueva».");
        tblIA.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tblIA.seleccionado().addListener((o, a, i) -> {
            txtIA.setText(i == null ? "" : i.interpretacion);
            txtIA.positionCaret(0);
        });
        txtIA.setEditable(false);
        txtIA.setWrapText(true);
        SplitPane split = new SplitPane(tblIA, txtIA);
        split.setOrientation(javafx.geometry.Orientation.VERTICAL);
        DivisorFX.recordar(split, "flujo.ia", 0.35);
        Button nueva = new Button("Generar nueva", new FontIcon("mdi2r-robot-outline"));
        nueva.getStyleClass().add("accent");
        nueva.disableProperty().bind(guardado.not().or(ocupado));
        nueva.setOnAction(e -> siSinCambios(this::generarIA, null));
        Button usar = new Button("Usar en reporte", new FontIcon("mdi2c-check"));
        usar.disableProperty().bind(tblIA.seleccionado().isNull().or(ocupado));
        usar.setOnAction(e -> {
            InterpretacionIA i = tblIA.seleccionado().get();
            int esc = idEscenario;
            ejecutar(() -> {
                try (Connection c = ProveedorConexion.POOL.abrir()) {
                    FlujoEfectivoDAO.marcarInterpretacionSeleccionada(i.id, esc, c);
                }
                return i.id;
            }, this::cargarInterpretaciones, "marcar la interpretación");
        });
        Button eliminar = new Button("Eliminar", new FontIcon("mdi2d-delete-outline"));
        eliminar.disableProperty().bind(tblIA.seleccionado().isNull().or(ocupado));
        eliminar.setOnAction(e -> {
            InterpretacionIA i = tblIA.seleccionado().get();
            DialogosFX.confirmar(raiz, "Eliminar interpretación", "¿Eliminar del historial la interpretación del "
                    + (i.fecha == null ? "?" : i.fecha.format(FECHA_HORA) + "?"), "Eliminar", true,
                    () -> ejecutar(() -> {
                        try (Connection c = ProveedorConexion.POOL.abrir()) {
                            FlujoEfectivoDAO.eliminarInterpretacionIA(i.id, c);
                        }
                        return 0;
                    }, x -> cargarInterpretaciones(0), "eliminar la interpretación"));
        });
        nueva.setVisible(opciones.anfitrion() != null);
        nueva.setManaged(opciones.anfitrion() != null);
        lblIA.getStyleClass().add("text-muted");
        return fichaTabla(split, lblIA, nueva, usar, eliminar);
    }

    private void generarIA() {
        if (!opciones.anfitrion().iaHabilitada()) {
            DialogosFX.avisar(raiz, "Asesor financiero IA", "La IA está deshabilitada. Actívela y configúrela en "
                    + "Configuración de IA.");
            return;
        }
        String cultivo = cmbCultivo.getValue() == null ? "" : cmbCultivo.getValue().nombre();
        int esc = idEscenario;
        anfitrion(w -> opciones.anfitrion().asesorIA(w, esc, cultivo,
                () -> javafx.application.Platform.runLater(() -> cargarInterpretaciones(-1))));
    }

    /** {@code seleccionar}: id a dejar elegido; 0 = la marcada para el reporte (o la primera); -1 = la más reciente. */
    private void cargarInterpretaciones(int seleccionar) {
        int esc = idEscenario;
        if (esc <= 0) {
            tblIA.setDatos(List.of());
            lblIA.setText("Guarde el escenario para ver sus interpretaciones.");
            return;
        }
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return FlujoEfectivoDAO.listarInterpretacionesIA(esc, c);
            }
        }, l -> {
            tblIA.setDatos(l);
            InterpretacionIA marcada = l.stream().filter(i -> i.seleccionada).findFirst().orElse(null);
            lblIA.setText(l.isEmpty() ? "La interpretación marcada (✓) va en el Anexo 2 del PDF."
                    : marcada != null && marcada.fecha != null
                            ? "En el reporte: la del " + marcada.fecha.format(FECHA_HORA) + "."
                            : "En el reporte: la más reciente (ninguna marcada).");
            if (l.isEmpty()) {
                return;
            }
            if (seleccionar > 0) {
                tblIA.seleccionar(i -> i.id == seleccionar);
            } else if (seleccionar == 0 && marcada != null) {
                tblIA.seleccionar(i -> i == marcada);
            } else {
                tblIA.seleccionar(i -> i == l.get(0));
            }
        }, "leer las interpretaciones");
    }

    private static Button botonGuardar(String texto, javafx.beans.value.ObservableBooleanValue deshabilitado,
            Runnable accion) {
        Button b = new Button(texto, new FontIcon("mdi2c-content-save-outline"));
        b.getStyleClass().add("accent");
        b.disableProperty().bind(deshabilitado);
        b.setOnAction(e -> accion.run());
        return b;
    }

    private Node fichaTabla(Node tabla, Label nota, Button... botones) {
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox abajo = new HBox(8);
        abajo.getChildren().add(nota);
        HBox.setHgrow(nota, Priority.ALWAYS);
        nota.setMaxWidth(Double.MAX_VALUE);
        abajo.getChildren().addAll(botones);
        abajo.setAlignment(Pos.CENTER_LEFT);
        VBox v = new VBox(8, tabla, abajo);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        v.setPadding(new Insets(8));
        return v;
    }

    // =================================================================================== carga

    void iniciar() {
        int idEmpresa = opciones.idEmpresa();
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                List<Opcion> lotesCat = new ArrayList<>();
                lotesCat.add(new Opcion(0, "(sin lote)"));
                lotesCat.addAll(FlujoEfectivoDAO.lotes(c));
                List<Opcion> plant = new ArrayList<>();
                plant.add(new Opcion(0, "(Heredar del escenario)"));
                plant.addAll(FlujoEfectivoDAO.protocolosActivos(c));
                Catalogos cat = new Catalogos(FlujoEfectivoDAO.cultivos(c), FlujoEfectivoDAO.unidadesCosecha(c),
                        lotesCat, plant, FlujoEfectivoDAO.listarConceptos(c));
                List<Opcion> escenarios = new ArrayList<>();
                for (Escenario e : FlujoEfectivoDAO.listarEscenarios(c)) {
                    escenarios.add(new Opcion(e.id, e.nombre));
                }
                List<MovimientoManual> movs = idEmpresa > 0
                        ? FlujoEfectivoDAO.listarMovimientosEmpresa(idEmpresa, false, c) : List.of();
                return new Object[]{cat, escenarios, movs};
            }
        }, r -> {
            aplicarCatalogos((Catalogos) r[0]);
            @SuppressWarnings("unchecked")
            List<Opcion> escenarios = (List<Opcion>) r[1];
            llenarEscenarios(escenarios);
            @SuppressWarnings("unchecked")
            List<MovimientoManual> movs = (List<MovimientoManual>) r[2];
            mostrarMovimientos(movs);
            sinEscenario();
        }, "abrir el flujo de efectivo");
    }

    private void aplicarCatalogos(Catalogos cat) {
        k = cat;
        conceptos.setAll(cat.conceptos());
        unidades.setAll(cat.unidades());
        cultivosReales.setAll(cat.cultivos());
        lotes.setAll(cat.lotes());
        plantillas.setAll(cat.plantillas());
        List<Opcion> cultivosCombo = new ArrayList<>();
        cultivosCombo.add(new Opcion(0, "Todos los cultivos"));
        cultivosCombo.addAll(cat.cultivos());
        Opcion cultivo = cmbCultivo.getValue();
        cmbCultivo.getItems().setAll(cultivosCombo);
        cmbCultivo.setValue(cultivo == null ? null : FilasFlujo.buscar(cultivosCombo, cultivo.id()));
        List<Opcion> unidadesCombo = new ArrayList<>();
        unidadesCombo.add(new Opcion(0, "(la del cultivo)"));
        unidadesCombo.addAll(cat.unidades());
        Opcion unidad = cmbUnidad.getValue();
        cmbUnidad.getItems().setAll(unidadesCombo);
        cmbUnidad.setValue(unidad == null ? null : FilasFlujo.buscar(unidadesCombo, unidad.id()));
    }

    void recargarConceptos(Concepto nuevo) {
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return FlujoEfectivoDAO.listarConceptos(c);
            }
        }, l -> {
            conceptos.setAll(l);
            k = new Catalogos(k.cultivos(), k.unidades(), k.lotes(), k.plantillas(), l);
            // los renglones apuntan a los objetos viejos: se reubican por id
            for (Movimiento m : tblMov.getDatos()) {
                Concepto actual = m.concepto.get();
                if (actual != null) {
                    l.stream().filter(c -> c.id == actual.id).findFirst().ifPresent(m.concepto::set);
                }
            }
            DialogosFX.notificar(raiz, "Concepto «" + nuevo.nombre + "» creado");
        }, "leer los conceptos");
    }

    private void mostrarMovimientos(List<MovimientoManual> movs) {
        List<Movimiento> filas = new ArrayList<>();
        for (MovimientoManual m : movs) {
            filas.add(new Movimiento(m, conceptos));
        }
        tblMov.setDatos(filas);
        movsQuitados.clear();
        refrescarPendientes();
    }

    /** La lista del selector, siempre encabezada por «Seleccione un escenario». */
    private void llenarEscenarios(List<Opcion> escenarios) {
        List<Opcion> l = new ArrayList<>();
        l.add(SELECCIONE);
        l.addAll(escenarios);
        regresar(() -> cmbEscenario.getItems().setAll(l));
    }

    /** Ningún escenario elegido: datos vacíos y fichas del escenario limpias (los otros movimientos sí se ven). */
    private void sinEscenario() {
        idEscenario = 0;
        guardado.set(false);
        conEscenario.set(false);
        regresar(() -> cmbEscenario.setValue(SELECCIONE));
        txtNombre.clear();
        cmbCultivo.setValue(null);
        cmbPeriodicidad.setValue(null);
        txtMoneda.clear();
        cmbUnidad.setValue(null);
        dpDesde.setValue(null);
        dpHasta.setValue(null);
        dpCorte.setValue(null);
        dpCorte.setTooltip(null);
        txtSaldo.clear();
        cmbModo.setValue(null);
        String msg = "Seleccione un escenario o cree uno con «Nuevo».";
        mostrarResultado(null);
        tblResultado.setMensajeVacio(msg);
        tblCos.setDatos(List.of());
        tblCos.setMensajeVacio(msg);
        lblCosechas.setText("");
        tblSie.setDatos(List.of());
        tblSie.setMensajeVacio(msg);
        siembrasQuitadas.clear();
        tblIA.setDatos(List.of());
        tblIA.setMensajeVacio(msg);
        lblIA.setText("");
        huellaEscenario = "";
        refrescarPendientes();
    }

    private void nuevoEscenario() {
        idEscenario = 0;
        guardado.set(false);
        conEscenario.set(true);
        regresar(() -> cmbEscenario.setValue(null));
        txtNombre.setText("Flujo " + LocalDate.now().getYear());
        cmbCultivo.setValue(cmbCultivo.getItems().isEmpty() ? null : cmbCultivo.getItems().get(0));
        cmbPeriodicidad.setValue("MENSUAL");
        txtMoneda.setText("MXN");
        cmbUnidad.setValue(cmbUnidad.getItems().isEmpty() ? null : cmbUnidad.getItems().get(0));
        dpDesde.setValue(LocalDate.now().withDayOfMonth(1));
        dpHasta.setValue(LocalDate.now().plusMonths(12));
        dpCorte.setValue(null);
        txtSaldo.setText("0.00");
        spMeses.getValueFactory().setValue(6);
        cmbModo.setValue(MODOS[2]);
        mostrarResultado(null);
        tblResultado.setMensajeVacio("Guarde el escenario para ver su flujo.");
        tblCos.setDatos(List.of());
        tblCos.setMensajeVacio("Sin cosechas. Guarde el escenario y use «Sincronizar cosechas».");
        lblCosechas.setText("Guarde el escenario y use «Sincronizar cosechas».");
        tblSie.setDatos(List.of());
        tblSie.setMensajeVacio("Sin siembras planificadas en este escenario.");
        tblIA.setMensajeVacio("Aún no hay interpretaciones de este escenario. Use «Generar nueva».");
        siembrasQuitadas.clear();
        tblIA.setDatos(List.of());
        lblIA.setText("Guarde el escenario para ver sus interpretaciones.");
        huellaEscenario = huellaEscenario();
        refrescarPendientes();
        proponerCorte(false);
    }

    /** Pone como corte la última captura de gasto del cultivo; {@code avisar}: si no hay, lo dice. */
    private void proponerCorte(boolean avisar) {
        int cultivo = cmbCultivo.getValue() == null ? 0 : cmbCultivo.getValue().id();
        boolean nuevo = idEscenario == 0;
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return FlujoEfectivoDAO.ultimaCaptura(cultivo, c);
            }
        }, cap -> {
            LocalDate u = cap.ultima();
            if (u == null) {
                if (avisar) {
                    DialogosFX.avisar(raiz, "Corte real", "No hay gasto capturado todavía: escriba la fecha de corte.");
                }
                return;
            }
            dpCorte.setValue(u);
            dpCorte.setTooltip(new Tooltip("Propuesta: última captura real (" + cap.detalle() + ")"));
            if (nuevo && !avisar) {
                huellaEscenario = huellaEscenario();   // la propuesta inicial no es un cambio del usuario
                refrescarPendientes();
            }
        }, "leer la última captura");
    }

    private void cargarEscenario(int id) {
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                Escenario e = FlujoEfectivoDAO.getEscenario(id, c);
                if (e == null) {
                    throw new ErrorNegocio("El escenario ya no existe.");
                }
                return new Object[]{e, FlujoEfectivoDAO.listarCosechas(id, c), FlujoEfectivoDAO.listarSiembras(id, c),
                    FlujoEfectivoServicio.generar(e, c)};
            }
        }, r -> {
            Escenario e = (Escenario) r[0];
            mostrarEscenario(e);
            @SuppressWarnings("unchecked")
            List<mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada> cos =
                    (List<mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada>) r[1];
            mostrarCosechas(cos);
            @SuppressWarnings("unchecked")
            List<SiembraPlaneada> sie = (List<SiembraPlaneada>) r[2];
            mostrarSiembras(sie);
            mostrarResultado((FlujoEfectivoServicio.Resultado) r[3]);
            cargarInterpretaciones(0);
            if (e.fechaCorteReal == null) {
                proponerCorte(false);
            }
        }, "abrir el escenario");
    }

    private void mostrarEscenario(Escenario e) {
        idEscenario = e.id;
        guardado.set(true);
        conEscenario.set(true);
        tblResultado.setMensajeVacio("Sin periodos: revise las fechas del escenario.");
        tblCos.setMensajeVacio("Sin cosechas. Use «Sincronizar cosechas».");
        tblSie.setMensajeVacio("Sin siembras planificadas en este escenario.");
        tblIA.setMensajeVacio("Aún no hay interpretaciones de este escenario. Use «Generar nueva».");
        regresar(() -> cmbEscenario.setValue(FilasFlujo.buscar(cmbEscenario.getItems(), e.id)));
        txtNombre.setText(e.nombre);
        cmbCultivo.setValue(FilasFlujo.buscar(cmbCultivo.getItems(), e.idCultivo));
        cmbPeriodicidad.setValue(e.periodicidad == null ? "MENSUAL" : e.periodicidad.trim().toUpperCase());
        txtMoneda.setText(e.moneda);
        cmbUnidad.setValue(FilasFlujo.buscar(cmbUnidad.getItems(), e.idUnidadCosechaDefault));
        dpDesde.setValue(e.fechaInicio);
        dpHasta.setValue(e.fechaFin);
        dpCorte.setValue(e.fechaCorteReal);
        dpCorte.setTooltip(null);
        txtSaldo.setText(String.format(Locale.ROOT, "%.2f", e.saldoInicial));
        spMeses.getValueFactory().setValue(ReglasFlujo.mesesPromedio(e.mesesPromedioDistribuible));
        int modo = 0;
        for (int i = 0; i < CODIGOS_MODO.length; i++) {
            if (CODIGOS_MODO[i].equalsIgnoreCase(e.proyeccionGastoModo)) {
                modo = i;
            }
        }
        cmbModo.setValue(MODOS[modo]);
        huellaEscenario = huellaEscenario();
        refrescarPendientes();
    }

    private void mostrarCosechas(List<mx.sicra.core.flujo.FlujoEfectivoLogica.CosechaEstimada> cos) {
        List<Cosecha> filas = new ArrayList<>();
        for (var c : cos) {
            filas.add(new Cosecha(c, unidades));
        }
        tblCos.setDatos(filas);
        refrescarPendientes();
        lblCosechas.setText(filas.isEmpty() ? "Sin cosechas: use «Sincronizar cosechas»."
                : filas.size() + (filas.size() == 1 ? " melga" : " melgas") + ". Capture unidad, rendimiento, precio "
                + "y merma; el ingreso se recalcula al momento y entra al flujo al guardar.");
    }

    private void mostrarSiembras(List<SiembraPlaneada> sie) {
        List<Siembra> filas = new ArrayList<>();
        for (SiembraPlaneada s : sie) {
            filas.add(new Siembra(s, k));
        }
        tblSie.setDatos(filas);
        siembrasQuitadas.clear();
        refrescarPendientes();
    }

    // =================================================================================== acciones

    /** Graba los datos del escenario (solo la cabecera); {@code despues} si se pudo. */
    void guardarEscenario(Runnable despues) {
        Escenario e = leerEscenario();
        try {
            ReglasFlujo.validarEscenario(e);
        } catch (ErrorNegocio ex) {
            DialogosFX.avisar(raiz, "No se puede guardar el escenario", ex.getMessage());
            return;
        }
        boolean nuevo = e.id == 0;
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                int id = FlujoEfectivoDAO.guardarEscenario(e, c);
                List<Opcion> escenarios = new ArrayList<>();
                for (Escenario x : FlujoEfectivoDAO.listarEscenarios(c)) {
                    escenarios.add(new Opcion(x.id, x.nombre));
                }
                return new Object[]{id, escenarios};
            }
        }, r -> {
            int id = (Integer) r[0];
            @SuppressWarnings("unchecked")
            List<Opcion> escenarios = (List<Opcion>) r[1];
            llenarEscenarios(escenarios);
            idEscenario = id;
            guardado.set(true);
            regresar(() -> cmbEscenario.setValue(FilasFlujo.buscar(escenarios, id)));
            huellaEscenario = huellaEscenario();
            refrescarPendientes();
            DialogosFX.notificar(raiz, "Escenario guardado");
            if (nuevo) {
                cargarInterpretaciones(0);
            }
            if (despues != null) {
                despues.run();
            } else {
                generar();
            }
        }, "guardar el escenario");
    }

    /** Graba solo los otros movimientos cambiados, agregados o quitados; {@code despues} si todo se grabó. */
    void guardarMovimientos(Runnable despues) {
        if (!tblMov.confirmarEdicion()) {
            return;
        }
        int idEmpresa = opciones.idEmpresa();
        if (idEmpresa <= 0) {
            DialogosFX.avisar(raiz, "Otros movimientos", "No hay empresa activa.");
            return;
        }
        List<Cambio<MovimientoManual>> cambios = new ArrayList<>();
        java.util.Map<MovimientoManual, Movimiento> filaDe = new java.util.IdentityHashMap<>();
        try {
            int i = 1;
            for (Movimiento m : tblMov.getDatos()) {
                if (m.cambiado()) {
                    MovimientoManual n = validado(MOV, i, m.aplicar(idEmpresa), ReglasFlujo::validarMovimiento);
                    cambios.add(new Cambio<>(m.original, n));
                    filaDe.put(n, m);
                }
                i++;
            }
        } catch (ErrorNegocio ex) {
            DialogosFX.avisar(raiz, "No se pueden guardar los otros movimientos", ex.getMessage());
            return;
        }
        List<MovimientoManual> quitar = List.copyOf(movsQuitados);
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return GuardadoFlujo.movimientos(idEmpresa, cambios, quitar, c);
            }
        }, r -> {
            for (Cambio<MovimientoManual> x : cambios) {
                if (!contiene(r.enConflicto(), x.nuevo())) {
                    filaDe.get(x.nuevo()).marcarGuardado();
                }
            }
            movsQuitados.removeIf(q -> !contiene(r.enConflicto(), q));
            List<String> nombres = new ArrayList<>();
            for (MovimientoManual m : r.enConflicto()) {
                nombres.add((m.concepto == null ? "concepto " + m.idConcepto : m.concepto)
                        + (m.fecha == null ? "" : " del " + m.fecha.format(FECHA)));
            }
            terminarGuardado(MOV, r.guardados() + r.quitados(), nombres, this::releerMovimientos, despues);
        }, "guardar los otros movimientos");
    }

    /** Graba solo las cosechas cambiadas; {@code despues} si todo se grabó. */
    void guardarCosechas(Runnable despues) {
        if (!tblCos.confirmarEdicion()) {
            return;
        }
        int esc = idEscenario;
        List<Cambio<CosechaEstimada>> cambios = new ArrayList<>();
        java.util.Map<CosechaEstimada, Cosecha> filaDe = new java.util.IdentityHashMap<>();
        try {
            int i = 1;
            for (Cosecha c : tblCos.getDatos()) {
                if (c.cambiado()) {
                    CosechaEstimada n = validado(COS, i, c.aplicar(), ReglasFlujo::validarCosecha);
                    cambios.add(new Cambio<>(c.original, n));
                    filaDe.put(n, c);
                }
                i++;
            }
        } catch (ErrorNegocio ex) {
            DialogosFX.avisar(raiz, "No se pueden guardar las cosechas", ex.getMessage());
            return;
        }
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return GuardadoFlujo.cosechas(esc, cambios, c);
            }
        }, r -> {
            for (Cambio<CosechaEstimada> x : cambios) {
                if (!contiene(r.enConflicto(), x.nuevo())) {
                    filaDe.get(x.nuevo()).marcarGuardado();
                }
            }
            List<String> nombres = new ArrayList<>();
            for (CosechaEstimada c : r.enConflicto()) {
                nombres.add("melga " + etiqueta(c.idMelga, c.nombreMelga) + " del lote " + etiqueta(c.idLote, c.nombreLote));
            }
            terminarGuardado(COS, r.guardados(), nombres, this::releerCosechas, despues);
        }, "guardar las cosechas");
    }

    /** Graba solo las siembras cambiadas, agregadas o quitadas; {@code despues} si todo se grabó. */
    void guardarSiembras(Runnable despues) {
        if (!tblSie.confirmarEdicion()) {
            return;
        }
        if (idEscenario <= 0) {   // escenario nuevo: primero el escenario, luego sus siembras
            guardarEscenario(() -> guardarSiembras(despues));
            return;
        }
        int esc = idEscenario;
        List<Cambio<SiembraPlaneada>> cambios = new ArrayList<>();
        java.util.Map<SiembraPlaneada, Siembra> filaDe = new java.util.IdentityHashMap<>();
        try {
            int i = 1;
            for (Siembra s : tblSie.getDatos()) {
                if (s.cambiado()) {
                    SiembraPlaneada n = validado(SIE, i, s.aplicar(esc), ReglasFlujo::validarSiembra);
                    cambios.add(new Cambio<>(s.original, n));
                    filaDe.put(n, s);
                }
                i++;
            }
        } catch (ErrorNegocio ex) {
            DialogosFX.avisar(raiz, "No se pueden guardar las siembras", ex.getMessage());
            return;
        }
        List<SiembraPlaneada> quitar = List.copyOf(siembrasQuitadas);
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return GuardadoFlujo.siembras(esc, cambios, quitar, c);
            }
        }, r -> {
            for (Cambio<SiembraPlaneada> x : cambios) {
                if (!contiene(r.enConflicto(), x.nuevo())) {
                    filaDe.get(x.nuevo()).marcarGuardado();
                }
            }
            siembrasQuitadas.removeIf(q -> !contiene(r.enConflicto(), q));
            List<String> nombres = new ArrayList<>();
            for (SiembraPlaneada s : r.enConflicto()) {
                nombres.add("«" + (s.identificacion == null || s.identificacion.isBlank() ? "sin nombre" : s.identificacion)
                        + "»" + (s.fechaSiembra == null ? "" : " del " + s.fechaSiembra.format(FECHA)));
            }
            terminarGuardado(SIE, r.guardados() + r.quitados(), nombres, this::releerSiembras, despues);
        }, "guardar las siembras");
    }

    /**
     * Cierre común de un guardado por ficha: avisa lo grabado y, si hubo renglones que cambiaron en otra ventana, lo
     * dice (esos NO se grabaron) y ofrece volver a leer la ficha. {@code despues} solo si no hubo conflictos.
     */
    private void terminarGuardado(String ficha, int grabados, List<String> enConflicto, Runnable releer,
            Runnable despues) {
        refrescarPendientes();
        if (enConflicto.isEmpty()) {
            DialogosFX.notificar(raiz, ficha + ": " + (grabados == 0 ? "sin cambios" : grabados
                    + (grabados == 1 ? " renglón guardado" : " renglones guardados")));
            if (despues != null) {
                despues.run();
            } else if (idEscenario > 0) {
                generar();
            }
            return;
        }
        int n = enConflicto.size();
        String lista = String.join("; ", enConflicto.subList(0, Math.min(n, 8))) + (n > 8 ? "; …" : "");
        if (idEscenario > 0) {
            generar();
        }
        DialogosFX.confirmar(raiz, "Cambiado en otra ventana", ficha + ": " + (n == 1 ? "1 renglón NO se guardó"
                : n + " renglones NO se guardaron") + " porque alguien los cambió en otra ventana después de que usted "
                + "los abrió (" + lista + "). Lo demás" + (grabados == 0 ? " no tenía cambios." : " sí se guardó.")
                + "\n\n¿Volver a leer «" + ficha + "» para ver lo que hay ahora? Se pierde lo que no se guardó en esta "
                + "ficha.", "Volver a leer", false, releer);
    }

    /** {@code l} contiene a {@code x} (el mismo objeto). */
    private static boolean contiene(List<?> l, Object x) {
        for (Object o : l) {
            if (o == x) {
                return true;
            }
        }
        return false;
    }

    private void releerMovimientos() {
        int idEmpresa = opciones.idEmpresa();
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return idEmpresa > 0 ? FlujoEfectivoDAO.listarMovimientosEmpresa(idEmpresa, false, c)
                        : List.<MovimientoManual>of();
            }
        }, this::mostrarMovimientos, "leer los otros movimientos");
    }

    private void releerCosechas() {
        int esc = idEscenario;
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return FlujoEfectivoDAO.listarCosechas(esc, c);
            }
        }, this::mostrarCosechas, "leer las cosechas");
    }

    private void releerSiembras() {
        int esc = idEscenario;
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return FlujoEfectivoDAO.listarSiembras(esc, c);
            }
        }, this::mostrarSiembras, "leer las siembras");
    }

    /** Ctrl+S: la ficha a la vista; en Resultado e Interpretaciones, el escenario. */
    private void guardarFichaActiva() {
        if (ocupado.get()) {
            return;
        }
        Tab t = fichas.getSelectionModel().getSelectedItem();
        if (t == tabMov && pendMov.get()) {
            guardarMovimientos(null);
        } else if (t == tabCos && pendCos.get() && guardado.get()) {
            guardarCosechas(null);
        } else if (t == tabSie && pendSie.get() && conEscenario.get()) {
            guardarSiembras(null);
        } else if (pendEsc.get()) {
            guardarEscenario(null);
        } else {
            DialogosFX.notificar(raiz, "No hay cambios que guardar aquí");
        }
    }

    /** Guarda, en orden, todas las partes con cambios; {@code seguir} solo si todas se grabaron sin conflictos. */
    private void guardarPendientes(Runnable seguir) {
        List<Consumer<Runnable>> pasos = new ArrayList<>();
        if (escenarioSucio() || conEscenario.get() && idEscenario == 0 && siembrasSucias()) {
            pasos.add(this::guardarEscenario);
        }
        if (movimientosSucios()) {
            pasos.add(this::guardarMovimientos);
        }
        if (cosechasSucias() && idEscenario > 0) {
            pasos.add(this::guardarCosechas);
        }
        if (siembrasSucias()) {
            pasos.add(this::guardarSiembras);
        }
        encadenar(pasos, 0, seguir);
    }

    private static void encadenar(List<Consumer<Runnable>> pasos, int i, Runnable fin) {
        if (i >= pasos.size()) {
            fin.run();
            return;
        }
        pasos.get(i).accept(() -> encadenar(pasos, i + 1, fin));
    }

    private static <T> T validado(String ficha, int fila, T valor, Consumer<T> regla) {
        try {
            regla.accept(valor);
            return valor;
        } catch (ErrorNegocio ex) {
            throw new ErrorNegocio(ficha + ", renglón " + fila + ": " + ex.getMessage());
        }
    }

    private Escenario leerEscenario() {
        Escenario e = new Escenario();
        e.id = idEscenario;
        e.nombre = txtNombre.getText() == null ? "" : txtNombre.getText().trim();
        e.idCultivo = cmbCultivo.getValue() == null ? 0 : cmbCultivo.getValue().id();
        e.periodicidad = cmbPeriodicidad.getValue() == null ? "MENSUAL" : cmbPeriodicidad.getValue();
        e.moneda = txtMoneda.getText() == null || txtMoneda.getText().isBlank() ? "MXN" : txtMoneda.getText().trim();
        e.idUnidadCosechaDefault = cmbUnidad.getValue() == null ? 0 : cmbUnidad.getValue().id();
        e.idEmpresa = opciones.idEmpresa();
        e.fechaInicio = dpDesde.getValue();
        e.fechaFin = dpHasta.getValue();
        e.fechaCorteReal = dpCorte.getValue();
        var saldo = FormatosFX.leerDecimal(txtSaldo.getText());
        e.saldoInicial = saldo == null ? 0 : saldo.doubleValue();
        Integer meses = spMeses.getValue();
        e.mesesPromedioDistribuible = meses == null ? 6 : meses;
        int modo = Math.max(0, java.util.Arrays.asList(MODOS).indexOf(cmbModo.getValue()));
        e.proyeccionGastoModo = CODIGOS_MODO[modo];
        return e;
    }

    private void eliminarEscenario() {
        String nombre = txtNombre.getText();
        int id = idEscenario;
        DialogosFX.confirmar(raiz, "Eliminar escenario", "¿Eliminar el escenario «" + nombre + "»? Se quita de la "
                + "lista; los otros movimientos de la empresa no se tocan.", "Eliminar", true, () -> ejecutar(() -> {
                    try (Connection c = ProveedorConexion.POOL.abrir()) {
                        FlujoEfectivoDAO.eliminarEscenario(id, c);
                        List<Opcion> escenarios = new ArrayList<>();
                        for (Escenario x : FlujoEfectivoDAO.listarEscenarios(c)) {
                            escenarios.add(new Opcion(x.id, x.nombre));
                        }
                        return escenarios;
                    }
                }, escenarios -> {
                    llenarEscenarios(escenarios);
                    DialogosFX.notificar(raiz, "Escenario eliminado");
                    sinEscenario();   // lo capturado en las fichas era de ese escenario: se descarta
                }, "eliminar el escenario"));
    }

    private void sincronizar() {
        int esc = idEscenario;
        int cultivo = cmbCultivo.getValue() == null ? 0 : cmbCultivo.getValue().id();
        int unidad = cmbUnidad.getValue() == null ? 0 : cmbUnidad.getValue().id();
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                int n = FlujoEfectivoDAO.sincronizarCosechas(esc, cultivo, unidad, c);
                int sin = FlujoEfectivoDAO.contarMelgasSinProyeccion(cultivo, c);
                return new int[]{n, sin};
            }
        }, r -> {
            if (r[1] > 0) {
                DialogosFX.avisar(raiz, "Cosechas sincronizadas", r[0] + " melgas sincronizadas. " + r[1]
                        + " melga(s) activa(s) NO entran al flujo por no tener fecha de cosecha proyectable: "
                        + "revíselas con «Melgas sin proyección…» en la ficha de cosechas.");
            } else {
                DialogosFX.notificar(raiz, r[0] + " melgas sincronizadas");
            }
            cargarEscenario(esc);
        }, "sincronizar las cosechas");
    }

    private void generar() {
        int esc = idEscenario;
        ejecutar(() -> {
            try (Connection c = ProveedorConexion.POOL.abrir()) {
                return FlujoEfectivoServicio.generar(esc, c);
            }
        }, this::mostrarResultado, "generar el flujo");
    }

    private void generarSiGuardado() {
        if (idEscenario > 0) {
            generar();
        }
    }

    void protocolosAsignados() {
        DialogosFX.notificar(raiz, "Protocolos asignados");
        generar();
    }

    // =================================================================================== cambios sin guardar

    void antesDeCerrar(Runnable cerrar) {
        siSinCambios(cerrar, null);
    }

    private boolean escenarioSucio() {
        return conEscenario.get() && !huellaEscenario.equals(huellaEscenario());
    }

    private boolean movimientosSucios() {
        return !movsQuitados.isEmpty() || tblMov.getDatos().stream().anyMatch(Movimiento::cambiado);
    }

    private boolean cosechasSucias() {
        return tblCos.getDatos().stream().anyMatch(Cosecha::cambiado);
    }

    private boolean siembrasSucias() {
        return !siembrasQuitadas.isEmpty() || tblSie.getDatos().stream().anyMatch(Siembra::cambiado);
    }

    /** Marca con «•» el título de cada parte con cambios sin guardar y habilita su «Guardar». */
    private void refrescarPendientes() {
        if (tabMov == null) {
            return;   // aún armando la pantalla
        }
        boolean esc = escenarioSucio();
        boolean mov = movimientosSucios();
        boolean cos = cosechasSucias();
        boolean sie = siembrasSucias();
        pendEsc.set(esc || conEscenario.get() && idEscenario == 0);
        pendMov.set(mov);
        pendCos.set(cos);
        pendSie.set(sie);
        tabMov.setText(MOV + (mov ? " •" : ""));
        tabCos.setText(COS + (cos ? " •" : ""));
        tabSie.setText(SIE + (sie ? " •" : ""));
        plegable.setText(DATOS + (esc ? " •" : ""));
    }

    /** Cualquier cambio en los renglones (o altas y bajas) actualiza las marcas de pendiente. */
    private <T> void vigilar(TablaFX<T> t, Function<T, javafx.beans.Observable[]> propiedades) {
        javafx.beans.InvalidationListener alCambiar = x -> refrescarPendientes();
        t.getDatos().addListener((javafx.collections.ListChangeListener<T>) ch -> {
            while (ch.next()) {
                for (T fila : ch.getAddedSubList()) {
                    for (javafx.beans.Observable o : propiedades.apply(fila)) {
                        o.addListener(alCambiar);
                    }
                }
            }
            refrescarPendientes();
        });
    }

    private String huellaEscenario() {
        Escenario e = leerEscenario();
        return String.join("|", e.nombre, "" + e.idCultivo, e.periodicidad, e.moneda, "" + e.idUnidadCosechaDefault,
                "" + e.fechaInicio, "" + e.fechaFin, "" + e.fechaCorteReal, String.format(Locale.ROOT, "%.2f", e.saldoInicial),
                "" + e.mesesPromedioDistribuible, e.proyeccionGastoModo);
    }

    /**
     * Si hay algo sin guardar pregunta Guardar / Descartar. Guardar graba y, si se pudo, sigue; Descartar sigue sin
     * guardar (y vuelve a leer lo guardado); Esc se queda y ejecuta {@code cancelar}.
     */
    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        tblMov.confirmarEdicion();
        tblCos.confirmarEdicion();
        tblSie.confirmarEdicion();
        List<String> que = new ArrayList<>();
        if (escenarioSucio()) {
            que.add("los datos del escenario");
        }
        if (movimientosSucios()) {
            que.add("otros movimientos");
        }
        if (cosechasSucias()) {
            que.add("cosechas estimadas");
        }
        if (siembrasSucias()) {
            que.add("siembras planificadas");
        }
        if (que.isEmpty()) {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", "Hay cambios sin guardar en " + String.join(", ", que)
                + ". «Guardar» los graba y continúa; «Descartar» continúa sin guardarlos. Esc regresa a la edición.",
                "Guardar", () -> guardarPendientes(seguir), "Descartar", true, () -> {
                    descartar();
                    seguir.run();
                }, cancelar == null ? () -> { } : cancelar);
    }

    /** Olvida lo capturado: las fichas vuelven a lo guardado (los otros movimientos se releen). */
    private void descartar() {
        boolean fichasEscenario = escenarioSucio() || cosechasSucias() || siembrasSucias();
        huellaEscenario = huellaEscenario();
        siembrasQuitadas.clear();
        if (movimientosSucios()) {
            movsQuitados.clear();
            releerMovimientos();
        }
        refrescarPendientes();
        if (fichasEscenario && idEscenario > 0) {
            int esc = idEscenario;
            javafx.application.Platform.runLater(() -> {
                if (idEscenario == esc && !ocupado.get()) {
                    cargarEscenario(esc);
                }
            });
        }
    }

    // =================================================================================== auxiliares

    int idEscenario() {
        return idEscenario;
    }

    int idCultivo() {
        return cmbCultivo.getValue() == null ? 0 : cmbCultivo.getValue().id();
    }

    String nombreCultivo(int id) {
        Opcion o = FilasFlujo.buscar(cmbCultivo.getItems(), id);
        return o == null ? "Cultivo " + id : o.nombre();
    }

    Node nodo() {
        return raiz;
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

    private void anfitrion(Consumer<java.awt.Window> accion) {
        if (opciones.anfitrion() == null) {
            DialogosFX.notificar(raiz, "No disponible en esta prueba");
            return;
        }
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    /** «guardar el escenario» → «Guardando el escenario» (para el aviso de trabajando). */
    static String gerundio(String accion) {
        if (accion == null || accion.isBlank()) {
            return "Trabajando";
        }
        int esp = accion.indexOf(' ');
        String verbo = esp < 0 ? accion : accion.substring(0, esp);
        String resto = esp < 0 ? "" : accion.substring(esp);
        String g;
        if (verbo.endsWith("eer")) {
            g = verbo.substring(0, verbo.length() - 2) + "yendo";
        } else if (verbo.endsWith("ar")) {
            g = verbo.substring(0, verbo.length() - 2) + "ando";
        } else if (verbo.endsWith("er") || verbo.endsWith("ir")) {
            g = verbo.substring(0, verbo.length() - 2) + "iendo";
        } else {
            return "Trabajando: " + accion;
        }
        return Character.toUpperCase(g.charAt(0)) + g.substring(1) + resto;
    }

    /** Trabajo de base de datos fuera del hilo de la pantalla; las reglas no cumplidas se avisan tal cual. */
    <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        trabajando.setMensaje(gerundio(accion) + "…");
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
