package mx.sicra.fx.biobalance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.biobalance.foliar.AnalisisFoliar;
import mx.sicra.core.biobalance.foliar.CampoFoliar;
import mx.sicra.core.biobalance.foliar.FoliarServicio;
import mx.sicra.core.biobalance.foliar.FoliarServicio.Fuente;
import mx.sicra.core.biobalance.foliar.FoliarServicio.LoteCiclo;
import mx.sicra.core.biobalance.foliar.FoliarServicio.Resumen;
import mx.sicra.core.biobalance.foliar.LecturaEcp;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.ComboBuscableFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * «Análisis foliar»: a la izquierda los análisis de la empresa (buscador); a la derecha la ficha (lote, fecha, etapa,
 * fuente de referencia del cultivo, macros en %, micros en ppm) y la pestaña «Extracto de peciolo (ECP)», que solo se
 * habilita con cultivos del grupo hortalizas/cucurbitáceas y lleva las lecturas del lote en su ciclo. Lo vacío vale 0.
 */
final class FoliarPantalla {

    private final OpcionesFoliar opciones;
    private final FoliarServicio servicio;
    private final BorderPane raiz = new BorderPane();
    private final TablaFX<Resumen> tabla = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final Label lblCuenta = new Label();

    private final Label lblFicha = new Label();
    private final ComboBuscableFX<LoteCiclo> cmbLote = new ComboBuscableFX<>();
    private final Label lblCultivo = new Label();
    private final DatePicker dpFecha = new DatePicker();
    private final ComboBox<String> cmbEtapa = new ComboBox<>();
    private final ComboBox<Fuente> cmbFuente = new ComboBox<>();
    private final Label lblSinFuente = new Label();
    private final TextField txtMuestra = new TextField();
    private final TextArea txtObs = new TextArea();
    private final Map<CampoFoliar, TextField> campos = new EnumMap<>(CampoFoliar.class);

    private final Tab tabEcp = new Tab("Extracto de peciolo (ECP)");
    private final TablaFX<LecturaEcp> tablaEcp = new TablaFX<>();
    private final DatePicker dpEcp = new DatePicker();
    private final TextField txtNo3 = num(), txtK = num(), txtCa = num(), txtP = num(), txtNa = num();
    private final TextField txtMetodo = new TextField(), txtObsEcp = new TextField();
    private final Button btnAgregarEcp = new Button("Agregar lectura", new FontIcon("mdi2p-plus"));
    private final Button btnQuitarEcp = new Button("Eliminar lectura", new FontIcon("mdi2d-delete-outline"));
    private final Label lblEcp = new Label();

    private final BarraAccionesFX barra = new BarraAccionesFX();
    private final Button btnImprimir = new Button("Imprimir", new FontIcon("mdi2p-printer-outline"));
    private final CheckBox chkConIA = new CheckBox("con la interpretación de IA");
    private final Button btnIA = new Button("Interpretar IA", new FontIcon("mdi2r-robot-outline"));
    private final MenuButton btnReferencias = new MenuButton("Referencias", new FontIcon("mdi2t-table-cog"));
    private final IndicadorTrabajoFX indicador = new IndicadorTrabajoFX();

    private final ObjectProperty<AnalisisFoliar> enFicha = new SimpleObjectProperty<>();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private List<LoteCiclo> todosLotes = List.of();
    private Map<Integer, List<Fuente>> fuentesPorCultivo = Map.of();
    private String firmaCargada = "";
    private boolean ajustando;
    private Resumen anterior;

    FoliarPantalla(OpcionesFoliar opciones, FoliarServicio servicio) {
        this.opciones = opciones;
        this.servicio = servicio;
        construir();
    }

    BorderPane raiz() {
        return raiz;
    }

    void iniciar() {
        ejecutar(this::leerCatalogos, c -> {
            aplicar(c);
            cargar(0);
        }, "leer los lotes");
    }

    private record Catalogos(List<LoteCiclo> lotes, Map<Integer, List<Fuente>> fuentes) {
    }

    private void aplicar(Catalogos c) {
        todosLotes = c.lotes();
        fuentesPorCultivo = c.fuentes();
    }

