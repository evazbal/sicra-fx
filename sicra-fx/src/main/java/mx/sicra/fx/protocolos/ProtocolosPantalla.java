package mx.sicra.fx.protocolos;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.nutricion.Semaforo;
import mx.sicra.core.protocolos.BalanceNutrimental;
import mx.sicra.core.protocolos.DemandaAporteEtapas;
import mx.sicra.core.protocolos.DesdePrograma;
import mx.sicra.core.protocolos.EventoProtocolo;
import mx.sicra.core.protocolos.InsumoProtocolo;
import mx.sicra.core.protocolos.Protocolo;
import mx.sicra.core.protocolos.ProtocolosServicio;
import mx.sicra.core.protocolos.ProtocolosServicio.AnalisisSuelo;
import mx.sicra.core.protocolos.ProtocolosServicio.Ajustes;
import mx.sicra.core.protocolos.ProtocolosServicio.Cultivo;
import mx.sicra.core.protocolos.ProtocolosServicio.Zona;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.GraficaFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.core.tema.PaletaSiCRA;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaGraficas;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * «Plantillas de protocolo»: a la izquierda los protocolos (filtro por cultivo y buscador); a la derecha la ficha del
 * protocolo, sus eventos (por DDS; negativos = antes de la siembra) y los insumos del evento con la dosis editable en
 * la tabla. Los cálculos (semáforo, demanda vs aporte, zona, suelo, etapas) siguen en la ventana anterior.
 */
final class ProtocolosPantalla {

    private static final String[] MESES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto",
        "Septiembre", "Octubre", "Noviembre", "Diciembre"};
    private static final int FILAS_LISTA = 5;
    private static final Cultivo TODOS = new Cultivo(0, "Todos los cultivos", false);
    private static final Zona SIN_ZONA = new Zona(0, 0, "(sin zona: no hay semáforo)");
    private static final String SIN_FERTILIDAD = "(no definida)";
    private static final AnalisisSuelo SIN_ANALISIS = new AnalisisSuelo(0, null, "");
    private static final java.time.format.DateTimeFormatter DMY = java.time.format.DateTimeFormatter.ofPattern(
            "dd/MM/yyyy");

    private final OpcionesProtocolos opciones;
    private final ProtocolosServicio servicio;
    private final BorderPane raiz = new BorderPane();

    private final ComboBox<Cultivo> cmbFiltro = new ComboBox<>();
    private final TextField txtBuscar = new TextField();
    private final TablaFX<Protocolo> tabla = new TablaFX<>();
    private final Label lblCuenta = new Label();

    private final Label lblFicha = new Label();
    private final TextField txtNombre = new TextField();
    private final ComboBox<Cultivo> cmbCultivo = new ComboBox<>();
    private final ComboBox<Integer> cmbMesIni = meses(), cmbMesFin = meses();
    private final TextField txtDensidad = new TextField();
    private final TextField txtRend = new TextField();
    private final TextField txtDescripcion = new TextField();
    private final CheckBox chkActivo = new CheckBox("Activo");
    private final ComboBox<Zona> cmbZona = new ComboBox<>();
    private final ComboBox<String> cmbFertilidad = new ComboBox<>();
    private final ComboBox<AnalisisSuelo> cmbAnalisis = new ComboBox<>();

    private final TablaFX<EventoProtocolo> tablaEventos = new TablaFX<>();
    private final Button btnNuevoEv = new Button("Nuevo evento", new FontIcon("mdi2c-calendar-plus"));
    private final Button btnEditarEv = new Button("Editar", new FontIcon("mdi2p-pencil-outline"));
    private final Button btnQuitarEv = new Button("Eliminar", new FontIcon("mdi2d-delete-outline"));
    private final Button btnEtapas = new Button("Asignar etapas", new FontIcon("mdi2t-tag-check-outline"));
    private final Label lblEventos = new Label();

    private final TablaFX<FilaInsumo> tablaInsumos = new TablaFX<>();
    private final Button btnAgregarIns = new Button("Agregar insumos", new FontIcon("mdi2p-package-variant-plus"));
    private final Button btnQuitarIns = new Button("Quitar", new FontIcon("mdi2d-delete-outline"));
    private final Label lblInsumos = new Label();

    private final Label lblDemAp = new Label();
    private final Label lblDemApFuente = new Label();
    private final ComboBox<DemandaAporteEtapas.Nutriente> cmbNutriente = new ComboBox<>();
    private final Button btnRecalcular = new Button("Recalcular", new FontIcon("mdi2r-refresh"));
    private final TablaFX<FilaDemAp> tablaDemAp = new TablaFX<>();
    private final GraficaFX graficaDemAp = new GraficaFX();
    private DemandaAporteEtapas ultimoDemAp;
    private final Label lblZonaBal = new Label();
    private final Label lblEtapaEv = new Label("—");
    private final Label lblBalNota = new Label();
    private final Label[] celdasEv = new Label[6], celdasProt = new Label[6];
    private int turnoBalance;

    /** Renglón de la tabla Demanda vs Aporte (etapas sin demanda ni aporte no se listan). */
    record FilaDemAp(String etapa, String nutriente, double demanda, double aporte, double suelo, Double pct) {
    }

    private final BarraAccionesFX barra = new BarraAccionesFX();
    private final Button btnReporte = new Button("Reporte", new FontIcon("mdi2p-printer-outline"));
    private final Button btnExportar = new Button("Exportar", new FontIcon("mdi2e-export"));
    private final Button btnImportar = new Button("Importar…", new FontIcon("mdi2i-import"));
    private final Button btnDesdePrograma = new Button("Crear desde programa…", new FontIcon("mdi2f-file-replace-outline"));
    private final IndicadorTrabajoFX indicador = new IndicadorTrabajoFX();

    private final ObjectProperty<Protocolo> enFicha = new SimpleObjectProperty<>();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private List<Cultivo> cultivos = List.of();
    private List<Zona> zonas = List.of();

    /** Catálogos que se leen al abrir. */
    private record Catalogos(List<Cultivo> cultivos, List<Zona> zonas, List<AnalisisSuelo> analisis) {
    }
    private String firmaCargada = "";
    private boolean ajustando;
    private Protocolo anterior;

    /** Renglón de insumo con la dosis editable. */
    static final class FilaInsumo {
        final InsumoProtocolo base;
        final javafx.beans.property.ObjectProperty<Number> dosis;

        FilaInsumo(InsumoProtocolo b) {
            base = b;
            dosis = new SimpleObjectProperty<>(b.dosis());
        }
    }

    ProtocolosPantalla(OpcionesProtocolos opciones, ProtocolosServicio servicio) {
        this.opciones = opciones;
        this.servicio = servicio;
        construir();
    }

    BorderPane raiz() {
        return raiz;
    }

    void iniciar() {
        ejecutar(() -> new Catalogos(servicio.cultivos(), servicio.zonas(), servicio.analisisSuelo()), cat -> {
            List<Cultivo> l = cat.cultivos();
            cultivos = l;
            zonas = cat.zonas();
            ajustando = true;
            try {
                List<Cultivo> f = new ArrayList<>();
                f.add(TODOS);
                f.addAll(l);
                cmbFiltro.setItems(FXCollections.observableArrayList(f));
                cmbFiltro.setValue(TODOS);
                cmbCultivo.setItems(FXCollections.observableArrayList(l));
                List<AnalisisSuelo> an = new ArrayList<>();
                an.add(SIN_ANALISIS);
                an.addAll(cat.analisis());
                cmbAnalisis.setItems(FXCollections.observableArrayList(an));
            } finally {
                ajustando = false;
            }
            cargar(0);
        }, "leer los catálogos");
    }

    // ------------------------------------------------------------------ construcción

    private void construir() {
        raiz.setPadding(new Insets(12, 14, 12, 14));
        raiz.setPrefSize(1240, 780);
        FontIcon icono = new FontIcon("mdi2c-clipboard-list-outline");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Plantillas de protocolo");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Protocolo de cultivo → eventos por días después de la siembra (DDS) → insumos con su "
                + "dosis sugerida por hectárea.");
        sub.getStyleClass().add("text-muted");
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 10, 0));
        raiz.setTop(cabeza);

        // la ficha ocupa solo lo que necesita; eventos e insumos toman el resto; el balance al pie (como en Swing)
        SplitPane evIns = new SplitPane(construirEventos(), construirInsumos());
        evIns.setOrientation(Orientation.VERTICAL);
        evIns.setDividerPositions(0.5);
        VBox.setVgrow(evIns, Priority.ALWAYS);
        VBox der = new VBox(0, construirFicha(), evIns, construirBalance());
        // como en la ventana anterior: Demanda vs Aporte por etapa debajo de la lista de protocolos
        Node demAp = construirDemandaAporte();
        VBox.setVgrow(demAp, Priority.ALWAYS);
        VBox izq = new VBox(0, construirLista(), new javafx.scene.control.Separator(), demAp);
        SplitPane split = new SplitPane(izq, der);
        split.setDividerPositions(0.40);
        raiz.setCenter(split);

        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox pie = new HBox(8, btnReporte, btnExportar, btnImportar, btnDesdePrograma, indicador, esp, barra);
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
        var guardado = Bindings.createBooleanBinding(() -> enFicha.get() != null && enFicha.get().id() > 0, enFicha);
        barra.borrarHabilitadoProperty().bind(ocupado.not().and(guardado));
        var guardadoLimpio = guardado.and(sucio.not()).and(ocupado.not());
        btnReporte.disableProperty().bind(guardadoLimpio.not());
        btnExportar.disableProperty().bind(guardadoLimpio.not());
        btnImportar.disableProperty().bind(ocupado);
        btnReporte.setTooltip(new Tooltip("Eventos, insumos, costos y demanda vs aporte por etapa"));
        btnExportar.setTooltip(new Tooltip("Archivo .sicraprot cifrado para compartir con otra instalación"));
        btnDesdePrograma.disableProperty().bind(ocupado);
        btnDesdePrograma.setTooltip(new Tooltip("Nueva plantilla a partir de un programa de nutrición real: cada "
                + "aplicación se vuelve un evento con su DDS"));
        btnDesdePrograma.setOnAction(e -> revisarAntes(this::dialogoDesdePrograma, () -> { }));
        if (opciones.anfitrion() == null) {
            BarraAccionesFX.ocultar(btnEtapas);
            for (Button b : List.of(btnReporte, btnExportar, btnImportar)) {
                BarraAccionesFX.ocultar(b);
            }
        } else {
            btnReporte.setOnAction(e -> {
                int id = enFicha.get().id();
                enSwing(w -> opciones.anfitrion().reporte(w, id));
            });
            btnExportar.setOnAction(e -> {
                Protocolo p = enFicha.get();
                enSwing(w -> opciones.anfitrion().exportar(w, p.id(), p.nombre()));
            });
            btnImportar.setOnAction(e -> revisarAntes(() -> enSwing(w -> {
                if (opciones.anfitrion().importar(w)) {
                    Platform.runLater(() -> cargar(0));
                }
            }), () -> { }));
        }
    }

    private Node construirLista() {
        cmbFiltro.setMaxWidth(Double.MAX_VALUE);
        cmbFiltro.valueProperty().addListener((o, a, b) -> {
            if (!ajustando) {
                revisarAntes(() -> cargar(0), () -> {
                    ajustando = true;
                    cmbFiltro.setValue(a);
                    ajustando = false;
                });
            }
        });
        txtBuscar.setPromptText("Buscar por folio o nombre…");
        tabla.columnaId("Folio", Protocolo::id);
        tabla.columnaTexto("Nombre", Protocolo::nombre).setPrefWidth(200);
        tabla.columnaTexto("Cultivo", Protocolo::cultivo).setPrefWidth(80);
        fija(tabla.columnaTexto("Siembra", Protocolo::periodo), 80);
        fija(tabla.columnaTexto("Eventos", p -> String.valueOf(p.eventos())), 64);
        fija(tabla.columnaTexto("Inducción", p -> p.induccion() ? "Sí" : ""), 80);
        tabla.filtrarCon(txtBuscar.textProperty(), p -> p.id() + " " + p.nombre() + " " + p.cultivo());
        tabla.setFilaAtenuada(p -> !p.activo());
        tabla.setMensajeVacio("Sin protocolos. Use «Nuevo» para crear el primero.");
        tabla.seleccionado().addListener((o, a, p) -> alElegir(p));
        lblCuenta.getStyleClass().add("text-muted");
        lblCuenta.textProperty().bind(Bindings.createStringBinding(() -> tabla.filasVisibles().get() == 1
                ? "1 protocolo (atenuados: inactivos)" : tabla.filasVisibles().get() + " protocolos (atenuados: "
                + "inactivos)", tabla.filasVisibles()));
        // alto fijo para ~5 protocolos (filas compactas): el resto de la columna es para Demanda vs Aporte
        tabla.setPrefHeight(FILAS_LISTA * 26 + 34);
        tabla.setMinHeight(Region.USE_PREF_SIZE);
        tabla.setMaxHeight(Region.USE_PREF_SIZE);
        VBox v = new VBox(8, cmbFiltro, txtBuscar, tabla, lblCuenta);
        v.setPadding(new Insets(0, 8, 0, 0));
        return v;
    }

    private Node construirFicha() {
        lblFicha.getStyleClass().add("title-4");
        txtNombre.setTextFormatter(FormatosFX.texto(ProtocolosServicio.MAX_NOMBRE, false));
        txtDescripcion.setTextFormatter(FormatosFX.texto(ProtocolosServicio.MAX_DESCRIPCION, false));
        txtDescripcion.setPromptText("Opcional");
        txtDensidad.setTextFormatter(FormatosFX.entero(7));
        txtDensidad.setPrefWidth(110);
        txtRend.setTextFormatter(FormatosFX.decimal(2, false));
        txtRend.setPrefWidth(130);
        txtRend.setPromptText("Opcional");
        for (TextField t : List.of(txtDensidad, txtRend)) {
            t.getStyleClass().add("alinear-derecha");
        }
        cmbCultivo.setPrefWidth(200);
        for (var p : List.of(txtNombre.textProperty(), txtDensidad.textProperty(), txtRend.textProperty(),
                txtDescripcion.textProperty())) {
            p.addListener((o, a, b) -> revisarSucio());
        }
        cmbCultivo.valueProperty().addListener((o, a, b) -> {
            zonasDelCultivo(b);
            revisarSucio();
        });
        cmbZona.setMaxWidth(Double.MAX_VALUE);
        cmbZona.setTooltip(new Tooltip("Banda de relaciones nutrimentales contra la que se evalúa el semáforo de cada "
                + "evento (pantalla y reporte). Sin zona no hay semáforo."));
        cmbFertilidad.getItems().add(SIN_FERTILIDAD);
        cmbFertilidad.getItems().addAll(ProtocolosServicio.FERTILIDADES);
        cmbFertilidad.setPrefWidth(200);
        cmbFertilidad.setTooltip(new Tooltip("Acredita el aporte del suelo (% por clase) a la demanda de macros "
                + "cuando no hay análisis de suelo ligado"));
        cmbAnalisis.setMaxWidth(Double.MAX_VALUE);
        cmbAnalisis.setConverter(new StringConverter<>() {
            @Override
            public String toString(AnalisisSuelo a) {
                return a == null ? "" : a.id() == 0 ? "(sin análisis: se usa la clase de fertilidad)" : "Folio "
                        + a.id() + " · " + (a.fecha() == null ? "s/f" : DMY.format(a.fecha())) + " · "
                        + (a.lote().isBlank() ? "Suelto" : a.lote());
            }

            @Override
            public AnalisisSuelo fromString(String t) {
                return null;
            }
        });
        cmbAnalisis.setTooltip(new Tooltip("Si se liga un análisis, el aporte del suelo sale de él y tiene prioridad "
                + "sobre la clase de fertilidad"));
        cmbFertilidad.disableProperty().bind(Bindings.createBooleanBinding(() -> cmbAnalisis.getValue() != null
                && cmbAnalisis.getValue().id() > 0, cmbAnalisis.valueProperty()));
        cmbZona.valueProperty().addListener((o, a, b) -> {
            revisarSucio();
            if (!ajustando) {
                calcularBalance();
            }
        });
        cmbFertilidad.valueProperty().addListener((o, a, b) -> revisarSucio());
        cmbAnalisis.valueProperty().addListener((o, a, b) -> revisarSucio());
        cmbMesIni.valueProperty().addListener((o, a, b) -> revisarSucio());
        cmbMesFin.valueProperty().addListener((o, a, b) -> revisarSucio());
        chkActivo.selectedProperty().addListener((o, a, b) -> revisarSucio());

        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, et("Nombre"), txtNombre, et("Cultivo"), cmbCultivo);
        HBox siembra = new HBox(6, cmbMesIni, new Label("a"), cmbMesFin);
        siembra.setAlignment(Pos.CENTER_LEFT);
        g.addRow(1, et("Siembra"), siembra, et("Densidad (plantas/ha)"), txtDensidad);
        g.addRow(2, et("Descripción"), txtDescripcion, et("Rendimiento objetivo (kg/ha)"), txtRend);
        g.addRow(3, et("Zona de balance"), cmbZona, et("Fertilidad del suelo"), cmbFertilidad);
        g.addRow(4, et("Análisis de suelo"), cmbAnalisis);
        g.add(chkActivo, 3, 4);
        GridPane.setHgrow(txtNombre, Priority.ALWAYS);
        GridPane.setHgrow(txtDescripcion, Priority.ALWAYS);
        VBox v = new VBox(8, lblFicha, g);
        v.setPadding(new Insets(4, 4, 8, 8));
        v.setMinHeight(Region.USE_PREF_SIZE);
        v.setMaxHeight(Region.USE_PREF_SIZE);
        g.disableProperty().bind(enFicha.isNull());
        return v;
    }

    private Node construirDemandaAporte() {
        lblDemAp.setWrapText(true);
        lblDemAp.setMinHeight(Region.USE_PREF_SIZE);
        lblDemAp.getStyleClass().add("text-muted");
        lblDemApFuente.getStyleClass().add("text-muted");
        lblDemApFuente.setStyle("-fx-font-style: italic;");
        cmbNutriente.setConverter(new StringConverter<>() {
            @Override
            public String toString(DemandaAporteEtapas.Nutriente n) {
                return n == null ? "" : n.codigo() + " (" + n.unidad() + ")";
            }

            @Override
            public DemandaAporteEtapas.Nutriente fromString(String t) {
                return null;
            }
        });
        cmbNutriente.valueProperty().addListener((o, a, n) -> dibujarDemAp());
        btnRecalcular.setOnAction(e -> calcularDemAp());
        btnRecalcular.disableProperty().bind(ocupado.or(Bindings.createBooleanBinding(
                () -> enFicha.get() == null || enFicha.get().id() <= 0, enFicha)));
        btnRecalcular.setTooltip(new Tooltip("Vuelve a calcular con lo guardado (zona, suelo, eventos y dosis)"));

        tablaDemAp.columnaTexto("Etapa", FilaDemAp::etapa).setPrefWidth(110);
        fija(tablaDemAp.columnaTexto("Nutriente", FilaDemAp::nutriente), 72);
        fija(tablaDemAp.columnaDecimal("Demanda", FilaDemAp::demanda, 2), 74);
        fija(tablaDemAp.columnaDecimal("Aporte", FilaDemAp::aporte, 2), 68);
        var suelo = tablaDemAp.columnaTexto("Suelo", f -> f.suelo() > 0 ? String.format(Locale.US, "%,.2f", f.suelo()) : "—");
        suelo.getStyleClass().add("alinear-derecha");
        fija(suelo, 58);
        TableColumn<FilaDemAp, String> pct = tablaDemAp.columnaTexto("% Cob.", f -> f.pct() == null ? "—"
                : String.format(Locale.US, "%,.2f", f.pct()) + "%");
        pct.getStyleClass().add("alinear-derecha");
        fija(pct, 80);
        pct.setCellFactory(col -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(String t, boolean vacia) {
                super.updateItem(t, vacia);
                setText(vacia ? null : t);
                getStyleClass().removeAll("cobertura-en-rango", "cobertura-deficiente", "cobertura-exceso");
                FilaDemAp f = vacia || getTableRow() == null ? null : getTableRow().getItem();
                if (f != null && f.pct() != null) {
                    getStyleClass().add(switch (DemandaAporteEtapas.cobertura(f.pct())) {
                        case EN_RANGO -> "cobertura-en-rango";
                        case DEFICIENTE -> "cobertura-deficiente";
                        case EXCESO -> "cobertura-exceso";
                    });
                }
            }
        });
        tablaDemAp.setMensajeVacio("Elija un protocolo guardado.");
        Label leyenda = new Label("% Cob. = (aporte + suelo) / demanda · en rango 90-120 %; menos de 90 % déficit; más de "
                + "120 % exceso.");
        leyenda.getStyleClass().add("text-muted");
        leyenda.setWrapText(true);
        leyenda.setMinHeight(Region.USE_PREF_SIZE);

        Label titulo = new Label("Demanda vs Aporte por etapa");
        titulo.getStyleClass().add("text-bold");
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox cabeza = new HBox(8, titulo, esp, btnRecalcular);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        noEncoger(titulo, btnRecalcular);
        VBox.setVgrow(tablaDemAp, Priority.ALWAYS);
        VBox tabTabla = new VBox(6, tablaDemAp, leyenda);
        tabTabla.setPadding(new Insets(6, 0, 0, 0));
        Label t = new Label("Nutriente");
        HBox barraGraf = new HBox(8, t, cmbNutriente);
        barraGraf.setAlignment(Pos.CENTER_LEFT);
        graficaDemAp.setPrefSize(380, 260);
        VBox.setVgrow(graficaDemAp, Priority.ALWAYS);
        VBox tabGraf = new VBox(6, barraGraf, graficaDemAp);
        tabGraf.setPadding(new Insets(6, 0, 0, 0));
        TabPane centro = new TabPane(new Tab("Tabla", tabTabla), new Tab("Gráfica", tabGraf));
        centro.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(centro, Priority.ALWAYS);
        VBox v = new VBox(6, cabeza, lblDemAp, centro, lblDemApFuente);
        v.setPadding(new Insets(8, 8, 0, 0));
        if (opciones.anfitrion() == null) {
            lblDemAp.setText("El cálculo de demanda vs aporte solo está disponible dentro de SiCRA.");
            centro.setDisable(true);
        }
        return v;
    }

    /** Los datos cambiaron: se vuelve a calcular (la sección siempre está a la vista). */
    private void invalidarDemAp() {
        calcularDemAp();
        calcularBalance();
    }

    // ------------------------------------------------------------------ balance nutrimental

    private Node construirBalance() {
        Label titulo = new Label("Balance nutrimental (relación nutriente/K vs. zona)");
        titulo.getStyleClass().add("text-bold");
        lblZonaBal.getStyleClass().add("text-muted");
        Label et = new Label("Etapa del evento:");
        et.getStyleClass().add("text-muted");
        lblEtapaEv.setPadding(new Insets(2, 8, 2, 8));
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        noEncoger(titulo, et);
        lblZonaBal.setMinWidth(0);
        HBox cabeza = new HBox(10, titulo, lblZonaBal, esp, et, lblEtapaEv);
        cabeza.setAlignment(Pos.CENTER_LEFT);

        GridPane g = new GridPane();
        g.setHgap(3);
        g.setVgap(3);
        String[] enc = {"K", "N", "P", "Ca", "Mg", "S"};
        javafx.scene.layout.ColumnConstraints c0 = new javafx.scene.layout.ColumnConstraints(80);
        g.getColumnConstraints().add(c0);
        for (int i = 0; i < 6; i++) {
            javafx.scene.layout.ColumnConstraints c = new javafx.scene.layout.ColumnConstraints(40, 90,
                    Double.MAX_VALUE);
            c.setHgrow(Priority.ALWAYS);
            c.setFillWidth(true);
            g.getColumnConstraints().add(c);
            Label h = new Label(enc[i]);
            h.getStyleClass().add("text-bold");
            h.setMaxWidth(Double.MAX_VALUE);
            h.setAlignment(Pos.CENTER);
            g.add(h, i + 1, 0);
            celdasEv[i] = celdaSem();
            celdasProt[i] = celdaSem();
            g.add(celdasEv[i], i + 1, 1);
            g.add(celdasProt[i], i + 1, 2);
        }
        Label le = new Label("Evento");
        Label lp = new Label("Protocolo");
        le.getStyleClass().add("text-bold");
        lp.getStyleClass().add("text-bold");
        g.add(le, 0, 1);
        g.add(lp, 0, 2);
        lblBalNota.getStyleClass().add("text-muted");
        lblBalNota.setWrapText(true);
        lblBalNota.setMinHeight(Region.USE_PREF_SIZE);
        VBox v = new VBox(6, cabeza, g, lblBalNota);
        v.setPadding(new Insets(8, 4, 2, 8));
        v.setMinHeight(Region.USE_PREF_SIZE);
        pintarBalance(BalanceNutrimental.VACIO);
        return v;
    }

    private static Label celdaSem() {
        Label l = new Label();
        l.getStyleClass().add("semaforo-celda");
        l.setMaxWidth(Double.MAX_VALUE);
        l.setAlignment(Pos.CENTER);
        return l;
    }

    /** Recalcula el balance del evento elegido y del protocolo con la zona elegida en la ficha (aunque no esté guardada). */
    private void calcularBalance() {
        Protocolo p = enFicha.get();
        int turno = ++turnoBalance;
        if (opciones.anfitrion() == null || p == null || p.id() <= 0) {
            pintarBalance(BalanceNutrimental.VACIO);
            return;
        }
        EventoProtocolo e = tablaEventos.seleccionado().get();
        Zona z = cmbZona.getValue();
        int idP = p.id(), idE = e == null ? 0 : e.id(), dds = e == null ? 0 : e.dds(), idZ = z == null ? 0 : z.id();
        ejecutar(() -> opciones.anfitrion().balance(idP, idE, dds, idZ), b -> {
            if (turno == turnoBalance) {
                pintarBalance(b);
            }
        }, "calcular el balance nutrimental");
    }

    private void pintarBalance(BalanceNutrimental b) {
        boolean conZona = !b.zona().isBlank();
        lblZonaBal.setText(conZona ? "Zona: " + b.zona() : "");
        pintarFila(celdasEv, b.evento());
        pintarFila(celdasProt, b.protocolo());
        if (b.etapaEvento().isBlank()) {
            lblEtapaEv.setText("—");
            lblEtapaEv.setStyle("");
            lblEtapaEv.getStyleClass().setAll("label", "text-muted");
        } else {
            lblEtapaEv.setText(b.etapaEvento());
            lblEtapaEv.getStyleClass().setAll("label", "text-bold");
            // color de la etapa tal como está en el catálogo de etapas del cultivo
            lblEtapaEv.setStyle(b.colorEtapa().matches("#[0-9A-Fa-f]{6}")
                    ? "-fx-background-color: " + b.colorEtapa() + "; -fx-text-fill: -sicra-texto-sobre-oscuro; "
                    + "-fx-background-radius: 4;" : "");
        }
        Protocolo p = enFicha.get();
        lblBalNota.setText(p == null || p.id() <= 0 ? "Elija un protocolo guardado."
                : !conZona ? "Elija una zona de balance en la ficha para ver el semáforo (no hace falta guardarla "
                + "para probar otra zona)."
                : b.evento() == null ? "Elija un evento para ver su balance; la fila Protocolo suma todos los eventos."
                : "Verde: dentro de la banda de la zona; amarillo y rojo: fuera. El reporte usa la zona guardada.");
    }

    private static void pintarFila(Label[] celdas, Semaforo s) {
        Semaforo.Celda[] c = s == null ? null : new Semaforo.Celda[]{s.k(), s.n(), s.p(), s.ca(), s.mg(), s.s()};
        for (int i = 0; i < 6; i++) {
            Label l = celdas[i];
            l.getStyleClass().removeAll("verde", "amarillo", "rojo");
            if (c == null || c[i] == null) {
                l.setText("");
                continue;
            }
            l.setText(c[i].texto());
            switch (c[i].color()) {
                case VERDE -> l.getStyleClass().add("verde");
                case AMARILLO -> l.getStyleClass().add("amarillo");
                case ROJO -> l.getStyleClass().add("rojo");
                default -> { }
            }
        }
    }

    private void calcularDemAp() {
        Protocolo p = enFicha.get();
        if (opciones.anfitrion() == null) {
            return;
        }
        if (p == null || p.id() <= 0) {
            pintarDemAp(DemandaAporteEtapas.sinCalculo(p == null ? "Elija un protocolo."
                    : "Guarde el protocolo para calcular su demanda vs aporte."));
            return;
        }
        int id = p.id();
        lblDemAp.setText("Calculando…");
        ejecutar(() -> opciones.anfitrion().demandaAporte(id), r -> {
            if (enFicha.get() != null && enFicha.get().id() == id) {
                pintarDemAp(r);
            }
        }, "calcular la demanda vs aporte");
    }

    private void pintarDemAp(DemandaAporteEtapas r) {
        ultimoDemAp = r;
        List<FilaDemAp> filas = new ArrayList<>();
        lblDemAp.getStyleClass().remove("texto-alerta");
        if (r == null || !r.calculable()) {
            lblDemAp.setText(r == null ? "Sin datos." : r.motivo());
            lblDemApFuente.setText("");
            cmbNutriente.getItems().clear();
            tablaDemAp.setDatos(filas);
            graficaDemAp.setGrafica(null);
            return;
        }
        for (DemandaAporteEtapas.Etapa e : r.etapas()) {
            for (DemandaAporteEtapas.Nutriente n : r.nutrientes()) {
                DemandaAporteEtapas.Celda c = e.celdas().get(n.codigo());
                if (c == null || (c.demanda() <= 0 && c.aporte() <= 0)) {
                    continue; // etapas sin demanda ni aporte (p. ej. Preparación)
                }
                filas.add(new FilaDemAp(e.nombre(), n.codigo() + " (" + (n.micro() ? "mg" : "g") + ")", c.demanda(),
                        c.aporte(), c.suelo(), c.pct()));
            }
        }
        tablaDemAp.setDatos(filas);
        lblDemAp.setText("Macros en g/planta, micros en mg/planta, calculado con lo guardado del protocolo."
                + (r.hayAporteSuelo() && !r.sueloDescripcion().isBlank() ? " " + r.sueloDescripcion() + "."
                : " Sin aporte del suelo (elija fertilidad o análisis de suelo en la ficha)."));
        lblDemApFuente.setText(r.fuente().isBlank() ? "" : "Referencia de demanda: " + r.fuente());
        DemandaAporteEtapas.Nutriente antes = cmbNutriente.getValue();
        cmbNutriente.getItems().setAll(r.nutrientes());
        cmbNutriente.setValue(antes != null && r.nutrientes().contains(antes) ? antes
                : r.nutrientes().isEmpty() ? null : r.nutrientes().get(0));
        dibujarDemAp();
    }

    /** Demanda contra «aporte + suelo» apilado, por etapa, del nutriente elegido. */
    private void dibujarDemAp() {
        DemandaAporteEtapas r = ultimoDemAp;
        DemandaAporteEtapas.Nutriente n = cmbNutriente.getValue();
        if (r == null || !r.calculable() || n == null) {
            graficaDemAp.setGrafica(null);
            return;
        }
        boolean conSuelo = r.hayAporteSuelo() && !n.micro(); // el suelo solo acredita a macros
        var ds = new org.jfree.data.category.DefaultCategoryDataset();
        for (DemandaAporteEtapas.Etapa e : r.etapas()) {
            DemandaAporteEtapas.Celda c = e.celdas().get(n.codigo());
            ds.addValue(c == null ? 0 : c.demanda(), "Demanda", e.nombre());
            ds.addValue(c == null ? 0 : c.aporte(), "Aporte del protocolo", e.nombre());
            if (conSuelo) {
                ds.addValue(c == null ? 0 : c.suelo(), "Suelo", e.nombre());
            }
        }
        var chart = org.jfree.chart.ChartFactory.createBarChart(n.codigo() + " — demanda vs aporte por etapa",
                "Etapa", n.unidad(), ds, org.jfree.chart.plot.PlotOrientation.VERTICAL, true, true, false);
        var plot = chart.getCategoryPlot();
        // barra «Demanda» junto a la barra «Aporte + Suelo» apilada
        var rend = new org.jfree.chart.renderer.category.GroupedStackedBarRenderer();
        var grupos = new org.jfree.data.KeyToGroupMap("Demanda");
        grupos.mapKeyToGroup("Demanda", "Demanda");
        grupos.mapKeyToGroup("Aporte del protocolo", "Cubierto");
        grupos.mapKeyToGroup("Suelo", "Cubierto");
        rend.setSeriesToGroupMap(grupos);
        rend.setItemMargin(0.12);
        rend.setBaseToolTipGenerator(new org.jfree.chart.labels.StandardCategoryToolTipGenerator(
                "{0} · {1}: {2}", new java.text.DecimalFormat("#,##0.00")));
        plot.setRenderer(rend);
        plot.getDomainAxis().setCategoryLabelPositions(org.jfree.chart.axis.CategoryLabelPositions.UP_45);
        TemaGraficas.aplicar(chart);
        rend.setSeriesPaint(0, TemaGraficas.awt(PaletaSiCRA.AZUL));
        rend.setSeriesPaint(1, TemaGraficas.awt(PaletaSiCRA.VERDE));
        rend.setSeriesPaint(2, TemaGraficas.awt(PaletaSiCRA.CAFE));
        graficaDemAp.setGrafica(chart);
    }

    private Node construirEventos() {
        tablaEventos.columnaId("Folio", EventoProtocolo::id);
        fija(tablaEventos.columnaTexto("DDS", e -> String.format(Locale.US, "%,d", e.dds())), 64);
        tablaEventos.getColumns().get(1).getStyleClass().add("alinear-derecha");
        tablaEventos.columnaTexto("Fase fenológica", EventoProtocolo::fase).setPrefWidth(150);
        tablaEventos.columnaTexto("Descripción", EventoProtocolo::descripcion).setPrefWidth(220);
        fija(tablaEventos.columnaTexto("Agua L/ha", e -> String.format(Locale.US, "%,d", e.aguaHa())), 84);
        tablaEventos.getColumns().get(4).getStyleClass().add("alinear-derecha");
        fija(tablaEventos.columnaTexto("Inducción", e -> e.induccion() ? "Sí" : ""), 76);
        fija(tablaEventos.columnaTexto("Insumos", e -> String.valueOf(e.insumos())), 66);
        tablaEventos.setMensajeVacio("Sin eventos. Use «Nuevo evento».");
        tablaEventos.seleccionado().addListener((o, a, e) -> {
            cargarInsumos(e);
            calcularBalance();
        });
        tablaEventos.setAlActivar(e -> editarEvento());
        lblEventos.getStyleClass().add("text-muted");
        btnNuevoEv.disableProperty().bind(ocupado.or(Bindings.createBooleanBinding(
                () -> enFicha.get() == null || enFicha.get().id() <= 0, enFicha)));
        btnEditarEv.disableProperty().bind(ocupado.or(tablaEventos.seleccionado().isNull()));
        btnQuitarEv.disableProperty().bind(ocupado.or(tablaEventos.seleccionado().isNull()));
        btnEtapas.disableProperty().bind(ocupado.or(Bindings.isEmpty(tablaEventos.getDatos())));
        btnEtapas.setTooltip(new Tooltip("Reescribe la fase fenológica de cada evento con la etapa del catálogo del "
                + "cultivo que le toca por su DDS (con la inducción marcada)"));
        btnEtapas.setOnAction(e -> asignarEtapas());
        btnNuevoEv.setOnAction(e -> dialogoEvento(null));
        btnEditarEv.setOnAction(e -> editarEvento());
        btnQuitarEv.setOnAction(e -> quitarEvento());
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        Label t = new Label("Eventos");
        t.getStyleClass().add("text-bold");
        HBox barraEv = new HBox(8, t, lblEventos, esp, btnEtapas, btnNuevoEv, btnEditarEv, btnQuitarEv);
        barraEv.setAlignment(Pos.CENTER_LEFT);
        noEncoger(t, btnEtapas, btnNuevoEv, btnEditarEv, btnQuitarEv);
        lblEventos.setMinWidth(0);
        VBox.setVgrow(tablaEventos, Priority.ALWAYS);
        VBox v = new VBox(6, barraEv, tablaEventos);
        v.setPadding(new Insets(8, 4, 8, 8));
        return v;
    }

    private Node construirInsumos() {
        tablaInsumos.columnaId("Folio", f -> f.base.idInsumo());
        tablaInsumos.columnaTexto("Insumo", f -> f.base.insumo() + (f.base.repetido() ? "  (repetido)" : ""))
                .setPrefWidth(240);
        tablaInsumos.columnaTexto("Fabricante", f -> f.base.fabricante()).setPrefWidth(140);
        var dosis = tablaInsumos.columnaEditableDecimal("Dosis/ha", f -> f.dosis, 2);
        dosis.validar((f, v) -> v != null && v.doubleValue() > ProtocolosServicio.MAX_DOSIS
                ? "La dosis admite hasta 99,999." : null);
        dosis.alCambiar(this::guardarDosis);
        dosis.columna().setPrefWidth(110);
        fija(tablaInsumos.columnaTexto("Unidad", f -> f.base.unidad()), 70);
        tablaInsumos.setFilaAtenuada(f -> f.base.repetido());
        tablaInsumos.setMensajeVacio("Elija un evento; luego «Agregar insumos» y capture la dosis en la tabla.");
        lblInsumos.getStyleClass().add("text-muted");
        btnAgregarIns.disableProperty().bind(ocupado.or(tablaEventos.seleccionado().isNull()));
        btnQuitarIns.disableProperty().bind(ocupado.or(tablaInsumos.seleccionado().isNull()));
        btnAgregarIns.setOnAction(e -> agregarInsumos());
        btnQuitarIns.setOnAction(e -> quitarInsumo());
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        Label t = new Label("Insumos del evento");
        t.getStyleClass().add("text-bold");
        HBox barraIns = new HBox(8, t, lblInsumos, esp, btnAgregarIns, btnQuitarIns);
        barraIns.setAlignment(Pos.CENTER_LEFT);
        noEncoger(t, btnAgregarIns, btnQuitarIns);
        lblInsumos.setMinWidth(0);
        VBox.setVgrow(tablaInsumos, Priority.ALWAYS);
        VBox v = new VBox(6, barraIns, tablaInsumos);
        v.setPadding(new Insets(8, 4, 4, 8));
        return v;
    }

    private static ComboBox<Integer> meses() {
        ComboBox<Integer> c = new ComboBox<>();
        for (int i = 1; i <= 12; i++) {
            c.getItems().add(i);
        }
        c.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer m) {
                return m == null ? "" : m >= 1 && m <= 12 ? MESES[m - 1] : "mes " + m + " (no válido)";
            }

            @Override
            public Integer fromString(String s) {
                return null;
            }
        });
        c.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(Integer m, boolean vacio) {
                super.updateItem(m, vacio);
                setText(vacio || m == null ? "" : c.getConverter().toString(m));
                getStyleClass().remove("texto-riesgo");
                if (m != null && (m < 1 || m > 12)) {
                    getStyleClass().add("texto-riesgo");
                }
            }
        });
        c.setPrefWidth(150);
        return c;
    }

    private static void noEncoger(Region... r) {
        for (Region x : r) {
            x.setMinWidth(Region.USE_PREF_SIZE);
        }
    }

    private static Label et(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("text-muted");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static <S, T> void fija(TableColumn<S, T> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    // ------------------------------------------------------------------ ficha del protocolo

    Protocolo leerFicha() {
        Protocolo b = enFicha.get();
        Cultivo c = cmbCultivo.getValue();
        BigDecimal r = FormatosFX.leerDecimal(txtRend.getText());
        int dens = txtDensidad.getText().isBlank() ? 0 : Integer.parseInt(txtDensidad.getText());
        return new Protocolo(b == null ? 0 : b.id(), txtNombre.getText(), txtDescripcion.getText(),
                c == null ? 0 : c.id(), c == null ? "" : c.nombre(), cmbMesIni.getValue() == null ? 0
                : cmbMesIni.getValue(), cmbMesFin.getValue() == null ? 0 : cmbMesFin.getValue(), dens,
                r == null ? null : r.doubleValue(), chkActivo.isSelected(), 0, false);
    }

    private static String firma(Protocolo p) {
        return p.nombre().trim() + "|" + p.descripcion().trim() + "|" + p.idCultivo() + "|" + p.mesInicio() + "|"
                + p.mesFin() + "|" + p.densidad() + "|" + (p.rendimiento() == null ? "" : String.format(Locale.US,
                "%.2f", p.rendimiento())) + "|" + p.activo();
    }

    Ajustes leerAjustes() {
        Zona z = cmbZona.getValue();
        String f = cmbFertilidad.getValue();
        AnalisisSuelo a = cmbAnalisis.getValue();
        return new Ajustes(z == null || z.id() == 0 ? null : z.id(), f == null || SIN_FERTILIDAD.equals(f) ? null : f,
                a == null || a.id() == 0 ? null : a.id());
    }

    private String firmaFicha() {
        Ajustes a = leerAjustes();
        return firma(leerFicha()) + "|" + a.idBalanceIdeal() + "|" + a.fertilidad() + "|" + a.idAnalisisSuelo();
    }

    /** Zonas del cultivo en el combo; conserva la elegida si es del cultivo, si no queda «sin zona». */
    private void zonasDelCultivo(Cultivo c) {
        boolean aj = ajustando;
        ajustando = true;
        try {
            Zona antes = cmbZona.getValue();
            List<Zona> l = new ArrayList<>();
            l.add(SIN_ZONA);
            if (c != null) {
                zonas.stream().filter(z -> z.idCultivo() == c.id()).forEach(l::add);
            }
            cmbZona.setItems(FXCollections.observableArrayList(l));
            cmbZona.setValue(antes != null && l.contains(antes) ? antes : SIN_ZONA);
        } finally {
            ajustando = aj;
        }
    }

    private void aplicarAjustes(Ajustes a) {
        boolean aj = ajustando;
        ajustando = true;
        try {
            zonasDelCultivo(cmbCultivo.getValue());
            Integer z = a.idBalanceIdeal();
            cmbZona.setValue(cmbZona.getItems().stream().filter(x -> z != null && x.id() == z).findFirst()
                    .orElse(SIN_ZONA));
            cmbFertilidad.setValue(a.fertilidad() == null || !cmbFertilidad.getItems().contains(a.fertilidad())
                    ? SIN_FERTILIDAD : a.fertilidad());
            Integer an = a.idAnalisisSuelo();
            cmbAnalisis.setValue(cmbAnalisis.getItems().stream().filter(x -> an != null && x.id() == an)
                    .findFirst().orElse(SIN_ANALISIS));
        } finally {
            ajustando = aj;
        }
    }

    private void revisarSucio() {
        if (ajustando) {
            return;
        }
        sucio.set(enFicha.get() != null && !firmaFicha().equals(firmaCargada));
    }

    private void mostrar(Protocolo p) {
        ajustando = true;
        try {
            enFicha.set(p);
            if (p == null) {
                lblFicha.setText("Elija un protocolo o use «Nuevo»");
                txtNombre.clear();
                txtDescripcion.clear();
                cmbCultivo.setValue(null);
                cmbMesIni.setValue(null);
                cmbMesFin.setValue(null);
                txtDensidad.clear();
                txtRend.clear();
                chkActivo.setSelected(false);
                tablaEventos.setDatos(List.of());
            } else {
                lblFicha.setText(p.id() > 0 ? "Protocolo " + p.id() : "Nuevo protocolo");
                txtNombre.setText(p.nombre());
                txtDescripcion.setText(p.descripcion());
                cmbCultivo.setValue(cultivos.stream().filter(c -> c.id() == p.idCultivo()).findFirst().orElse(null));
                cmbMesIni.setValue(p.mesInicio());
                cmbMesFin.setValue(p.mesFin());
                txtDensidad.setText(p.densidad() > 0 ? String.valueOf(p.densidad()) : "");
                txtRend.setText(p.rendimiento() == null ? "" : BigDecimal.valueOf(p.rendimiento())
                        .setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
                chkActivo.setSelected(p.activo());
            }
        } finally {
            ajustando = false;
        }
        aplicarAjustes(Ajustes.NINGUNO);
        firmaCargada = p == null ? "" : firmaFicha();
        sucio.set(false);
        tablaInsumos.setDatos(List.of());
        if (p != null && p.id() > 0) {
            int id = p.id();
            ejecutar(() -> servicio.ajustes(id), a -> {
                if (enFicha.get() != null && enFicha.get().id() == id) {
                    aplicarAjustes(a == null ? Ajustes.NINGUNO : a);
                    firmaCargada = firmaFicha();
                    sucio.set(false);
                    calcularBalance();
                }
            }, "leer los ajustes del protocolo");
            cargarEventos(0);
            if (p.mesInicio() < 1 || p.mesInicio() > 12 || p.mesFin() < 1 || p.mesFin() > 12) {
                DialogosFX.avisar(raiz, "Mes de siembra no válido", "El protocolo tiene un mes de siembra fuera de "
                        + "1-12 (" + p.periodo() + "). Corríjalo en la ficha y guarde.");
            }
        } else {
            tablaEventos.setDatos(List.of());
            lblEventos.setText(p == null ? "" : "Guarde el protocolo para agregarle eventos.");
        }
        invalidarDemAp();
    }

    // ------------------------------------------------------------------ acciones del protocolo

    private void cargar(int elegir) {
        Cultivo f = cmbFiltro.getValue();
        int idCultivo = f == null ? 0 : f.id();
        ejecutar(() -> servicio.listar(idCultivo), l -> {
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
            Protocolo sel = tabla.seleccionado().get();
            if (elegir > 0 && sel != null && sel.id() == elegir) {
                anterior = sel;
                mostrar(sel);
            } else {
                anterior = null;
                mostrar(null);
            }
        }, "leer los protocolos");
    }

    private void alElegir(Protocolo p) {
        if (ajustando || p == null) {
            return;
        }
        if (enFicha.get() != null && enFicha.get().id() == p.id()) {
            anterior = p;
            return;
        }
        revisarAntes(() -> {
            anterior = p;
            mostrar(p);
        }, () -> {
            ajustando = true;
            try {
                if (anterior == null) {
                    tabla.getSelectionModel().clearSelection();
                } else {
                    Protocolo a = anterior;
                    tabla.seleccionar(x -> x.id() == a.id());
                }
            } finally {
                ajustando = false;
            }
        });
    }

    private void nuevo() {
        ajustando = true;
        try {
            tabla.getSelectionModel().clearSelection();
        } finally {
            ajustando = false;
        }
        anterior = null;
        Cultivo f = cmbFiltro.getValue();
        int cultivo = f != null && f.id() > 0 ? f.id() : cultivos.isEmpty() ? 0 : cultivos.get(0).id();
        mostrar(Protocolo.nuevo(cultivo));
        txtNombre.requestFocus();
    }

    private void guardar() {
        guardarY(id -> {
            DialogosFX.notificar(raiz, "Protocolo guardado");
            cargar(id);
        });
    }

    private void guardarY(Consumer<Integer> despues) {
        Protocolo p;
        try {
            p = leerFicha();
        } catch (NumberFormatException e) {
            DialogosFX.avisar(raiz, "No se puede guardar el protocolo", "Revise la densidad de siembra.");
            return;
        }
        Ajustes aj = leerAjustes();
        ejecutar(() -> {
            int id = servicio.guardar(p);
            servicio.guardarAjustes(id, aj);
            return id;
        }, despues, "guardar el protocolo");
    }

    private void borrar() {
        Protocolo p = enFicha.get();
        ejecutar(() -> servicio.programasConBase(p.id()), base -> DialogosFX.confirmar(raiz, "Eliminar protocolo",
                "¿Eliminar el protocolo «" + p.nombre() + "» con sus eventos e insumos? No se puede deshacer."
                + (base > 0 ? " " + base + (base == 1 ? " programa lo tiene como base y quedará sin base."
                        : " programas lo tienen como base y quedarán sin base.") : ""), "Eliminar", true,
                () -> ejecutar(() -> {
                    servicio.eliminar(p.id());
                    return 0;
                }, x -> {
                    DialogosFX.notificar(raiz, "Protocolo eliminado");
                    cargar(0);
                }, "eliminar el protocolo")), "revisar el protocolo");
    }

    private void revisarAntes(Runnable seguir, Runnable alEsc) {
        if (!sucio.get()) {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", "El protocolo en la ficha tiene cambios sin guardar. "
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
        Cultivo f = cmbFiltro.getValue();
        int idCultivo = f == null ? 0 : f.id();
        ejecutar(() -> servicio.listar(idCultivo), l -> {
            Protocolo sel = tabla.seleccionado().get();
            ajustando = true;
            try {
                tabla.setDatos(l);
                if (sel != null) {
                    tabla.seleccionar(p -> p.id() == sel.id());
                }
            } finally {
                ajustando = false;
            }
        }, "leer los protocolos");
    }

    void antesDeCerrar(Runnable cerrar) {
        revisarAntes(cerrar, () -> { });
    }

    // ------------------------------------------------------------------ eventos

    private void cargarEventos(int elegir) {
        Protocolo p = enFicha.get();
        if (p == null || p.id() <= 0) {
            return;
        }
        int sel = elegir > 0 ? elegir : tablaEventos.seleccionado().get() == null ? 0
                : tablaEventos.seleccionado().get().id();
        ejecutar(() -> servicio.eventos(p.id()), l -> {
            tablaEventos.setDatos(l);
            long ind = l.stream().filter(EventoProtocolo::induccion).count();
            lblEventos.setText(l.size() + (l.size() == 1 ? " evento" : " eventos")
                    + (ind > 0 ? " · inducción en DDS " + l.stream().filter(EventoProtocolo::induccion).findFirst()
                    .orElseThrow().dds() : ""));
            if (sel > 0) {
                tablaEventos.seleccionar(e -> e.id() == sel);
            }
        }, "leer los eventos");
    }

    private void editarEvento() {
        EventoProtocolo e = tablaEventos.seleccionado().get();
        if (e != null) {
            dialogoEvento(e);
        }
    }

    private static final Pattern ENTERO_SIGNO = Pattern.compile("-?\\d{0,4}");

    private void dialogoEvento(EventoProtocolo e) {
        Protocolo p = enFicha.get();
        if (p == null || p.id() <= 0) {
            return;
        }
        Cultivo c = cultivos.stream().filter(x -> x.id() == p.idCultivo()).findFirst().orElse(null);
        boolean usaInd = c != null && c.usaInduccion();
        TextField dds = new TextField(e == null ? "" : String.valueOf(e.dds()));
        dds.setTextFormatter(new TextFormatter<String>(ch -> ENTERO_SIGNO.matcher(ch.getControlNewText()).matches()
                ? ch : null));
        dds.setPromptText("Negativo = antes de la siembra");
        TextField fase = new TextField(e == null ? "" : e.fase());
        fase.setTextFormatter(FormatosFX.texto(ProtocolosServicio.MAX_FASE, false));
        fase.setPromptText("Opcional («Asignar etapas» la llena por el DDS)");
        TextField desc = new TextField(e == null ? "" : e.descripcion());
        desc.setTextFormatter(FormatosFX.texto(ProtocolosServicio.MAX_DESC_EVENTO, false));
        TextField agua = new TextField(e == null ? "2000" : String.valueOf(e.aguaHa()));
        agua.setTextFormatter(FormatosFX.entero(6));
        CheckBox ind = new CheckBox("Este evento es la inducción floral");
        ind.setSelected(e != null && e.induccion());
        ind.setTooltip(new Tooltip("Su DDS fija el punto de inducción (reinicia el reloj DDS → DDI); marcarla "
                + "desmarca la de otro evento"));
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, et("Días después de la siembra (DDS)"), dds);
        g.addRow(1, et("Descripción"), desc);
        g.addRow(2, et("Fase fenológica"), fase);
        g.addRow(3, et("Agua (L/ha)"), agua);
        if (usaInd) {
            g.add(ind, 1, 4);
        }
        GridPane.setHgrow(desc, Priority.ALWAYS);
        GridPane.setHgrow(fase, Priority.ALWAYS);
        var puede = Bindings.createBooleanBinding(() -> !dds.getText().isBlank() && !dds.getText().equals("-")
                && !desc.getText().isBlank(), dds.textProperty(), desc.textProperty());
        DialogosFX.formulario(raiz, e == null ? "Nuevo evento" : "Editar evento " + e.id(), g, "Guardar", puede,
                () -> {
                    EventoProtocolo n = new EventoProtocolo(e == null ? 0 : e.id(), p.id(),
                            Integer.parseInt(dds.getText()), fase.getText(), desc.getText(),
                            agua.getText().isBlank() ? 0 : Integer.parseInt(agua.getText()), usaInd && ind.isSelected(),
                            0);
                    ejecutar(() -> servicio.guardarEvento(n), id -> {
                        DialogosFX.notificar(raiz, e == null ? "Evento agregado" : "Evento guardado");
                        cargarEventos(id);
                        invalidarDemAp();
                        refrescarLista();
                    }, "guardar el evento");
                }, null, 560);
    }

    private void quitarEvento() {
        EventoProtocolo e = tablaEventos.seleccionado().get();
        DialogosFX.confirmar(raiz, "Eliminar evento", "¿Eliminar el evento «" + e.descripcion() + "» (DDS " + e.dds()
                + ")" + (e.insumos() > 0 ? " con sus " + e.insumos() + " insumos" : "") + "?", "Eliminar", true,
                () -> ejecutar(() -> {
                    servicio.eliminarEvento(e.id());
                    return 0;
                }, x -> {
                    DialogosFX.notificar(raiz, "Evento eliminado");
                    tablaEventos.getSelectionModel().clearSelection();
                    cargarEventos(0);
                    refrescarLista();
                    invalidarDemAp();
                }, "eliminar el evento"));
    }

    // ------------------------------------------------------------------ insumos

    private void cargarInsumos(EventoProtocolo e) {
        if (e == null) {
            tablaInsumos.setDatos(List.of());
            lblInsumos.setText("");
            return;
        }
        ejecutar(() -> servicio.insumos(e.id()), l -> {
            List<FilaInsumo> f = new ArrayList<>();
            l.forEach(i -> f.add(new FilaInsumo(i)));
            tablaInsumos.setDatos(f);
            long rep = l.stream().filter(InsumoProtocolo::repetido).count();
            long sinDosis = l.stream().filter(i -> i.dosis() == 0).count();
            lblInsumos.setText("DDS " + e.dds() + " · " + e.descripcion()
                    + (sinDosis > 0 ? " · " + sinDosis + " sin dosis" : "")
                    + (rep > 0 ? " · hay insumos repetidos: quite el sobrante" : ""));
        }, "leer los insumos");
    }

    private void guardarDosis(FilaInsumo f) {
        Number v = f.dosis.get();
        double d = v == null ? 0 : v.doubleValue();
        ejecutar(() -> {
            servicio.cambiarDosis(f.base.id(), d);
            return 0;
        }, x -> {
            DialogosFX.notificar(raiz, "Dosis guardada");
            invalidarDemAp();
        }, "guardar la dosis");
    }

    private void agregarInsumos() {
        EventoProtocolo e = tablaEventos.seleccionado().get();
        Set<Integer> ya = new HashSet<>();
        tablaInsumos.getDatos().forEach(f -> ya.add(f.base.idInsumo()));
        var op = new OpcionesSelectorInsumos(List.of(), opciones.idEmpresa(), 0, false, false, false, true, false,
                ya, "ProtocolosNutricionales", opciones.idUsuario());
        enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos al evento", op);
            Platform.runLater(() -> r.ifPresent(l -> anadir(e, l)));
        });
    }

    private void anadir(EventoProtocolo e, List<InsumoElegible> elegidos) {
        List<Integer> ids = new ArrayList<>();
        elegidos.forEach(i -> ids.add(i.id()));
        ejecutar(() -> servicio.agregarInsumos(e.id(), ids), n -> {
            int ya = ids.size() - n;
            DialogosFX.notificar(raiz, n + (n == 1 ? " insumo agregado" : " insumos agregados")
                    + (ya > 0 ? " (" + ya + " ya estaban)" : "") + "; capture la dosis en la tabla");
            cargarEventos(e.id());
            invalidarDemAp();
        }, "agregar los insumos");
    }

    private void quitarInsumo() {
        FilaInsumo f = tablaInsumos.seleccionado().get();
        EventoProtocolo e = tablaEventos.seleccionado().get();
        DialogosFX.confirmar(raiz, "Quitar insumo", "¿Quitar «" + f.base.insumo() + "» del evento?", "Quitar", true,
                () -> ejecutar(() -> {
                    servicio.quitarInsumo(f.base.id());
                    return 0;
                }, x -> {
                    DialogosFX.notificar(raiz, "Insumo quitado");
                    cargarEventos(e == null ? 0 : e.id());
                    invalidarDemAp();
                }, "quitar el insumo"));
    }

    // ------------------------------------------------------------------ asignar etapas

    private void asignarEtapas() {
        Protocolo p = enFicha.get();
        if (p == null || p.id() <= 0 || opciones.anfitrion() == null) {
            return;
        }
        List<EventoProtocolo> eventos = List.copyOf(tablaEventos.getDatos());
        ejecutar(() -> opciones.anfitrion().etapas(p.id()), a -> {
            if (!a.hayEtapas()) {
                DialogosFX.avisar(raiz, "Sin etapas", "El cultivo de este protocolo no tiene etapas en el catálogo.");
                return;
            }
            int cambian = 0;
            for (EventoProtocolo e : eventos) {
                if (!a.fasePorEvento().getOrDefault(e.id(), "").equals(e.fase().trim())) {
                    cambian++;
                }
            }
            if (cambian == 0) {
                DialogosFX.informar(raiz, "Asignar etapas", "Las fases de los " + eventos.size() + " eventos ya "
                        + "coinciden con las etapas por su DDS.");
                return;
            }
            String aviso = a.induccionDds() == null
                    ? "No hay evento de inducción marcado: solo se asignan las etapas pre-inducción.\n\n"
                    : "Inducción en DDS " + a.induccionDds() + ".\n\n";
            DialogosFX.confirmar(raiz, "Asignar etapas", aviso + "Se reescribirá la fase fenológica de " + cambian
                    + (cambian == 1 ? " evento" : " eventos") + " (de " + eventos.size() + ") con la etapa que le toca "
                    + "por su DDS; lo capturado a mano en esos eventos se reemplaza. ¿Continuar?", "Asignar", false,
                    () -> ejecutar(() -> servicio.cambiarFases(a.fasePorEvento()), n -> {
                        DialogosFX.notificar(raiz, "Etapas asignadas a " + n + (n == 1 ? " evento" : " eventos"));
                        cargarEventos(0);
                    }, "asignar las etapas"));
        }, "calcular las etapas");
    }

    // ------------------------------------------------------------------ crear desde programa

    private void dialogoDesdePrograma() {
        ejecutar(() -> servicio.programas(opciones.idEmpresa()), this::dialogoDesdePrograma, "leer los programas");
    }

    private void dialogoDesdePrograma(List<DesdePrograma.Programa> programas) {
        TextField buscar = new TextField();
        buscar.setPromptText("Buscar por folio, programa, cultivo o ciclo…");
        TablaFX<DesdePrograma.Programa> t = new TablaFX<>();
        t.columnaId("Folio", DesdePrograma.Programa::id);
        t.columnaTexto("Programa", DesdePrograma.Programa::nombre).setPrefWidth(210);
        t.columnaTexto("Cultivo", DesdePrograma.Programa::cultivo).setPrefWidth(80);
        fija(t.columnaTexto("Ciclo", DesdePrograma.Programa::ciclo), 84);
        t.columnaTexto("Variedad", DesdePrograma.Programa::variedad).setPrefWidth(80);
        fija(t.columnaTexto("Densidad", x -> String.format(Locale.US, "%,d", x.densidad())), 74);
        fija(t.columnaTexto("Aplic.", x -> String.valueOf(x.aplicaciones())), 54);
        fija(t.columnaTexto("Primera", x -> x.primera() == null ? "" : DMY.format(x.primera())), 84);
        fija(t.columnaTexto("Última", x -> x.ultima() == null ? "" : DMY.format(x.ultima())), 84);
        for (int i : new int[]{5, 6}) {
            t.getColumns().get(i).getStyleClass().add("alinear-derecha");
        }
        t.filtrarCon(buscar.textProperty(), x -> x.id() + " " + x.nombre() + " " + x.cultivo() + " " + x.ciclo());
        t.setFilaAtenuada(x -> x.aplicaciones() == 0);
        t.setMensajeVacio("La empresa no tiene programas de nutrición.");
        t.setDatos(programas);
        t.setPrefHeight(8 * 26 + 34);
        TextField nombre = new TextField();
        nombre.setTextFormatter(FormatosFX.texto(ProtocolosServicio.MAX_NOMBRE, false));
        javafx.scene.control.DatePicker siembra = new javafx.scene.control.DatePicker();
        siembra.setPromptText("dd/mm/aaaa");
        siembra.setConverter(new StringConverter<>() {
            @Override
            public String toString(java.time.LocalDate d) {
                return d == null ? "" : DMY.format(d);
            }

            @Override
            public java.time.LocalDate fromString(String s) {
                try {
                    return s == null || s.isBlank() ? null : java.time.LocalDate.parse(s.trim(), DMY);
                } catch (java.time.format.DateTimeParseException e) {
                    return null;
                }
            }
        });
        Label nota = new Label("Fecha de siembra ORIGINAL del lote de ese programa: los DDS de cada evento se cuentan "
                + "desde ella (antes de la siembra = DDS negativo). Se sugiere la de la primera aplicación.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        nota.setMinHeight(Region.USE_PREF_SIZE);
        Label sinAplic = new Label();
        sinAplic.getStyleClass().add("text-muted");
        // al elegir otro programa se sugieren nombre y fecha, salvo que el usuario ya los haya cambiado
        String[] sugerido = {"", null};
        t.seleccionado().addListener((o, a, x) -> {
            if (x == null) {
                return;
            }
            String n = "Plantilla base: " + x.nombre().trim();
            if (n.length() > ProtocolosServicio.MAX_NOMBRE) {
                n = n.substring(0, ProtocolosServicio.MAX_NOMBRE);
            }
            if (nombre.getText().isBlank() || nombre.getText().equals(sugerido[0])) {
                nombre.setText(n);
            }
            sugerido[0] = n;
            java.time.LocalDate anteriorSug = sugerido[1] == null ? null : java.time.LocalDate.parse(sugerido[1]);
            if (siembra.getValue() == null || siembra.getValue().equals(anteriorSug)) {
                siembra.setValue(x.primera());
            }
            sugerido[1] = x.primera() == null ? null : x.primera().toString();
            sinAplic.setText(x.aplicaciones() == 0 ? "Este programa no tiene aplicaciones." : x.aplicaciones()
                    + (x.aplicaciones() == 1 ? " aplicación → 1 evento" : " aplicaciones → " + x.aplicaciones()
                    + " eventos") + " · densidad " + String.format(Locale.US, "%,d", x.densidad()) + " plantas/ha");
        });
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, et("Nombre de la plantilla"), nombre);
        g.addRow(1, et("Fecha de siembra"), siembra);
        GridPane.setHgrow(nombre, Priority.ALWAYS);
        VBox campos = new VBox(8, buscar, t, sinAplic, g, nota);
        var puede = Bindings.createBooleanBinding(() -> t.seleccionado().get() != null
                && t.seleccionado().get().aplicaciones() > 0 && !nombre.getText().isBlank()
                && siembra.getValue() != null, t.seleccionado(), nombre.textProperty(), siembra.valueProperty());
        DialogosFX.formulario(raiz, "Crear plantilla desde un programa", campos, "Crear plantilla", puede, () -> {
            DesdePrograma.Programa x = t.seleccionado().get();
            String n = nombre.getText();
            java.time.LocalDate f = siembra.getValue();
            ejecutar(() -> servicio.crearDesdePrograma(x.id(), n, f), r -> creadaDesdePrograma(x, r),
                    "crear la plantilla");
        }, null, 860);
    }

    private void creadaDesdePrograma(DesdePrograma.Programa x, DesdePrograma.Resultado r) {
        // que la nueva se vea: filtro en su cultivo (o en todos)
        Cultivo f = cmbFiltro.getValue();
        if (f != null && f.id() != 0 && f.id() != x.idCultivo()) {
            ajustando = true;
            try {
                cmbFiltro.setValue(cmbFiltro.getItems().stream().filter(c -> c.id() == x.idCultivo()).findFirst()
                        .orElse(TODOS));
            } finally {
                ajustando = false;
            }
        }
        cargar(r.idProtocolo());
        StringBuilder m = new StringBuilder("Se creó la plantilla (folio ").append(r.idProtocolo()).append(") con ")
                .append(r.eventos()).append(r.eventos() == 1 ? " evento y " : " eventos y ").append(r.insumos())
                .append(r.insumos() == 1 ? " insumo" : " insumos").append(" desde «").append(x.nombre().trim())
                .append("».");
        if (r.preSiembra() > 0) {
            m.append("\n\n").append(r.preSiembra()).append(r.preSiembra() == 1 ? " evento queda" : " eventos quedan")
                    .append(" antes de la siembra (DDS negativo).");
        }
        if (r.sumados() > 0) {
            m.append("\n\n").append(r.sumados()).append(r.sumados() == 1 ? " insumo estaba repetido" : " insumos "
                    + "estaban repetidos").append(" en una misma aplicación del programa: se sumó la dosis en uno "
                    + "(revise ese programa).");
        }
        m.append("\n\nRevise en la ficha los meses de siembra (quedó todo el año) y el rendimiento, y use «Asignar "
                + "etapas» para llenar la fase fenológica de los eventos.");
        DialogosFX.informar(raiz, "Plantilla creada", m.toString());
    }

    // ------------------------------------------------------------------ utilidades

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