    /** Lotes y fuentes de referencia de cada cultivo de esos lotes (en el hilo de trabajo). */
    private Catalogos leerCatalogos() throws Exception {
        List<LoteCiclo> l = servicio.lotes(opciones.idEmpresa());
        Map<Integer, List<Fuente>> f = new HashMap<>();
        for (LoteCiclo lc : l) {
            if (!f.containsKey(lc.idCultivo())) {
                f.put(lc.idCultivo(), servicio.fuentes(lc.idCultivo()));
            }
        }
        return new Catalogos(l, f);
    }

    // ------------------------------------------------------------------ construcción

    private void construir() {
        raiz.setPadding(new Insets(12, 14, 12, 14));
        raiz.setPrefSize(1180, 760);
        FontIcon icono = new FontIcon("mdi2l-leaf");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Análisis foliar");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Resultados de laboratorio por lote y muestreo; se diagnostican con la fuente de "
                + "referencia (DOP) del cultivo.");
        sub.getStyleClass().add("text-muted");
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 10, 0));
        raiz.setTop(cabeza);

        Tab tabFicha = new Tab("Análisis foliar", construirFicha());
        tabEcp.setContent(construirEcp());
        TabPane tabs = new TabPane(tabFicha, tabEcp);
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        SplitPane split = new SplitPane(construirLista(), tabs);
        split.setOrientation(Orientation.HORIZONTAL);
        split.setDividerPositions(0.44);
        raiz.setCenter(split);

        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox pie = new HBox(8, btnImprimir, chkConIA, btnIA, btnReferencias, indicador, esp, barra);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        raiz.setBottom(pie);
        indicador.ocupadoProperty().bind(ocupado);

        barra.setOnNuevo(() -> revisarAntes(this::nuevo, () -> { }));
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);
        barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.guardarHabilitadoProperty().bind(ocupado.not().and(sucio));
        barra.borrarHabilitadoProperty().bind(ocupado.not().and(Bindings.createBooleanBinding(
                () -> enFicha.get() != null && enFicha.get().id() > 0, enFicha)));

        var guardadoLimpio = Bindings.createBooleanBinding(() -> enFicha.get() != null && enFicha.get().id() > 0
                && !sucio.get() && !ocupado.get(), enFicha, sucio, ocupado);
        btnImprimir.disableProperty().bind(guardadoLimpio.not());
        chkConIA.disableProperty().bind(guardadoLimpio.not());
        btnIA.disableProperty().bind(guardadoLimpio.not());
        btnImprimir.setTooltip(new Tooltip("Reporte DOP del análisis"));
        chkConIA.setTooltip(new Tooltip("Anexa la última interpretación de IA guardada como página final del reporte"));
        btnIA.setTooltip(new Tooltip("Interpreta con IA el análisis foliar (DOP), sin balance ni aplicaciones"));
        MenuItem refFol = new MenuItem("Fuentes y límites de referencia foliar…");
        MenuItem refEcp = new MenuItem("Referencia de ECP por etapa…");
        btnReferencias.getItems().addAll(refFol, refEcp);
        if (opciones.anfitrion() == null) {
            BarraAccionesFX.ocultar(btnImprimir);
            BarraAccionesFX.ocultar(btnIA);
            for (Node n : List.of(chkConIA, btnReferencias)) {
                n.setVisible(false);
                n.setManaged(false);
            }
        } else {
            btnImprimir.setOnAction(e -> {
                int id = enFicha.get().id();
                boolean ia = chkConIA.isSelected();
                enSwing(w -> opciones.anfitrion().imprimir(w, id, ia));
            });
            btnIA.setOnAction(e -> {
                int id = enFicha.get().id();
                enSwing(w -> opciones.anfitrion().interpretar(w, id));
            });
            refFol.setOnAction(e -> {
                LoteCiclo l = cmbLote.getValue();
                int cultivo = l == null ? 0 : l.idCultivo();
                // modal en Swing: al cerrarse, se releen las fuentes (pudo dar de alta una)
                enSwing(w -> {
                    opciones.anfitrion().referencias(w, cultivo);
                    Platform.runLater(this::recargarFuentes);
                });
            });
            refEcp.setOnAction(e -> enSwing(w -> opciones.anfitrion().referenciaEcp(w)));
        }
    }

    private Node construirLista() {
        txtBuscar.setPromptText("Buscar por folio, lote, ciclo, cultivo, muestra o etapa…");
        tabla.columnaId("Folio", Resumen::id);
        fija(tabla.columnaTexto("Fecha", r -> r.fecha() == null ? "" : SueloPantalla.FECHA.format(r.fecha())), 92);
        tabla.columnaTexto("Lote (ciclo)", r -> r.lote() + (r.ciclo().isBlank() ? "" : " (" + r.ciclo() + ")"))
                .setPrefWidth(170);
        tabla.columnaTexto("Muestra", Resumen::identificacion).setPrefWidth(90);
        tabla.columnaTexto("Etapa", Resumen::etapa).setPrefWidth(130);
        fija(tabla.columnaDecimal("N %", Resumen::n, 2), 58);
        fija(tabla.columnaDecimal("P %", Resumen::p, 2), 58);
        fija(tabla.columnaDecimal("K %", Resumen::k, 2), 58);
        tabla.filtrarCon(txtBuscar.textProperty(), r -> r.id() + " " + r.lote() + " " + r.ciclo() + " "
                + r.cultivo() + " " + r.identificacion() + " " + r.etapa() + " "
                + (r.fecha() == null ? "" : SueloPantalla.FECHA.format(r.fecha())));
        tabla.setMensajeVacio("Sin análisis foliares. Use «Nuevo» para capturar el primero.");
        lblCuenta.getStyleClass().add("text-muted");
        lblCuenta.textProperty().bind(Bindings.createStringBinding(() -> tabla.filasVisibles().get() == 1
                ? "1 análisis" : tabla.filasVisibles().get() + " análisis", tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, r) -> alElegir(r));
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox v = new VBox(8, txtBuscar, tabla, lblCuenta);
        v.setPadding(new Insets(0, 8, 0, 0));
        return v;
    }

    private Node construirFicha() {
        lblFicha.getStyleClass().add("title-4");
        cmbLote.setTexto(LoteCiclo::etiqueta);
        cmbLote.setBuscarEn(l -> l.etiqueta() + " " + l.cultivo());
        cmbLote.setPromptText("Elija el lote (y su ciclo)");
        cmbLote.setPrefWidth(300);
        lblCultivo.getStyleClass().addAll("pildora-mtto", "sin-datos");
        lblCultivo.setMinWidth(Region.USE_PREF_SIZE);
        lblCultivo.visibleProperty().bind(lblCultivo.textProperty().isNotEmpty());
        lblCultivo.managedProperty().bind(lblCultivo.visibleProperty());
        cmbLote.valueProperty().addListener((o, a, l) -> alCambiarLote(l));
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        dpFecha.valueProperty().addListener((o, a, b) -> revisarSucio());
        cmbEtapa.getItems().setAll(FoliarServicio.ETAPAS);
        cmbEtapa.setEditable(true);
        cmbEtapa.setPrefWidth(260);
        cmbEtapa.getEditor().setTextFormatter(FormatosFX.texto(FoliarServicio.MAX_ETAPA, false));
        cmbEtapa.getEditor().textProperty().addListener((o, a, b) -> revisarSucio());
        cmbFuente.setPrefWidth(300);
        cmbFuente.setPromptText("Fuente de referencia del cultivo");
        cmbFuente.valueProperty().addListener((o, a, b) -> revisarSucio());
        lblSinFuente.getStyleClass().add("aviso-bloqueo");
        lblSinFuente.setWrapText(true);
        lblSinFuente.visibleProperty().bind(lblSinFuente.textProperty().isNotEmpty());
        lblSinFuente.managedProperty().bind(lblSinFuente.visibleProperty());
        txtMuestra.setTextFormatter(FormatosFX.texto(FoliarServicio.MAX_IDENTIFICACION, false));
        txtMuestra.setPromptText("Folio o clave del laboratorio (opcional)");
        txtMuestra.textProperty().addListener((o, a, b) -> revisarSucio());
        txtObs.setPrefRowCount(3);
        txtObs.setWrapText(true);
        txtObs.setPromptText("Observaciones y recomendaciones técnicas…");
        txtObs.textProperty().addListener((o, a, b) -> revisarSucio());

        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        HBox lote = new HBox(6, cmbLote, lblCultivo);
        lote.setAlignment(Pos.CENTER_LEFT);
        g.addRow(0, SueloPantalla.etiqueta("Lote"), lote);
        g.addRow(1, SueloPantalla.etiqueta("Fecha de muestreo"), dpFecha);
        g.addRow(2, SueloPantalla.etiqueta("Etapa fenológica"), cmbEtapa);
        g.addRow(3, SueloPantalla.etiqueta("Fuente de referencia"), cmbFuente);
        g.add(lblSinFuente, 1, 4);
        g.addRow(5, SueloPantalla.etiqueta("Identificación de muestra"), txtMuestra);
        GridPane.setHgrow(txtMuestra, Priority.ALWAYS);

        VBox ficha = new VBox(10, lblFicha, g, bloque("Macronutrientes (%)", true), bloque("Micronutrientes (ppm)",
                false), titulo("Observaciones"), txtObs);
        ficha.setPadding(new Insets(10, 14, 10, 8));
        ficha.disableProperty().bind(enFicha.isNull());
        ScrollPane sp = new ScrollPane(ficha);
        sp.setFitToWidth(true);
        return sp;
    }

    private Node bloque(String titulo, boolean macros) {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        int i = 0;
        for (CampoFoliar c : CampoFoliar.values()) {
            if (c.macro() != macros) {
                continue;
            }
            TextField t = num();
            t.textProperty().addListener((o, a, b) -> revisarSucio());
            t.getStyleClass().add("valor-foliar");
            campos.put(c, t);
            g.add(SueloPantalla.etiqueta(c.etiqueta()), (i % 3) * 2, i / 3);
            g.add(t, (i % 3) * 2 + 1, i / 3);
            i++;
        }
        return new VBox(6, titulo(titulo), g);
    }

    private Node construirEcp() {
        lblEcp.setWrapText(true);
        lblEcp.getStyleClass().add("text-muted");
        tablaEcp.columnaId("Folio", LecturaEcp::id);
        fija(tablaEcp.columnaTexto("Fecha", e -> e.fecha() == null ? "" : SueloPantalla.FECHA.format(e.fecha())), 92);
        fija(tablaEcp.columnaTexto("Edad", LecturaEcp::ddsTexto), 80);
        fija(tablaEcp.columnaTexto("N-NO₃", e -> uno(e.no3n())), 70);
        fija(tablaEcp.columnaTexto("K", e -> uno(e.k())), 70);
        fija(tablaEcp.columnaTexto("Ca", e -> uno(e.ca())), 70);
        fija(tablaEcp.columnaTexto("P", e -> uno(e.p())), 70);
        fija(tablaEcp.columnaTexto("Na", e -> uno(e.na())), 70);
        tablaEcp.columnaTexto("Método", LecturaEcp::metodo).setPrefWidth(90);
        tablaEcp.columnaTexto("Observaciones", LecturaEcp::observaciones).setPrefWidth(160);
        tablaEcp.setMensajeVacio("Sin lecturas de ECP para el lote en su ciclo.");
        for (TableColumn<LecturaEcp, ?> c : tablaEcp.getColumns().subList(3, 8)) {
            c.getStyleClass().add("alinear-derecha");
        }
        FormatosFX.hastaHoy(dpEcp);
        dpEcp.setPrefWidth(140);
        txtMetodo.setTextFormatter(FormatosFX.texto(FoliarServicio.MAX_METODO, false));
        txtMetodo.setPromptText("Medidor, tira…");
        txtObsEcp.setTextFormatter(FormatosFX.texto(FoliarServicio.MAX_OBS_ECP, false));
        GridPane cap = new GridPane();
        cap.setHgap(8);
        cap.setVgap(6);
        cap.addRow(0, SueloPantalla.etiqueta("Fecha"), dpEcp, SueloPantalla.etiqueta("N-NO₃"), txtNo3,
                SueloPantalla.etiqueta("K"), txtK, SueloPantalla.etiqueta("Ca"), txtCa);
        cap.addRow(1, SueloPantalla.etiqueta("P"), txtP, SueloPantalla.etiqueta("Na"), txtNa,
                SueloPantalla.etiqueta("Método"), txtMetodo, SueloPantalla.etiqueta("Obs."), txtObsEcp);
        btnAgregarEcp.getStyleClass().add("accent");
        btnAgregarEcp.disableProperty().bind(ocupado.or(dpEcp.valueProperty().isNull()));
        btnQuitarEcp.disableProperty().bind(ocupado.or(tablaEcp.seleccionado().isNull()));
        btnAgregarEcp.setOnAction(e -> agregarEcp());
        btnQuitarEcp.setOnAction(e -> quitarEcp());
        HBox botones = new HBox(8, btnAgregarEcp, btnQuitarEcp);
        botones.setAlignment(Pos.CENTER_RIGHT);
        VBox.setVgrow(tablaEcp, Priority.ALWAYS);
        VBox v = new VBox(8, lblEcp, tablaEcp, cap, botones);
        v.setPadding(new Insets(10));
        tabEcp.setDisable(true);
        return v;
    }

    private static TextField num() {
        TextField t = new TextField();
        t.setTextFormatter(FormatosFX.decimal(2, false));
        t.setPrefWidth(100);
        t.setMinWidth(85);
        t.getStyleClass().add("alinear-derecha");
        return t;
    }

    private static String uno(Double v) {
        return v == null ? "—" : String.format(Locale.US, "%,.1f", v);
    }

    private static Label titulo(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("text-bold");
        l.setPadding(new Insets(6, 0, 0, 0));
        return l;
    }

    private static <S, T> void fija(TableColumn<S, T> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    // ------------------------------------------------------------------ lote, fuentes y ECP

    /** Lotes del combo: los activos y, si la ficha es de un lote inactivo, ese también. */
    private void opcionesLote(int idLoteFicha) {
        List<LoteCiclo> l = new ArrayList<>();
        for (LoteCiclo lc : todosLotes) {
            if (lc.activo() || lc.idLote() == idLoteFicha) {
                l.add(lc);
            }
        }
        cmbLote.setOpciones(l);
    }

    private void alCambiarLote(LoteCiclo l) {
        lblCultivo.setText(l == null ? "" : l.cultivo());
        Fuente antes = cmbFuente.getValue();
        List<Fuente> f = l == null ? List.of() : fuentesPorCultivo.getOrDefault(l.idCultivo(), List.of());
        boolean aj = ajustando;
        ajustando = true;
        try {
            cmbFuente.getItems().setAll(f);
            Fuente sel = null;
            for (Fuente x : f) {
                if (antes != null && x.id() == antes.id()) {
                    sel = x;
                }
            }
            cmbFuente.setValue(sel != null ? sel : f.isEmpty() ? null : f.get(0));
        } finally {
            ajustando = aj;
        }
        lblSinFuente.setText(l != null && f.isEmpty() ? "El cultivo " + l.cultivo() + " no tiene fuentes de "
                + "referencia foliar: configúrelas en Referencias → Fuentes y límites para poder guardar." : "");
        revisarSucio();
        refrescarEcp();
    }

    private void recargarFuentes() {
        ejecutar(this::leerCatalogos, c -> {
            aplicar(c);
            alCambiarLote(cmbLote.getValue());
        }, "leer las fuentes de referencia");
    }

    private void refrescarEcp() {
        LoteCiclo l = cmbLote.getValue();
        boolean aplica = l != null && l.aplicaEcp();
        tabEcp.setDisable(!aplica);
        tabEcp.setTooltip(aplica ? null : new Tooltip("El ECP aplica solo a hortalizas y cucurbitáceas"));
        if (!aplica) {
            tablaEcp.setDatos(List.of());
            lblEcp.setText("");
            if (tabEcp.isSelected()) {
                tabEcp.getTabPane().getSelectionModel().select(0);
            }
            return;
        }
        lblEcp.setText("Extracto de peciolo (savia) de " + l.etiqueta() + ", en ppm. La edad (DDS) se calcula contra "
                + "la siembra del lote (en hortalizas trasplantadas, capture ahí la fecha de TRASPLANTE). Se anexan a "
                + "la interpretación de IA como refuerzo de N y K.");
        ejecutar(() -> servicio.lecturasEcp(l.idLote(), l.idCiclo()), tablaEcp::setDatos, "leer las lecturas de ECP");
    }

    private static Double leer(TextField t) {
        BigDecimal d = FormatosFX.leerDecimal(t.getText());
        return d == null ? null : d.doubleValue();
    }

    private void agregarEcp() {
        LoteCiclo l = cmbLote.getValue();
        if (l == null) {
            return;
        }
        LecturaEcp e = new LecturaEcp(0, l.idLote(), l.idCiclo(), dpEcp.getValue(), null, leer(txtNo3), leer(txtK),
                leer(txtCa), leer(txtP), leer(txtNa), txtMetodo.getText(), txtObsEcp.getText());
        ejecutar(() -> servicio.agregarEcp(e), id -> {
            for (TextField t : List.of(txtNo3, txtK, txtCa, txtP, txtNa, txtObsEcp)) {
                t.clear();
            }
            DialogosFX.notificar(raiz, "Lectura de ECP registrada");
            refrescarEcp();
        }, "registrar la lectura");
    }

    private void quitarEcp() {
        LecturaEcp e = tablaEcp.seleccionado().get();
        DialogosFX.confirmar(raiz, "Eliminar lectura", "¿Eliminar la lectura de ECP del "
                + (e.fecha() == null ? "" : SueloPantalla.FECHA.format(e.fecha())) + "?", "Eliminar", true,
                () -> ejecutar(() -> {
                    servicio.eliminarEcp(e.id());
                    return 0;
                }, x -> {
                    DialogosFX.notificar(raiz, "Lectura eliminada");
                    refrescarEcp();
                }, "eliminar la lectura"));
    }

    // ------------------------------------------------------------------ formulario

    private Map<CampoFoliar, Double> valores() {
        Map<CampoFoliar, Double> v = new EnumMap<>(CampoFoliar.class);
        campos.forEach((c, t) -> {
            Double d = leer(t);
            v.put(c, d == null ? 0d : d);
        });
        return v;
    }

    AnalisisFoliar leerFicha() {
        AnalisisFoliar base = enFicha.get();
        LoteCiclo l = cmbLote.getValue();
        Fuente f = cmbFuente.getValue();
        String etapa = cmbEtapa.getEditor().getText();
        return new AnalisisFoliar(base == null ? 0 : base.id(), l == null ? 0 : l.idLote(), l == null ? 0 : l.idCiclo(),
                dpFecha.getValue(), etapa, f == null ? 0 : f.id(), txtMuestra.getText(), txtObs.getText(), valores());
    }

    private static String firma(AnalisisFoliar a) {
        StringBuilder sb = new StringBuilder();
        sb.append(a.idLote()).append('|').append(a.fecha()).append('|').append(a.etapa().trim()).append('|')
                .append(a.idFuente()).append('|').append(a.identificacion().trim()).append('|')
                .append(a.observaciones().trim());
        for (CampoFoliar c : CampoFoliar.values()) {
            sb.append('|').append(String.format(Locale.US, "%.2f", a.valor(c)));
        }
        return sb.toString();
    }

    private void revisarSucio() {
        if (ajustando) {
            return;
        }
        sucio.set(enFicha.get() != null && !firma(leerFicha()).equals(firmaCargada));
    }

    private void mostrar(AnalisisFoliar a) {
        ajustando = true;
        try {
            enFicha.set(a);
            opcionesLote(a == null ? 0 : a.idLote());
            if (a == null) {
                lblFicha.setText("Elija un análisis o use «Nuevo»");
                cmbLote.setValue(null);
                dpFecha.setValue(null);
                cmbEtapa.getEditor().clear();
                cmbEtapa.setValue(null);
                txtMuestra.clear();
                txtObs.clear();
                campos.values().forEach(TextField::clear);
            } else {
                lblFicha.setText(a.id() > 0 ? "Análisis " + a.id() : "Nuevo análisis");
                cmbLote.setValue(cmbLote.getOpciones().stream().filter(l -> l.idLote() == a.idLote()).findFirst()
                        .orElse(null));
                // la fuente guardada (si es del cultivo); si no, alCambiarLote dejó la primera
                for (Fuente f : cmbFuente.getItems()) {
                    if (f.id() == a.idFuente()) {
                        cmbFuente.setValue(f);
                    }
                }
                dpFecha.setValue(a.fecha());
                cmbEtapa.setValue(a.etapa());
                cmbEtapa.getEditor().setText(a.etapa());
                txtMuestra.setText(a.identificacion());
                txtObs.setText(a.observaciones());
                campos.forEach((c, t) -> {
                    double d = a.valor(c);
                    t.setText(d == 0 ? "" : BigDecimal.valueOf(d).setScale(2, java.math.RoundingMode.HALF_UP)
                            .toPlainString());
                });
            }
        } finally {
            ajustando = false;
        }
        // firma con lo que la ficha muestra: si la fuente guardada no es del cultivo, queda «con cambios»
        firmaCargada = a == null ? "" : firma(a);
        revisarSucio();
    }

    // ------------------------------------------------------------------ acciones

    private void cargar(int elegir) {
        ejecutar(() -> servicio.listar(opciones.idEmpresa()), l -> {
            ajustando = true;
            try {
                tabla.setDatos(l);
                if (elegir > 0) {
                    tabla.seleccionar(x -> x.id() == elegir);
                } else {
                    tabla.getSelectionModel().clearSelection();
                }
            } finally {
                ajustando = false;
            }
            // la fila elegida puede ser la que ya estaba seleccionada (no dispara el cambio): se abre aquí
            Resumen sel = tabla.seleccionado().get();
            if (elegir > 0 && sel != null && sel.id() == elegir) {
                abrir(sel);
            } else {
                anterior = null;
                mostrar(null);
            }
        }, "leer los análisis");
    }

    private void alElegir(Resumen r) {
        if (ajustando || r == null) {
            return;
        }
        if (enFicha.get() != null && enFicha.get().id() == r.id()) {
            anterior = r;
            return;
        }
        revisarAntes(() -> abrir(r), () -> {
            ajustando = true;
            try {
                if (anterior == null) {
                    tabla.getSelectionModel().clearSelection();
                } else {
                    Resumen a = anterior;
                    tabla.seleccionar(x -> x.id() == a.id());
                }
            } finally {
                ajustando = false;
            }
        });
    }

    private void abrir(Resumen r) {
        anterior = r;
        ejecutar(() -> servicio.leer(r.id()), a -> {
            if (a == null) {
                DialogosFX.avisar(raiz, "Análisis no encontrado", "El análisis " + r.id()
                        + " ya no existe (¿lo eliminó otra persona?).");
                cargar(0);
            } else {
                mostrar(a);
            }
        }, "leer el análisis");
    }

    private void nuevo() {
        ajustando = true;
        try {
            tabla.getSelectionModel().clearSelection();
        } finally {
            ajustando = false;
        }
        anterior = null;
        LoteCiclo l = cmbLote.getValue();
        int lote = l != null && l.activo() ? l.idLote() : 0;
        mostrar(new AnalisisFoliar(0, lote, 0, LocalDate.now(), FoliarServicio.ETAPAS.get(0), 0, "", "", Map.of()));
        // la ficha nueva arranca «limpia» aunque alCambiarLote haya elegido la fuente
        firmaCargada = firma(leerFicha());
        sucio.set(false);
        cmbLote.requestFocus();
    }

    private void guardar() {
        guardarY(id -> {
            DialogosFX.notificar(raiz, "Análisis guardado");
            cargar(id);
        });
    }

    private void guardarY(Consumer<Integer> despues) {
        AnalisisFoliar a = leerFicha();
        ejecutar(() -> servicio.guardar(a).id(), despues, "guardar el análisis");
    }

    private void borrar() {
        AnalisisFoliar a = enFicha.get();
        LoteCiclo l = cmbLote.getValue();
        DialogosFX.confirmar(raiz, "Eliminar análisis", "¿Eliminar el análisis foliar " + a.id() + " del "
                + (a.fecha() == null ? "" : SueloPantalla.FECHA.format(a.fecha()))
                + (l == null ? "" : " (" + l.etiqueta() + ")") + "? No se puede deshacer.", "Eliminar", true,
                () -> ejecutar(() -> {
                    servicio.eliminar(a.id());
                    return 0;
                }, x -> {
                    DialogosFX.notificar(raiz, "Análisis eliminado");
                    cargar(0);
                }, "eliminar el análisis"));
    }

    private void revisarAntes(Runnable seguir, Runnable alEsc) {
        if (!sucio.get()) {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", "El análisis en la ficha tiene cambios sin guardar. "
                + "«Guardar» los graba y continúa; «Descartar» continúa sin guardarlos. Esc regresa.", "Guardar",
                () -> guardarY(id -> {
                    sucio.set(false);
                    seguir.run();
                    refrescarLista();
                }), "Descartar", true, () -> {
                    sucio.set(false);
                    seguir.run();
                }, alEsc);
    }

    private void refrescarLista() {
        ejecutar(() -> servicio.listar(opciones.idEmpresa()), l -> {
            Resumen sel = tabla.seleccionado().get();
            ajustando = true;
            try {
                tabla.setDatos(l);
                if (sel != null) {
                    tabla.seleccionar(r -> r.id() == sel.id());
                }
            } finally {
                ajustando = false;
            }
        }, "leer los análisis");
    }

    void antesDeCerrar(Runnable cerrar) {
        revisarAntes(cerrar, () -> { });
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        ocupado.set(true);
        indicador.setMensaje(IndicadorTrabajoFX.gerundio(accion));
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(false);
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio e) {
                DialogosFX.avisar(raiz, "No se puede " + accion, e.getMessage());
            } else {
                DialogosFX.fallo(raiz, accion, error);
            }
        });
    }
}
