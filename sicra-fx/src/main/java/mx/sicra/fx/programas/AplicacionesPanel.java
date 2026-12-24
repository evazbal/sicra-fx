package mx.sicra.fx.programas;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.insumos.InsumosSeleccionServicio;
import mx.sicra.core.nutricion.AnalisisSolucion;
import mx.sicra.core.nutricion.Composicion;
import mx.sicra.core.nutricion.Elementos;
import mx.sicra.core.nutricion.Semaforo;
import mx.sicra.core.nutricion.TotalesAplicacion;
import mx.sicra.core.programas.AnalisisAplicacion;
import mx.sicra.core.programas.AplicacionListado;
import mx.sicra.core.programas.DatosAplicacion;
import mx.sicra.core.programas.DestinoAplicacion;
import mx.sicra.core.programas.EncabezadoAplicacion;
import mx.sicra.core.programas.LotePrograma;
import mx.sicra.core.programas.MelgaDestino;
import mx.sicra.core.programas.ProgramaListado;
import mx.sicra.core.programas.ProgramasServicio;
import mx.sicra.core.programas.RenglonDiseno;
import mx.sicra.core.programas.ZonaProduccion;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.core.tema.PaletaSiCRA;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.MedidorFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Aplicaciones del programa» (PLAN «Diseño de Programas de nutrición», F3): lista de aplicaciones del
 * programa; encabezado (descripción, fecha, agua, etapa objetivo, observaciones); insumos elegidos con el selector
 * de varios y dosis editable en la tabla; contenido del insumo, totales, ppm, SAT, costo, semáforo, medidores de
 * CE/pH y alertas de la solución. Todos los cálculos salen del núcleo ({@link ProgramasServicio#analizar}), la
 * misma fuente que ProgNutUI y los reportes.
 */
final class AplicacionesPanel {

    private static final DecimalFormatSymbols MX = DecimalFormatSymbols.getInstance(Locale.of("es", "MX"));
    private static final DateTimeFormatter DMA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String[] MACROS = {"N", "P", "K", "Ca", "Mg", "S"};
    private static final String[] MICROS = {"Zn", "B", "Fe", "Cu", "Mn", "Mo", "Co", "Si", "Húm.", "Fúl."};
    private static final String[] RELACIONES = {"K", "N/K", "P/K", "Ca/K", "Mg/K", "S/K"};
    /** Lo que guarda el catálogo (% del producto): P, K, Ca y Mg como óxidos. */
    private static final String[] CONTENIDO = {"N", "P₂O₅", "K₂O", "CaO", "MgO", "S", "Zn", "B", "Fe", "Cu", "Mn",
        "Mo", "Co", "Si", "Húm.", "Fúl."};
    /** Las categorías que admite una aplicación (las mismas que el combo de ProgNutUI). */
    private static final String CATEGORIAS = "'ADHERENTE','BIOESTIMULANTE VEGETAL','ENRAIZADOR','FUNGICIDA',"
            + "'BACTERICIDA','HERBICIDA','INSECTICIDA','MEJORADOR DE SUELOS','NEMATICIDA','NUTRIENTE','RODENTICIDA',"
            + "'MAQUILAS','MANO DE OBRA','ENMIENDA'";
    private static final OpcionEtapa SIN_ETAPA = new OpcionEtapa(null, "(sin especificar)");

    /** Una etapa del combo: su clave en {@code cat_etapa_cultivo} y cómo se ve. */
    record OpcionEtapa(String clave, String texto) {
        @Override
        public String toString() {
            return texto;
        }
    }

    /** Un insumo de la aplicación con su dosis capturable. */
    static final class FilaInsumo {
        RenglonDiseno base;
        final ObjectProperty<Number> dosis;

        FilaInsumo(RenglonDiseno r) {
            base = r;
            dosis = new SimpleObjectProperty<>(r.dosis());
        }

        RenglonDiseno renglon() {
            Number d = dosis.get();
            return base.conDosis(d == null ? 0f : d.floatValue());
        }
    }

    /** Lo capturado, para saber si hay cambios. */
    private record Estado(String descripcion, LocalDate fecha, int agua, boolean objetivo, String etapa, String obs,
            List<String> insumos) {
    }

    private final ProgramasServicio servicio;
    private OpcionesProgramas opciones = OpcionesProgramas.minimas(0);
    private final DecimalFormat f2 = new DecimalFormat("#,##0.00", MX);

    // Lista
    private final TextField txtBuscar = new TextField();
    private final Label lblConteo = new Label();
    private final TablaFX<AplicacionListado> lista = new TablaFX<>();
    // Encabezado
    private final Label lblTitulo = new Label();
    private final TextField txtDescripcion = new TextField();
    private final DatePicker dpFecha = new DatePicker();
    private final TextField txtAgua = new TextField();
    private final CheckBox chkObjetivo = new CheckBox("Objetivo nutrimental");
    private final ComboBox<OpcionEtapa> cmbEtapa = new ComboBox<>();
    private final Button btnSugerir = new Button("Sugerir", new FontIcon("mdi2l-lightbulb-on-outline"));
    private final TextField txtObs = new TextField();
    private final Label lblBloqueo = new Label();
    private final Label lblMensaje = new Label();
    // Insumos
    private final TablaFX<FilaInsumo> tablaInsumos = new TablaFX<>();
    private final Button btnAgregar = new Button("Agregar insumos…", new FontIcon("mdi2p-playlist-plus"));
    private final Button btnQuitarInsumo = new Button("Quitar insumo", new FontIcon("mdi2m-minus-circle-outline"));
    private TableColumn<FilaInsumo, Number> colDosis;
    // Análisis
    private final Label lblContenido = new Label();
    private final Label[] totMacros = new Label[6];
    private final Label[] totMicros = new Label[10];
    private final Label[] ppm = new Label[6];
    private final Label lblCosto = new Label();
    private final Label lblSat = new Label();
    private final Label lblCat = new Label();
    private final Label[] semaforo = new Label[6];
    private final MedidorFX medidorCE = mx.sicra.fx.componentes.MedidoresSolucion.ce();
    private final MedidorFX medidorPH = mx.sicra.fx.componentes.MedidoresSolucion.ph();
    private final VBox alertas = new VBox(4);
    // Barra
    private final MenuButton btnMas = new MenuButton("Más acciones", new FontIcon("mdi2d-dots-horizontal"));
    private final MenuButton btnCatalogos = new MenuButton("Catálogos", new FontIcon("mdi2b-book-open-variant"));
    private final Button btnMezcla = new Button("Mezcla objetivo…", new FontIcon("mdi2f-flask-outline"));
    private final MenuButton btnImprimir = new MenuButton("Imprimir", new FontIcon("mdi2p-printer-outline"));
    private final MenuButton btnTexto = new MenuButton("Texto", new FontIcon("mdi2t-text-box-outline"));
    private final Button btnIA = new Button("Interpretar IA", new FontIcon("mdi2r-robot-outline"));
    private final BarraAccionesFX barra = new BarraAccionesFX();

    private final BorderPane vista = new BorderPane();
    private final SplitPane splitLista = new SplitPane();
    private final SplitPane splitCentro = new SplitPane();

    private final ObjectProperty<ProgramaListado> programa = new SimpleObjectProperty<>();
    /** Aplicación en el formulario (null = nueva). */
    private final ObjectProperty<AplicacionListado> actual = new SimpleObjectProperty<>();
    /** Actividades de campo que registraron la aplicación (> 0 = sus insumos no se cambian). */
    private final SimpleIntegerProperty actividades = new SimpleIntegerProperty();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private final StringProperty mensaje = new SimpleStringProperty("");
    private Estado cargado;
    private ZonaProduccion zona;
    private final Map<Integer, LinkedHashMap<String, String>> etapasPorCultivo = new HashMap<>();
    private boolean cargando;
    private boolean regresando;
    private int pedido;

    AplicacionesPanel(ProgramasServicio servicio) {
        this.servicio = servicio;
        construir();
    }

    Node vista() {
        return vista;
    }

    void configurar(OpcionesProgramas op) {
        this.opciones = op;
        btnMezcla.setVisible(op.mezclaObjetivo() != null);
        btnMezcla.setManaged(op.mezclaObjetivo() != null);
        btnSugerir.setVisible(op.sugerirEtapa() != null);
        btnSugerir.setManaged(op.sugerirEtapa() != null);
        btnCatalogos.getItems().clear();
        if (op.insumos() != null) {
            btnCatalogos.getItems().add(item("Insumos…", "mdi2p-package-variant", () -> enSwing(w -> op.insumos()
                    .accept(w, () -> Platform.runLater(this::refrescarInsumos)))));
        }
        if (op.precios() != null) {
            btnCatalogos.getItems().add(item("Precios…", "mdi2c-currency-usd", () -> enSwing(w -> op.precios()
                    .accept(w, () -> Platform.runLater(this::refrescarInsumos)))));
        }
        if (op.balanceNutricional() != null) {
            btnCatalogos.getItems().add(item("Zonas de producción (balance)…", "mdi2s-scale-balance",
                    () -> enSwing(w -> op.balanceNutricional().accept(w, () -> Platform.runLater(this::recargarZona)))));
        }
        btnCatalogos.setVisible(!btnCatalogos.getItems().isEmpty());
        btnCatalogos.setManaged(!btnCatalogos.getItems().isEmpty());
        boolean imprime = op.impresion() != null;
        for (javafx.scene.control.ButtonBase b : List.of(btnImprimir, btnTexto, btnIA)) {
            b.setVisible(imprime);
            b.setManaged(imprime);
        }
    }

    /** La aplicación del formulario (0 = ninguna o nueva). */
    int idActual() {
        return actual.get() == null ? 0 : actual.get().id();
    }

    /** Cambios sin guardar en la aplicación del formulario. */
    ReadOnlyBooleanProperty sucioProperty() {
        return sucio;
    }

    /** El programa cuyas aplicaciones se muestran ({@code null} = ninguno: la pestaña queda vacía). */
    void setPrograma(ProgramaListado p) {
        setPrograma(p, -1);
    }

    /** Como {@link #setPrograma(ProgramaListado)}, eligiendo esa aplicación («Ir a corregir»; -1 = la de siempre). */
    void setPrograma(ProgramaListado p, int idPreferida) {
        ProgramaListado antes = programa.get();
        boolean mismo = antes != null && p != null && antes.id() == p.id();
        programa.set(p);
        if (mismo && sucio.get()) {
            recargarZona();   // se volvió a guardar el programa: no perder lo capturado en la aplicación
            return;
        }
        sucio.set(false);
        if (p == null) {
            pedido++;
            lista.setDatos(List.of());
            limpiar();
            return;
        }
        cargarPrograma(p, idPreferida > 0 ? idPreferida : mismo && actual.get() != null ? actual.get().id() : -1);
    }

    // ------------------------------------------------------------------ construir

    private void construir() {
        // Lista de aplicaciones
        var fecha = lista.columnaTexto("Fecha", a -> a.fecha() == null ? "" : a.fecha().toString());
        fecha.setCellFactory(col -> new javafx.scene.control.TableCell<>() {
            @Override
            protected void updateItem(String iso, boolean vacia) {
                super.updateItem(iso, vacia);
                setText(vacia || iso == null || iso.isEmpty() ? null : DMA.format(LocalDate.parse(iso)));
            }
        });
        fecha.setPrefWidth(90);
        lista.columnaId("ID", AplicacionListado::id);
        lista.columnaTexto("Descripción", AplicacionListado::descripcion).setPrefWidth(200);
        lista.columnaEntero("Agua (L)", AplicacionListado::volAgua).setPrefWidth(75);
        lista.filtrarCon(txtBuscar.textProperty(), a -> a.id() + " " + a.descripcion() + " "
                + (a.fecha() == null ? "" : DMA.format(a.fecha())));
        lista.setMensajeVacio("El programa aún no tiene aplicaciones: capture una y pulse Guardar");
        lista.seleccionado().addListener((o, a, b) -> alCambiarSeleccion(b));
        lista.setContextMenu(new ContextMenu(
                item("Clonar aplicación", "mdi2c-content-copy", this::clonar),
                item("Mover a otro programa…", "mdi2f-folder-move-outline", this::mover),
                item("Quitar del programa", "mdi2m-minus-circle-outline", this::quitarDelPrograma)));
        txtBuscar.setPromptText("Buscar aplicación…");
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);
        lblConteo.getStyleClass().add("text-muted");
        lblConteo.setMinWidth(Region.USE_PREF_SIZE);
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int k = lista.filasVisibles().get();
            return k + (k == 1 ? " aplicación" : " aplicaciones");
        }, lista.filasVisibles()));
        HBox buscar = new HBox(8, txtBuscar, lblConteo);
        buscar.setAlignment(Pos.CENTER_LEFT);
        VBox izquierda = new VBox(8, buscar, lista);
        VBox.setVgrow(lista, Priority.ALWAYS);
        izquierda.setPadding(new Insets(10, 8, 0, 0));
        izquierda.setMinWidth(240);

        // Derecha: encabezado + insumos + análisis
        splitCentro.setOrientation(Orientation.VERTICAL);
        splitCentro.getItems().addAll(panelInsumos(), panelAnalisis());
        VBox derecha = new VBox(8, panelEncabezado(), splitCentro);
        VBox.setVgrow(splitCentro, Priority.ALWAYS);
        derecha.setPadding(new Insets(10, 0, 0, 8));

        splitLista.getItems().addAll(izquierda, derecha);
        SplitPane.setResizableWithParent(izquierda, false);
        DivisorFX.recordar(splitLista, "programas-aplicaciones-lista", 0.24);
        DivisorFX.recordar(splitCentro, "programas-aplicaciones-centro", 0.46);
        vista.setCenter(splitLista);
        vista.setBottom(barraInferior());

        // Cambios del usuario
        for (var p : List.of(txtDescripcion.textProperty(), txtObs.textProperty())) {
            p.addListener((o, a, b) -> revisar());
        }
        txtAgua.textProperty().addListener((o, a, b) -> {
            recalcular();
            revisar();
        });
        dpFecha.valueProperty().addListener((o, a, b) -> revisar());
        chkObjetivo.selectedProperty().addListener((o, a, b) -> revisar());
        cmbEtapa.valueProperty().addListener((o, a, b) -> revisar());
        tablaInsumos.getDatos().addListener((javafx.collections.ListChangeListener<FilaInsumo>) c -> {
            recalcular();
            revisar();
        });
        tablaInsumos.seleccionado().addListener((o, a, f) -> mostrarContenido(f));
        lblMensaje.textProperty().bind(mensaje);
        splitLista.disableProperty().bind(programa.isNull());   // la pestaña misma se deshabilita sin programa
    }

    private VBox panelEncabezado() {
        lblTitulo.getStyleClass().add("title-4");
        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> {
            AplicacionListado a = actual.get();
            return a == null ? "Nueva aplicación" : a.descripcion() + "  ·  No. " + a.id();
        }, actual));
        FormatosFX.aplicar(txtDescripcion, FormatosFX.texto(100, true));
        txtDescripcion.setPromptText("Descripción de la aplicación");
        FormatosFX.aplicar(txtAgua, FormatosFX.entero(7));
        txtAgua.setPromptText("litros");
        txtAgua.setAlignment(Pos.CENTER_RIGHT);
        txtAgua.setPrefColumnCount(7);
        FormatosFX.aplicar(txtObs, FormatosFX.texto(300, false));
        txtObs.setPromptText("Observaciones (opcional)");
        dpFecha.setPrefWidth(140);
        cmbEtapa.setMaxWidth(Double.MAX_VALUE);
        chkObjetivo.setTooltip(new Tooltip("Desmarque si la aplicación no busca nutrir (p. ej. un herbicida o un "
                + "fungicida): su aporte no cuenta como nutrición en los reportes de lo aplicado."));
        btnSugerir.setTooltip(new Tooltip("Etapa fenológica predominante (por plantas) de las melgas a la fecha"));
        btnSugerir.setOnAction(e -> sugerirEtapa(true));
        btnSugerir.disableProperty().bind(ocupado.or(dpFecha.valueProperty().isNull()));

        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(6);
        g.add(etiqueta("Descripción"), 0, 0);
        g.add(txtDescripcion, 1, 0, 3, 1);
        g.add(etiqueta("Fecha"), 4, 0);
        g.add(dpFecha, 5, 0);
        g.add(etiqueta("Agua (L)"), 6, 0);
        g.add(txtAgua, 7, 0);
        g.add(chkObjetivo, 8, 0);
        g.add(etiqueta("Etapa objetivo"), 0, 1);
        HBox etapa = new HBox(6, cmbEtapa, btnSugerir);
        HBox.setHgrow(cmbEtapa, Priority.ALWAYS);
        g.add(etapa, 1, 1);
        g.add(etiqueta("Observaciones"), 2, 1);
        g.add(txtObs, 3, 1, 6, 1);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(-1);
        ColumnConstraints crece = new ColumnConstraints();
        crece.setHgrow(Priority.ALWAYS);
        ColumnConstraints crece2 = new ColumnConstraints();
        crece2.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().setAll(new ColumnConstraints(), crece, new ColumnConstraints(), crece2);

        lblBloqueo.getStyleClass().add("aviso-bloqueo");
        lblBloqueo.setWrapText(true);
        lblBloqueo.setMaxWidth(Double.MAX_VALUE);
        lblBloqueo.visibleProperty().bind(actividades.greaterThan(0));
        lblBloqueo.managedProperty().bind(lblBloqueo.visibleProperty());
        lblBloqueo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = actividades.get();
            return (n == 1 ? "Esta aplicación ya se registró en 1 actividad de campo" : "Esta aplicación ya se "
                    + "registró en " + n + " actividades de campo") + ": puede cambiar su encabezado, pero no sus "
                    + "insumos ni dosis (lo aplicado en campo no cambia), ni quitarla o moverla del programa.";
        }, actividades));
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        return new VBox(6, lblTitulo, g, lblBloqueo);
    }

    private VBox panelInsumos() {
        BooleanBinding bloqueada = actividades.greaterThan(0);
        tablaInsumos.columnaTexto("Insumo", f -> f.base.nombre()).setPrefWidth(230);
        tablaInsumos.columnaTexto("Unidad", f -> f.base.unidad() == null ? "" : f.base.unidad()).setPrefWidth(62);
        var dosis = tablaInsumos.columnaEditableDecimal("Dosis", f -> f.dosis, 2)
                .validar((f, v) -> v == null || v.doubleValue() <= 0 ? "La dosis debe ser mayor a cero." : null)
                .editableSi(f -> actividades.get() == 0)
                .alCambiar(f -> {
                    tablaInsumos.refresh();
                    recalcular();
                    revisar();
                    mostrarContenido(tablaInsumos.seleccionado().get());
                });
        colDosis = dosis.columna();
        colDosis.setPrefWidth(80);
        tablaInsumos.columnaDecimal("Costo", f -> f.renglon().costoTotal(), 2).setPrefWidth(90);
        for (int i = 0; i < 6; i++) {
            int k = i;
            tablaInsumos.columnaDecimal(MACROS[i] + " (kg)", f -> macro(f.renglon().aporte(), k), 2).setPrefWidth(72);
        }
        for (int i = 0; i < 10; i++) {
            int k = i;
            tablaInsumos.columnaDecimal(MICROS[i] + " (g)", f -> micro(f.renglon().aporte(), k) * 1000, 2)
                    .setPrefWidth(78);
        }
        // 20 columnas: con su ancho y barra horizontal (insumo, dosis, costo y N–S a la vista, los micros al lado).
        tablaInsumos.setColumnResizePolicy(javafx.scene.control.TableView.UNCONSTRAINED_RESIZE_POLICY);
        tablaInsumos.setMensajeVacio("Pulse «Agregar insumos…» y escriba la dosis de cada uno en la tabla");
        tablaInsumos.setContextMenu(new ContextMenu(item("Quitar insumo", "mdi2m-minus-circle-outline",
                this::quitarInsumo)));

        btnAgregar.setOnAction(e -> agregarInsumos());
        btnAgregar.disableProperty().bind(ocupado.or(bloqueada));
        btnQuitarInsumo.setOnAction(e -> quitarInsumo());
        btnQuitarInsumo.disableProperty().bind(ocupado.or(bloqueada).or(tablaInsumos.seleccionado().isNull()));
        Label nota = new Label("Dosis por aplicación (kg o L por hectárea).");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox herramientas = new HBox(8, btnAgregar, btnQuitarInsumo, hueco, nota);
        herramientas.setAlignment(Pos.CENTER_LEFT);
        lblContenido.getStyleClass().add("text-muted");
        lblContenido.setWrapText(true);
        lblContenido.setMinHeight(Region.USE_PREF_SIZE);
        VBox v = new VBox(6, herramientas, tablaInsumos, lblContenido);
        VBox.setVgrow(tablaInsumos, Priority.ALWAYS);
        v.setMinHeight(150);
        return v;
    }

    private ScrollPane panelAnalisis() {
        // Totales: N–S en kg y ppm; micros, Si y ácidos en g. Con la unidad al inicio de cada fila.
        GridPane gt = rejilla();
        for (int i = 0; i < 6; i++) {
            gt.add(encabezado(MACROS[i]), i + 1, 0);
            totMacros[i] = valor("valor-total");
            gt.add(totMacros[i], i + 1, 1);
            ppm[i] = valor("valor-total");
            gt.add(ppm[i], i + 1, 2);
        }
        gt.add(unidadFila("kg"), 0, 1);
        gt.add(unidadFila("ppm"), 0, 2);
        for (int i = 0; i < 10; i++) {
            int f = 3 + (i / 5) * 2, c = i % 5 + 1;
            gt.add(encabezado(MICROS[i]), c, f);
            totMicros[i] = valor("valor-total");
            gt.add(totMicros[i], c, f + 1);
        }
        gt.add(unidadFila("g"), 0, 4);
        gt.add(unidadFila("g"), 0, 6);
        gt.getColumnConstraints().add(new ColumnConstraints());
        for (int i = 0; i < 6; i++) {
            gt.getColumnConstraints().add(crece());
        }
        Tooltip.install(ppm[0], new Tooltip("ppm = mg por litro de agua de la aplicación"));
        for (Label l : totMacros) {
            l.setMinWidth(Region.USE_PREF_SIZE);
        }
        for (Label l : ppm) {
            l.setMinWidth(Region.USE_PREF_SIZE);
        }
        for (Label l : totMicros) {
            l.setMinWidth(Region.USE_PREF_SIZE);
        }
        VBox cajaTotales = seccion("Totales de la aplicación (por hectárea)", gt, 450);

        // Solución y balance: medidores, costo, SAT, CaT y semáforo
        HBox medidores = new HBox(8, medidorCE, medidorPH);
        HBox.setHgrow(medidorCE, Priority.ALWAYS);
        HBox.setHgrow(medidorPH, Priority.ALWAYS);
        lblCosto.getStyleClass().add("valor-costo");
        lblCosto.setMaxWidth(Double.MAX_VALUE);
        lblCosto.setAlignment(Pos.CENTER);
        for (Label l : List.of(lblSat, lblCat)) {
            l.getStyleClass().add("valor-total");
            l.setMaxWidth(Double.MAX_VALUE);
            l.setAlignment(Pos.CENTER);
        }
        GridPane gk = rejilla();
        gk.add(encabezado("Costo"), 0, 0);
        gk.add(lblCosto, 0, 1);
        gk.add(encabezado("SAT (%)"), 1, 0);
        gk.add(lblSat, 1, 1);
        gk.add(encabezado("CaT"), 2, 0);
        gk.add(lblCat, 2, 1);
        gk.getColumnConstraints().setAll(crece(), crece(), crece());
        Tooltip.install(lblSat, new Tooltip("Sales totales: Σ dosis de nutrientes ÷ agua × 100"));
        Tooltip.install(lblCat, new Tooltip("Cantidad total de nutrientes: suma de las dosis de los insumos que aportan "
                + "nutrientes (los que entran a CE, pH y SAT)"));
        GridPane gs = rejilla();
        for (int i = 0; i < 6; i++) {
            gs.add(encabezado(RELACIONES[i]), i, 0);
            semaforo[i] = valor("semaforo-celda");
            gs.add(semaforo[i], i, 1);
            gs.getColumnConstraints().add(crece());
        }
        Tooltip.install(gs, new Tooltip("Semáforo de balance de la aplicación con la banda de la zona de producción"));
        VBox cajaSolucion = seccion("Solución y balance", new VBox(6, medidores, gk, gs), 330);
        VBox.setVgrow(medidores, Priority.ALWAYS);

        ScrollPane sa = new ScrollPane(alertas);
        sa.setFitToWidth(true);
        sa.getStyleClass().add("edge-to-edge");
        alertas.setPadding(new Insets(2));
        VBox cajaAlertas = seccion("Alertas de la solución", sa, 220);
        HBox.setHgrow(cajaAlertas, Priority.ALWAYS);

        HBox h = new HBox(12, cajaTotales, cajaSolucion, cajaAlertas);
        h.setPadding(new Insets(6, 0, 0, 0));
        ScrollPane sp = new ScrollPane(h);
        sp.setFitToWidth(true);
        sp.setFitToHeight(true);
        sp.getStyleClass().add("edge-to-edge");
        sp.setMinHeight(150);
        return sp;
    }

    private static Label unidadFila(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("text-muted");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private HBox barraInferior() {
        MenuItem clonar = item("Clonar aplicación", "mdi2c-content-copy", this::clonar);
        MenuItem guardarComo = item("Guardar como nueva…", "mdi2c-content-save-all-outline", this::guardarComo);
        MenuItem mover = item("Mover a otro programa…", "mdi2f-folder-move-outline", this::mover);
        MenuItem descartar = item("Descartar cambios", "mdi2u-undo", this::descartarCambios);
        BooleanBinding sinActual = actual.isNull().or(ocupado);
        clonar.disableProperty().bind(sinActual);
        guardarComo.disableProperty().bind(ocupado);
        mover.disableProperty().bind(sinActual.or(actividades.greaterThan(0)));
        descartar.disableProperty().bind(sucio.not().or(ocupado));
        btnMas.getItems().setAll(clonar, guardarComo, mover, new SeparatorMenuItem(), descartar);
        btnMas.disableProperty().bind(programa.isNull());
        btnMezcla.setOnAction(e -> mezclaObjetivo());
        btnMezcla.disableProperty().bind(ocupado);
        btnMezcla.setTooltip(new Tooltip("Calcula las dosis de una mezcla para un grado objetivo y la carga como "
                + "aplicación nueva"));

        barra.getNuevo().setText("Nueva");
        barra.getBorrar().setText("Quitar del programa");
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.borrarHabilitadoProperty().bind(actual.isNotNull().and(ocupado.not()).and(actividades.isEqualTo(0)));
        barra.guardarHabilitadoProperty().bind(sucio.and(mensaje.isEmpty()).and(ocupado.not()));
        barra.setOnNuevo(() -> descartarSiHayCambios(this::nueva));
        barra.setOnBorrar(this::quitarDelPrograma);
        barra.setOnGuardar(this::guardar);

        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        lblMensaje.setMaxWidth(420);
        menusImpresion();
        HBox h = new HBox(8, btnMas, btnImprimir, btnTexto, btnIA, btnCatalogos, btnMezcla, hueco, lblMensaje, barra);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setPadding(new Insets(10, 0, 0, 0));
        return h;
    }

    // ------------------------------------------------------------------ cargar

    private void cargarPrograma(ProgramaListado p, int idSeleccionar) {
        int miPedido = ++pedido;
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            LinkedHashMap<String, String> etapas = etapasPorCultivo.get(p.idCultivo());
            if (etapas == null) {
                etapas = servicio.etapasObjetivo(p.idCultivo());
            }
            ZonaProduccion z = servicio.zonas(p.idCultivo()).stream().filter(x -> x.id() == p.idZona()).findFirst()
                    .orElse(null);
            return new Object[]{etapas, z, servicio.aplicaciones(p.id())};
        }, r -> {
            if (miPedido != pedido) {
                return;
            }
            ocupado.set(false);
            @SuppressWarnings("unchecked")
            LinkedHashMap<String, String> etapas = (LinkedHashMap<String, String>) r[0];
            etapasPorCultivo.put(p.idCultivo(), etapas);
            zona = (ZonaProduccion) r[1];
            @SuppressWarnings("unchecked")
            List<AplicacionListado> apps = (List<AplicacionListado>) r[2];
            llenarEtapas(etapas, null);
            regresando = true;
            lista.setDatos(apps);
            regresando = false;
            int id = idSeleccionar > 0 ? idSeleccionar : apps.isEmpty() ? 0 : apps.get(0).id();
            if (id > 0 && lista.seleccionar(a -> a.id() == id)) {
                AplicacionListado sel = lista.seleccionado().get();
                if (sel != null && (actual.get() == null || actual.get().id() != sel.id() || idSeleccionar > 0)) {
                    cargarAplicacion(sel);
                }
            } else {
                nueva();
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(lista, "cargar las aplicaciones del programa", error);
        });
    }

    private void recargarZona() {
        ProgramaListado p = programa.get();
        if (p == null) {
            return;
        }
        TareaFX.ejecutar(() -> servicio.zonas(p.idCultivo()).stream().filter(x -> x.id() == p.idZona()).findFirst()
                .orElse(null), z -> {
                    zona = z;
                    recalcular();
                }, error -> DialogosFX.fallo(lista, "cargar la zona de producción", error));
    }

    private void alCambiarSeleccion(AplicacionListado a) {
        if (regresando || a == null) {
            return;
        }
        if (actual.get() != null && actual.get().id() == a.id()) {
            return;
        }
        if (sucio.get()) {
            DialogosFX.confirmar(lista, "Cambios sin guardar", "La aplicación tiene cambios sin guardar. "
                    + "¿Descartarlos?", "Descartar", true, () -> cargarAplicacion(a), () -> {
                        regresando = true;
                        AplicacionListado volver = actual.get();
                        if (volver == null) {
                            lista.getSelectionModel().clearSelection();
                        } else {
                            lista.seleccionar(x -> x.id() == volver.id());
                        }
                        regresando = false;
                    });
            return;
        }
        cargarAplicacion(a);
    }

    private void cargarAplicacion(AplicacionListado a) {
        int miPedido = ++pedido;
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.encabezado(a.id()).orElse(null), servicio.diseno(a.id()),
            servicio.actividadesDeAplicacion(a.id())}, r -> {
                if (miPedido != pedido) {
                    return;
                }
                ocupado.set(false);
                EncabezadoAplicacion e = (EncabezadoAplicacion) r[0];
                if (e == null) {
                    DialogosFX.avisar(lista, "Aplicaciones", "La aplicación ya no existe.");
                    setPrograma(programa.get());
                    return;
                }
                @SuppressWarnings("unchecked")
                List<RenglonDiseno> diseno = (List<RenglonDiseno>) r[1];
                actual.set(a);
                actividades.set((Integer) r[2]);
                cargando = true;
                txtDescripcion.setText(e.descripcion());
                dpFecha.setValue(e.fecha());
                txtAgua.setText(e.volAgua() > 0 ? String.valueOf(e.volAgua()) : "");
                chkObjetivo.setSelected(e.objetivoNutrimental());
                seleccionarEtapa(e.etapaObjetivo());
                txtObs.setText(e.observaciones() == null ? "" : e.observaciones());
                tablaInsumos.setDatos(diseno.stream().map(FilaInsumo::new).toList());
                cargando = false;
                cargado = estado();
                sucio.set(false);
                recalcular();
                revisar();
                if (!tablaInsumos.getDatos().isEmpty()) {
                    tablaInsumos.getSelectionModel().select(0);
                } else {
                    mostrarContenido(null);
                }
            }, error -> {
                ocupado.set(false);
                DialogosFX.fallo(lista, "cargar la aplicación", error);
            });
    }

    private void limpiar() {
        actual.set(null);
        actividades.set(0);
        cargando = true;
        txtDescripcion.clear();
        dpFecha.setValue(LocalDate.now());
        txtAgua.clear();
        chkObjetivo.setSelected(true);
        cmbEtapa.setValue(SIN_ETAPA);
        txtObs.clear();
        tablaInsumos.setDatos(List.of());
        cargando = false;
        cargado = estado();
        sucio.set(false);
        mensaje.set("");
        recalcular();
        mostrarContenido(null);
    }

    /** Formulario en blanco para una aplicación nueva (fecha de hoy y su etapa sugerida). */
    private void nueva() {
        regresando = true;
        lista.getSelectionModel().clearSelection();
        regresando = false;
        limpiar();
        sugerirEtapa(false);
        Platform.runLater(txtDescripcion::requestFocus);
    }

    // ------------------------------------------------------------------ etapa objetivo

    private void llenarEtapas(Map<String, String> etapas, String seleccion) {
        boolean antes = cargando;
        cargando = true;
        List<OpcionEtapa> l = new ArrayList<>();
        l.add(SIN_ETAPA);
        etapas.forEach((k, v) -> l.add(new OpcionEtapa(k, v)));
        cmbEtapa.getItems().setAll(l);
        cmbEtapa.setValue(SIN_ETAPA);
        cargando = antes;
        if (seleccion != null) {
            seleccionarEtapa(seleccion);
        }
    }

    /** Selecciona la etapa guardada; si ya no está en el catálogo del cultivo, se agrega tal cual (no se pierde). */
    private void seleccionarEtapa(String clave) {
        if (clave == null || clave.isBlank()) {
            cmbEtapa.setValue(SIN_ETAPA);
            return;
        }
        for (OpcionEtapa o : cmbEtapa.getItems()) {
            if (clave.equals(o.clave())) {
                cmbEtapa.setValue(o);
                return;
            }
        }
        OpcionEtapa o = new OpcionEtapa(clave, clave.replace('_', ' ').toLowerCase(Locale.ROOT) + " (no está en el "
                + "catálogo)");
        cmbEtapa.getItems().add(o);
        cmbEtapa.setValue(o);
    }

    /** @param avisar {@code true} = el usuario la pidió (avisa si no hay datos o si las melgas difieren) */
    private void sugerirEtapa(boolean avisar) {
        ProgramaListado p = programa.get();
        LocalDate f = dpFecha.getValue();
        if (opciones.sugerirEtapa() == null || p == null || f == null) {
            return;
        }
        int idApl = actual.get() == null ? 0 : actual.get().id();
        int miPedido = pedido;
        TareaFX.ejecutar(() -> Objects.requireNonNullElse(opciones.sugerirEtapa().sugerir(p.id(), idApl, f),
                new OpcionesProgramas.EtapaSugerida(null, false)), s -> {
                    if (miPedido != pedido) {
                        return;
                    }
                    if (s.clave() == null) {
                        if (avisar) {
                            DialogosFX.avisar(lista, "Etapa objetivo", "No se pudo sugerir: las melgas del lote no "
                                    + "tienen etapa registrada a esa fecha (o el programa no está asignado a un lote).");
                        }
                        return;
                    }
                    boolean limpio = !sucio.get();
                    seleccionarEtapa(s.clave());
                    if (limpio && actual.get() == null) {
                        cargado = estado();   // la sugerencia automática no es un cambio del usuario
                        revisar();
                    }
                    if (avisar && s.heterogenea()) {
                        DialogosFX.informar(lista, "Etapa objetivo", "Las melgas están en etapas distintas a esa "
                                + "fecha: se sugiere la predominante (por número de plantas). Revise si la aplicación "
                                + "va solo a algunas melgas.");
                    }
                }, error -> {
                    if (avisar) {
                        DialogosFX.fallo(lista, "sugerir la etapa objetivo", error);
                    }
                });
    }

    // ------------------------------------------------------------------ insumos

    private void agregarInsumos() {
        Set<Integer> ya = new java.util.HashSet<>();
        tablaInsumos.getDatos().forEach(f -> ya.add(f.base.idInsumo()));
        var op = new OpcionesSelectorInsumos(InsumosSeleccionServicio.categorias(CATEGORIAS), opciones.idEmpresa(), 0,
                false, false, false, true, true, ya, "ProgramasNutricion", opciones.idUsuario());
        enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos a la aplicación", op);
            Platform.runLater(() -> r.ifPresent(this::anadir));
        });
    }

    private void anadir(List<InsumoElegible> elegidos) {
        Set<Integer> ya = new java.util.HashSet<>();
        tablaInsumos.getDatos().forEach(f -> ya.add(f.base.idInsumo()));
        List<Integer> nuevos = new ArrayList<>();
        int repetidos = 0;
        for (InsumoElegible i : elegidos) {
            if (ya.contains(i.id()) || nuevos.contains(i.id())) {
                repetidos++;
            } else {
                nuevos.add(i.id());
            }
        }
        int primero = elegidos.isEmpty() ? 0 : elegidos.get(0).id();
        int rep = repetidos;
        if (nuevos.isEmpty()) {
            seleccionarInsumo(primero);
            DialogosFX.notificar(lista, rep == 1 ? "El insumo ya estaba en la aplicación"
                    : "Los insumos ya estaban en la aplicación");
            return;
        }
        ejecutar(() -> servicio.paraAnadir(nuevos), renglones -> {
            renglones.forEach(r -> tablaInsumos.getDatos().add(new FilaInsumo(r)));
            seleccionarInsumo(nuevos.get(0));
            tablaInsumos.requestFocus();
            tablaInsumos.getFocusModel().focus(tablaInsumos.getSelectionModel().getSelectedIndex(), colDosis);
            DialogosFX.notificar(lista, (renglones.size() == 1 ? "1 insumo agregado" : renglones.size()
                    + " insumos agregados") + (rep > 0 ? " · " + rep + " ya estaba" + (rep == 1 ? "" : "n") : "")
                    + ": escriba su dosis");
        }, "agregar los insumos");
    }

    private void seleccionarInsumo(int idInsumo) {
        tablaInsumos.seleccionar(f -> f.base.idInsumo() == idInsumo);
    }

    private void quitarInsumo() {
        FilaInsumo f = tablaInsumos.seleccionado().get();
        if (f == null || actividades.get() > 0) {
            return;
        }
        tablaInsumos.getDatos().remove(f);
    }

    /** Tras Insumos o Precios: vuelve a leer composición y precio de los insumos de la tabla (conserva la dosis). */
    private void refrescarInsumos() {
        List<Integer> ids = tablaInsumos.getDatos().stream().map(f -> f.base.idInsumo()).toList();
        if (ids.isEmpty()) {
            return;
        }
        TareaFX.ejecutar(() -> servicio.paraAnadir(ids), renglones -> {
            Map<Integer, RenglonDiseno> por = new HashMap<>();
            renglones.forEach(r -> por.put(r.idInsumo(), r));
            for (FilaInsumo f : tablaInsumos.getDatos()) {
                RenglonDiseno r = por.get(f.base.idInsumo());
                if (r != null) {
                    f.base = r;
                }
            }
            tablaInsumos.refresh();
            recalcular();
            mostrarContenido(tablaInsumos.seleccionado().get());
        }, error -> DialogosFX.fallo(lista, "actualizar los insumos", error));
    }

    /**
     * Contenido del insumo seleccionado en una línea: lo que declara el catálogo (% del producto; P, K, Ca y Mg como
     * óxidos) y el ingrediente activo de húmicos, fúlvicos y silicio — todo lo que aporta (regla única del núcleo).
     */
    private void mostrarContenido(FilaInsumo f) {
        if (f == null) {
            lblContenido.setText("Seleccione un insumo para ver su contenido.");
            return;
        }
        Composicion c = f.base.composicion();
        float[] v = c == null ? new float[16] : new float[]{c.n(), c.p2o5(), c.k2o(), c.cao(), c.mgo(), c.s(), c.zn(),
            c.b(), c.fe(), c.cu(), c.mn(), c.mo(), c.co(), c.si(), c.humicos(), c.fulvicos()};
        List<String> partes = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            if (v[i] > 0) {
                partes.add(CONTENIDO[i] + " " + f2.format(v[i]));
            }
        }
        double[] ia = {f.base.siIngAct(), f.base.humIngAct(), f.base.fulIngAct()};
        String[] nia = {"Si", "Húm.", "Fúl."};
        for (int i = 0; i < 3; i++) {
            if (ia[i] > 0) {
                partes.add(nia[i] + " " + f2.format(ia[i] * 100) + " (ingrediente activo)");
            }
        }
        lblContenido.setText("Contenido de " + f.base.nombre() + " (% del producto): "
                + (partes.isEmpty() ? "no declara nutrientes." : String.join("  ·  ", partes)));
    }

    // ------------------------------------------------------------------ calcular

    private int agua() {
        try {
            return txtAgua.getText().isBlank() ? 0 : Integer.parseInt(txtAgua.getText().trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private List<RenglonDiseno> renglones() {
        return tablaInsumos.getDatos().stream().map(FilaInsumo::renglon).toList();
    }

    private void recalcular() {
        if (cargando) {
            return;
        }
        List<RenglonDiseno> d = renglones();
        if (d.isEmpty()) {
            mostrar(null);
            return;
        }
        mostrar(ProgramasServicio.analizar(d, agua(), zona == null ? null : zona.rangos()));
    }

    private void mostrar(AnalisisAplicacion a) {
        TotalesAplicacion t = a == null ? null : a.totales();
        Elementos e = t == null ? null : t.aporte();
        double[] pp = t == null ? null : new double[]{t.ppmN(), t.ppmP(), t.ppmK(), t.ppmCa(), t.ppmMg(), t.ppmS()};
        for (int i = 0; i < 6; i++) {
            totMacros[i].setText(e == null ? "" : f2.format(macro(e, i)));
            ppm[i].setText(t == null ? "" : f2.format(pp[i]));
        }
        for (int i = 0; i < 10; i++) {
            totMicros[i].setText(e == null ? "" : f2.format(micro(e, i)));
        }
        lblCosto.setText(t == null ? "" : "$" + f2.format(t.costo()));
        lblSat.setText(t == null ? "" : f2.format(t.sat()));
        lblCat.setText(t == null ? "" : f2.format(t.cat()));
        pintarSemaforo(a == null ? null : a.semaforo());
        AnalisisSolucion s = a == null ? null : a.solucion();
        medidorCE.setValor(s == null ? Double.NaN : s.ce());
        medidorPH.setValor(s == null ? Double.NaN : s.ph());
        mostrarAlertas(s);
    }

    private static double macro(Elementos e, int i) {
        return switch (i) {
            case 0 -> e.n();
            case 1 -> e.p();
            case 2 -> e.k();
            case 3 -> e.ca();
            case 4 -> e.mg();
            default -> e.s();
        };
    }

    /** Micro i del {@link Elementos}: en un renglón viene en kg (la tabla lo pasa a g); en los totales, ya en g. */
    private static double micro(Elementos e, int i) {
        return switch (i) {
            case 0 -> e.zn();
            case 1 -> e.b();
            case 2 -> e.fe();
            case 3 -> e.cu();
            case 4 -> e.mn();
            case 5 -> e.mo();
            case 6 -> e.co();
            case 7 -> e.si();
            case 8 -> e.hum();
            default -> e.ful();
        };
    }

    private void pintarSemaforo(Semaforo s) {
        Semaforo.Celda[] celdas = s == null ? null : new Semaforo.Celda[]{s.k(), s.n(), s.p(), s.ca(), s.mg(), s.s()};
        for (int i = 0; i < 6; i++) {
            Label l = semaforo[i];
            l.getStyleClass().removeAll("verde", "amarillo", "rojo");
            if (celdas == null) {
                l.setText("");
                continue;
            }
            l.setText(celdas[i].texto());
            switch (celdas[i].color()) {
                case VERDE -> l.getStyleClass().add("verde");
                case AMARILLO -> l.getStyleClass().add("amarillo");
                case ROJO -> l.getStyleClass().add("rojo");
                default -> { }
            }
        }
    }

    private void mostrarAlertas(AnalisisSolucion s) {
        alertas.getChildren().clear();
        if (s == null) {
            Label l = new Label("Agregue nutrientes para revisar la solución.");
            l.getStyleClass().add("text-muted");
            alertas.getChildren().add(l);
            return;
        }
        if (s.alertas().isEmpty()) {
            alertas.getChildren().add(alerta("Sin alertas de compatibilidad o solubilidad. Balance iónico aceptable.",
                    "adecuada"));
            return;
        }
        for (AnalisisSolucion.Alerta a : s.alertas()) {
            alertas.getChildren().add(alerta(a.texto(), switch (a.nivel()) {
                case RIESGO -> "riesgo";
                case PRECAUCION -> "precaucion";
                case AVISO -> "aviso";
                case ADECUADA -> "adecuada";
                case INFO -> "info";
                default -> "neutra";
            }));
        }
    }

    private static Label alerta(String texto, String nivel) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.setMaxWidth(Double.MAX_VALUE);
        l.getStyleClass().addAll("alerta-solucion", nivel);
        return l;
    }

    // ------------------------------------------------------------------ validar

    private Estado estado() {
        OpcionEtapa e = cmbEtapa.getValue();
        String desc = txtDescripcion.getText() == null ? "" : txtDescripcion.getText().trim().replaceAll("\\s+", " ")
                .toUpperCase(Locale.ROOT);
        String obs = txtObs.getText() == null ? "" : txtObs.getText().trim();
        List<String> ins = tablaInsumos.getDatos().stream().map(f -> f.base.idInsumo() + ":" + f.renglon().dosis())
                .toList();
        return new Estado(desc, dpFecha.getValue(), agua(), chkObjetivo.isSelected(), e == null ? null : e.clave(),
                obs, ins);
    }

    private DatosAplicacion capturados() {
        ProgramaListado p = programa.get();
        OpcionEtapa e = cmbEtapa.getValue();
        return new DatosAplicacion(p == null ? 0 : p.id(), p == null ? 0 : p.idZona(), txtDescripcion.getText(),
                dpFecha.getValue(), agua(), p == null ? 0 : p.densidad(), chkObjetivo.isSelected(),
                e == null ? null : e.clave(), txtObs.getText());
    }

    private void revisar() {
        if (cargando) {
            return;
        }
        boolean cambio = !Objects.equals(estado(), cargado);
        sucio.set(cambio);
        if (!cambio) {
            mensaje.set("");
            return;
        }
        try {
            ProgramasServicio.validarAplicacion(capturados(), renglones());
            mensaje.set("");
        } catch (ErrorNegocio e) {
            mensaje.set(e.getMessage());
        }
    }

    private void descartarSiHayCambios(Runnable accion) {
        if (!sucio.get()) {
            accion.run();
            return;
        }
        DialogosFX.confirmar(lista, "Cambios sin guardar", "La aplicación tiene cambios sin guardar. ¿Descartarlos?",
                "Descartar", true, accion);
    }

    private void descartarCambios() {
        descartarSiHayCambios(() -> {
            AplicacionListado a = actual.get();
            if (a == null) {
                nueva();
            } else {
                cargarAplicacion(a);
            }
        });
    }

    // ------------------------------------------------------------------ guardar

    private void guardar() {
        guardar(null);
    }

    /** Guarda y, si se guardó, corre {@code despues} con el id de la aplicación (ya con su área si es nueva). */
    private void guardar(java.util.function.IntConsumer despues) {
        if (!tablaInsumos.confirmarEdicion()) {
            return;
        }
        DatosAplicacion d = capturados();
        List<RenglonDiseno> ins = renglones();
        AplicacionListado a = actual.get();
        if (a == null) {
            ejecutar(() -> servicio.crearAplicacion(opciones.idEmpresa(), d, ins), g -> {
                DialogosFX.notificar(lista, "Aplicación registrada");
                sucio.set(false);
                pedirDestino(g.id(), d.descripcion(), () -> {
                    recargar(g.id());
                    if (despues != null) {
                        despues.accept(g.id());
                    }
                });
            }, "registrar la aplicación");
            return;
        }
        ejecutar(() -> servicio.actualizarAplicacion(a.id(), d, ins), g -> {
            sucio.set(false);
            if (g.insumosGuardados()) {
                DialogosFX.notificar(lista, "Aplicación actualizada");
            } else {
                DialogosFX.informar(lista, "Aplicación actualizada", "Se guardó el encabezado. Los insumos no se "
                        + "cambiaron porque la aplicación ya se registró en actividades de campo.");
            }
            recargar(a.id());
            if (despues != null) {
                despues.accept(a.id());
            }
        }, "guardar la aplicación");
    }

    private void guardarComo() {
        if (!tablaInsumos.confirmarEdicion()) {
            return;
        }
        TextField nombre = new TextField();
        FormatosFX.aplicar(nombre, FormatosFX.texto(100, true));
        String base = txtDescripcion.getText().trim();
        String sug = base.isEmpty() ? "" : base + " (COPIA)";
        nombre.setText(sug.length() > 100 ? sug.substring(0, 100) : sug);
        Label ayuda = new Label("Se guarda como aplicación nueva del programa, con lo capturado (encabezado e "
                + "insumos); la actual queda como estaba.");
        ayuda.setWrapText(true);
        ayuda.getStyleClass().add("text-muted");
        VBox campos = new VBox(8, ayuda, etiqueta("Descripción de la nueva"), nombre);
        DialogosFX.formulario(lista, "Guardar como nueva", campos, "Guardar", nombre.textProperty().isNotEmpty(),
                () -> {
                    DatosAplicacion c = capturados();
                    DatosAplicacion d = new DatosAplicacion(c.idPrograma(), c.idZona(), nombre.getText(), c.fecha(),
                            c.volAgua(), c.densidad(), c.objetivoNutrimental(), c.etapaObjetivo(), c.observaciones());
                    List<RenglonDiseno> ins = renglones();
                    ejecutar(() -> servicio.crearAplicacion(opciones.idEmpresa(), d, ins), g -> {
                        DialogosFX.notificar(lista, "Aplicación nueva registrada");
                        sucio.set(false);
                        pedirDestino(g.id(), ProgramasServicio.validarAplicacion(d, ins).descripcion(),
                                () -> recargar(g.id()));
                    }, "guardar la aplicación nueva");
                });
        Platform.runLater(nombre::requestFocus);
    }

    private void recargar(int idSeleccionar) {
        ProgramaListado p = programa.get();
        if (p != null) {
            actual.set(null);
            cargarPrograma(p, idSeleccionar);
        }
    }

    /**
     * Área de la aplicación NUEVA (como ProgNutUI): todo el lote o algunas melgas. Si el programa no tiene lote o se
     * cancela, queda «sin definir» (se define después en Melgas destino).
     */
    private void pedirDestino(int idAplicacion, String descripcion, Runnable despues) {
        ProgramaListado p = programa.get();
        TareaFX.ejecutar(() -> {
            var lote = servicio.loteDelPrograma(p.id());
            return new Object[]{lote.orElse(null), lote.isEmpty() ? List.of()
                    : servicio.melgasDestino(lote.get().id(), idAplicacion)};
        }, r -> {
            LotePrograma lote = (LotePrograma) r[0];
            if (lote == null) {
                DialogosFX.informar(lista, "Área de aplicación", "El programa aún no está asignado a un lote: el área "
                        + "de «" + descripcion + "» queda pendiente y se define en Melgas destino cuando el lote "
                        + "exista.");
                despues.run();
                return;
            }
            @SuppressWarnings("unchecked")
            List<MelgaDestino> melgas = (List<MelgaDestino>) r[1];
            dialogoDestino(idAplicacion, descripcion, lote, melgas, despues);
        }, error -> {
            DialogosFX.fallo(lista, "revisar el lote del programa", error);
            despues.run();
        });
    }

    /** Una melga en el diálogo de área, con su casilla. */
    static final class MelgaMarcable {
        final MelgaDestino melga;
        final BooleanProperty marcada;

        MelgaMarcable(MelgaDestino m) {
            melga = m;
            marcada = new SimpleBooleanProperty(m.seleccionada());
        }
    }

    private void dialogoDestino(int idAplicacion, String descripcion, LotePrograma lote, List<MelgaDestino> melgas,
            Runnable despues) {
        ToggleGroup grupo = new ToggleGroup();
        RadioButton todo = new RadioButton("Todo el lote");
        RadioButton algunas = new RadioButton("Algunas melgas");
        todo.setToggleGroup(grupo);
        algunas.setToggleGroup(grupo);
        todo.setSelected(true);
        algunas.setDisable(melgas.isEmpty());
        TablaFX<MelgaMarcable> t = new TablaFX<>();
        t.columnaCasilla("", m -> m.marcada).columna().setPrefWidth(36);
        t.columnaTexto("Melga", m -> m.melga.identificacion()).setPrefWidth(120);
        t.columnaDecimal("Superficie (ha)", m -> m.melga.superficie(), 2).setPrefWidth(110);
        t.columnaEntero("Plantas", m -> m.melga.plantas()).setPrefWidth(90);
        List<MelgaMarcable> filas = melgas.stream().map(MelgaMarcable::new).toList();
        t.setDatos(filas);
        t.setPrefHeight(240);
        t.setMensajeVacio("El lote no tiene melgas activas registradas");
        t.disableProperty().bind(algunas.selectedProperty().not());
        javafx.beans.Observable[] deps = new javafx.beans.Observable[filas.size() + 1];
        deps[0] = algunas.selectedProperty();
        for (int i = 0; i < filas.size(); i++) {
            deps[i + 1] = filas.get(i).marcada;
        }
        BooleanBinding listo = Bindings.createBooleanBinding(() -> !algunas.isSelected()
                || filas.stream().anyMatch(m -> m.marcada.get()), deps);
        Label que = new Label("¿A qué área se aplicará «" + descripcion + "»?\nLote " + lote.nombre()
                + (lote.ciclo().isBlank() ? "" : "  (ciclo " + lote.ciclo() + ")")
                + ". Se puede cambiar después en Melgas destino.");
        que.setWrapText(true);
        VBox campos = new VBox(8, que, new HBox(16, todo, algunas), t);
        DialogosFX.formulario(lista, "Área de aplicación", campos, "Guardar área", listo, () -> {
            DestinoAplicacion modo = todo.isSelected() ? DestinoAplicacion.TODO_LOTE : DestinoAplicacion.ALGUNAS_MELGAS;
            List<Integer> ids = filas.stream().filter(m -> m.marcada.get()).map(m -> m.melga.id()).toList();
            ejecutar(() -> {
                servicio.guardarDestino(idAplicacion, modo, ids);
                return 0;
            }, x -> despues.run(), "guardar el área de la aplicación");
        }, () -> {
            DialogosFX.informar(lista, "Área de aplicación", "El área de «" + descripcion + "» queda pendiente: "
                    + "defínala en Melgas destino.");
            despues.run();
        }, 480);
    }

    // ------------------------------------------------------------------ acciones

    /**
     * La aplicación sobre la que actúan Clonar / Quitar / Mover: la de la fila elegida en la lista (el menú
     * contextual selecciona la fila bajo el cursor, como ProgNutUI); si no hay fila, la del formulario.
     */
    private AplicacionListado elegida() {
        AplicacionListado a = lista.seleccionado().get();
        return a != null ? a : actual.get();
    }

    private void clonar() {
        AplicacionListado a = elegida();
        if (a == null) {
            return;
        }
        descartarSiHayCambios(() -> ejecutar(() -> servicio.clonarAplicacion(a.id(), opciones.idEmpresa()), id -> {
            DialogosFX.notificar(lista, "Aplicación clonada (va a todo el lote)");
            sucio.set(false);
            recargar(id);
        }, "clonar la aplicación"));
    }

    private void quitarDelPrograma() {
        AplicacionListado a = elegida();
        if (a == null) {
            return;
        }
        DialogosFX.confirmar(lista, "Quitar del programa", "¿Quitar «" + a.descripcion() + "» del programa?\n\nLa "
                + "aplicación no se borra: queda fuera de todo programa.", "Quitar", true,
                () -> ejecutar(() -> {
                    servicio.quitarAplicacionDelPrograma(a.id());
                    return 0;
                }, x -> {
                    DialogosFX.notificar(lista, "Aplicación quitada del programa");
                    sucio.set(false);
                    recargar(0);
                }, "quitar la aplicación del programa"));
    }

    private void mover() {
        AplicacionListado a = elegida();
        ProgramaListado p = programa.get();
        if (a == null || p == null) {
            return;
        }
        descartarSiHayCambios(() -> {
            ocupado.set(true);
            TareaFX.ejecutar(() -> new Object[]{servicio.motivoNoMovible(a.id(), "mover a otro programa"),
                servicio.programas(opciones.idEmpresa())}, r -> {
                ocupado.set(false);
                if (r[0] != null) {   // como ProgNutUI: se revisa antes de abrir la lista de programas
                    DialogosFX.avisar(lista, "Mover a otro programa", (String) r[0]);
                    return;
                }
                @SuppressWarnings("unchecked")
                List<ProgramaListado> todos = (List<ProgramaListado>) r[1];
                TablaFX<ProgramaListado> t = new TablaFX<>();
                t.columnaTexto("Programa", ProgramaListado::nombre).setPrefWidth(200);
                t.columnaTexto("Ciclo", ProgramaListado::ciclo).setPrefWidth(80);
                t.columnaTexto("Variedad", ProgramaListado::variedad).setPrefWidth(80);
                t.columnaEntero("Densidad", ProgramaListado::densidad).setPrefWidth(75);
                t.columnaTexto("Zona", ProgramaListado::zona).setPrefWidth(110);
                t.setDatos(todos.stream().filter(x -> x.id() != p.id()).toList());
                TextField buscar = new TextField();
                buscar.setPromptText("Buscar programa…");
                t.filtrarCon(buscar.textProperty(), x -> x.nombre() + " " + x.ciclo() + " " + x.variedad() + " "
                        + x.zona() + " " + x.cultivo());
                t.setPrefHeight(280);
                Label ayuda = new Label("«" + a.descripcion() + "» pasará al programa elegido con su zona de "
                        + "producción y su densidad.");
                ayuda.setWrapText(true);
                VBox campos = new VBox(8, ayuda, buscar, t);
                DialogosFX.formulario(lista, "Mover a otro programa", campos, "Mover", t.seleccionado().isNotNull(),
                        () -> {
                            ProgramaListado destino = t.seleccionado().get();
                            ejecutar(() -> {
                                servicio.moverAplicacion(a.id(), p.id(), destino);
                                return 0;
                            }, x -> {
                                DialogosFX.notificar(lista, "Aplicación movida a «" + destino.nombre() + "»");
                                sucio.set(false);
                                recargar(0);
                            }, "mover la aplicación");
                        }, null, 600);
                Platform.runLater(buscar::requestFocus);
            }, error -> {
                ocupado.set(false);
                DialogosFX.fallo(lista, "cargar los programas", error);
            });
        });
    }

    private void mezclaObjetivo() {
        ProgramaListado p = programa.get();
        if (p == null || opciones.mezclaObjetivo() == null) {
            return;
        }
        enSwing(w -> opciones.mezclaObjetivo().abrir(w, p.idCultivo(), (dosis, vol) -> Platform.runLater(
                () -> descartarSiHayCambios(() -> cargarMezcla(dosis, vol)))));
    }

    /** Carga la mezcla calculada como aplicación NUEVA (dosis a 2 decimales); el usuario la revisa y guarda. */
    private void cargarMezcla(List<OpcionesProgramas.DosisMezcla> dosis, Double vol) {
        if (dosis == null || dosis.isEmpty()) {
            return;
        }
        List<Integer> ids = dosis.stream().map(OpcionesProgramas.DosisMezcla::idInsumo).distinct().toList();
        ejecutar(() -> servicio.paraAnadir(ids), renglones -> {
            nueva();
            Map<Integer, Double> por = new HashMap<>();
            dosis.forEach(d -> por.merge(d.idInsumo(), d.dosis(), Double::sum));
            List<FilaInsumo> filas = new ArrayList<>();
            for (RenglonDiseno r : renglones) {
                double d = Math.round(por.getOrDefault(r.idInsumo(), 0d) * 100.0) / 100.0;
                filas.add(new FilaInsumo(r.conDosis((float) d)));
            }
            txtDescripcion.setText("MEZCLA OBJETIVO");
            if (vol != null && vol > 0) {
                txtAgua.setText(String.valueOf(Math.round(vol)));
            }
            tablaInsumos.setDatos(filas);
            revisar();
            DialogosFX.informar(lista, "Mezcla objetivo", "Se cargó la mezcla como aplicación nueva. Revise la dosis "
                    + "de cada insumo y el volumen de agua (en modo sólido las dosis son kg por tonelada de mezcla) y "
                    + "pulse Guardar.");
        }, "cargar la mezcla objetivo");
    }

    // ------------------------------------------------------------------ imprimir y texto

    private void menusImpresion() {
        OpcionesProgramas.FormatoImpresion est = OpcionesProgramas.FormatoImpresion.ESTANDAR;
        OpcionesProgramas.FormatoImpresion mov = OpcionesProgramas.FormatoImpresion.MOVIL;
        OpcionesProgramas.FormatoImpresion comp = OpcionesProgramas.FormatoImpresion.COMPACTO;
        MenuItem estaEst = item("Esta aplicación (estándar)", "mdi2f-file-document-outline",
                () -> conGuardado(id -> imprimir(List.of(id), est)));
        MenuItem estaMov = item("Esta aplicación (formato móvil)", "mdi2c-cellphone",
                () -> conGuardado(id -> imprimir(List.of(id), mov)));
        MenuItem todasEst = item("Todas las del programa (estándar)", "mdi2f-file-document-multiple-outline",
                () -> conGuardado(id -> imprimir(todas(id), est)));
        MenuItem todasComp = item("Todas las del programa (compacto)", "mdi2t-table",
                () -> conGuardado(id -> imprimir(todas(id), comp)));
        MenuItem todasMov = item("Todas las del programa (formato móvil)", "mdi2c-cellphone-text",
                () -> conGuardado(id -> imprimir(todas(id), mov)));
        // «Esta»: hay una guardada en el formulario, o una nueva que se puede guardar antes.
        BooleanBinding sinEsta = actual.isNull().and(sucio.not()).or(ocupado);
        estaEst.disableProperty().bind(sinEsta);
        estaMov.disableProperty().bind(sinEsta);
        BooleanBinding sinTodas = Bindings.isEmpty(lista.getDatos()).and(sucio.not()).or(ocupado);
        for (MenuItem m : List.of(todasEst, todasComp, todasMov)) {
            m.disableProperty().bind(sinTodas);
        }
        btnImprimir.getItems().setAll(estaEst, estaMov, new SeparatorMenuItem(), todasEst, todasComp, todasMov);
        btnImprimir.disableProperty().bind(programa.isNull());

        MenuItem copiar = item("Copiar texto", "mdi2c-content-copy", () -> conGuardado(id -> texto(id, false)));
        MenuItem archivo = item("Guardar como archivo .txt…", "mdi2c-content-save-outline",
                () -> conGuardado(id -> texto(id, true)));
        copiar.disableProperty().bind(sinEsta);
        archivo.disableProperty().bind(sinEsta);
        btnTexto.getItems().setAll(copiar, archivo);
        btnTexto.disableProperty().bind(programa.isNull());
        btnTexto.setTooltip(new Tooltip("Texto de la aplicación para WhatsApp o correo (desde lo guardado)"));

        btnIA.setOnAction(e -> conGuardado(id -> {
            if (id > 0 && opciones.impresion() != null) {
                enSwing(w -> opciones.impresion().interpretarIA(w, id));
            }
        }));
        btnIA.disableProperty().bind(programa.isNull().or(sinEsta));
        btnIA.setTooltip(new Tooltip("Interpretación de la solución con IA (propiedades y recomendación), desde lo "
                + "guardado"));
    }

    /**
     * Los reportes y el texto salen de lo GUARDADO. Con cambios sin guardar se ofrece guardar primero o seguir con lo
     * guardado; {@code accion} recibe el id de la aplicación del formulario (0 si no hay).
     */
    private void conGuardado(java.util.function.IntConsumer accion) {
        AplicacionListado a = actual.get();
        if (!sucio.get()) {
            accion.accept(a == null ? 0 : a.id());
            return;
        }
        if (!mensaje.get().isEmpty()) {
            if (a == null) {
                DialogosFX.avisar(lista, "Cambios sin guardar", "La aplicación nueva aún no se puede guardar: "
                        + mensaje.get());
            } else {
                DialogosFX.confirmar(lista, "Cambios sin guardar", "Los cambios de la aplicación aún no se pueden "
                        + "guardar (" + mensaje.get() + "). ¿Continuar con lo guardado?", "Continuar con lo guardado",
                        false, () -> accion.accept(a.id()));
            }
            return;
        }
        if (a == null) {
            DialogosFX.confirmar(lista, "Aplicación sin guardar", "La aplicación nueva se tiene que guardar para "
                    + "imprimirla o sacar su texto. ¿Guardarla?", "Guardar y continuar", false, () -> guardar(accion));
            return;
        }
        DialogosFX.elegir(lista, "Cambios sin guardar", "La aplicación tiene cambios sin guardar. El reporte y el "
                + "texto salen de lo guardado.", "Guardar y continuar", () -> guardar(accion),
                "Continuar con lo guardado", () -> accion.accept(a.id()));
    }

    /** Las aplicaciones del programa por fecha (más la recién guardada si aún no está en la lista). */
    private List<Integer> todas(int idActual) {
        List<Integer> ids = new ArrayList<>(lista.getDatos().stream().map(AplicacionListado::id).toList());
        if (idActual > 0 && !ids.contains(idActual)) {
            ids.add(idActual);
        }
        return ids;
    }

    private void imprimir(List<Integer> ids, OpcionesProgramas.FormatoImpresion formato) {
        if (ids.isEmpty() || ids.contains(0) || opciones.impresion() == null) {
            return;
        }
        enSwing(w -> opciones.impresion().imprimir(w, ids, formato));
    }

    private void texto(int id, boolean aArchivo) {
        if (id <= 0 || opciones.impresion() == null) {
            return;
        }
        String nombre = archivoTexto();
        ejecutar(() -> opciones.impresion().texto(id), t -> {
            javafx.scene.input.ClipboardContent c = new javafx.scene.input.ClipboardContent();
            c.putString(t);
            boolean copiado = javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
            if (!aArchivo) {
                if (copiado) {
                    DialogosFX.notificar(lista, "Texto copiado: listo para pegar en WhatsApp o correo");
                } else {
                    DialogosFX.avisar(lista, "Copiar texto", "No se pudo copiar al portapapeles en este equipo.");
                }
                return;
            }
            javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
            fc.setTitle("Guardar la aplicación como texto");
            fc.setInitialFileName(nombre);
            fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Texto (*.txt)", "*.txt"));
            java.io.File f = fc.showSaveDialog(lista.getScene() == null ? null : lista.getScene().getWindow());
            if (f == null) {
                if (copiado) {
                    DialogosFX.notificar(lista, "No se guardó el archivo; el texto quedó copiado");
                }
                return;
            }
            java.io.File destino = f.getName().toLowerCase(Locale.ROOT).endsWith(".txt") ? f
                    : new java.io.File(f.getParentFile(), f.getName() + ".txt");
            try {
                java.nio.file.Files.writeString(destino.toPath(), t, java.nio.charset.StandardCharsets.UTF_8);
                DialogosFX.informar(lista, "Texto guardado", "Se guardó en:\n" + destino.getAbsolutePath()
                        + (copiado ? "\n\nTambién quedó copiado al portapapeles." : ""));
            } catch (java.io.IOException ex) {
                DialogosFX.fallo(lista, "guardar el archivo de texto", ex);
            }
        }, "armar el texto de la aplicación");
    }

    /** «Aplicacion_<programa>.txt», como ProgNutUI. */
    private String archivoTexto() {
        ProgramaListado p = programa.get();
        String base = "Aplicacion";
        if (p != null && p.nombre() != null && !p.nombre().isBlank()) {
            base += "_" + p.nombre().trim().replaceAll("[^a-zA-Z0-9]+", "_");
        }
        return base + ".txt";
    }

    // ------------------------------------------------------------------ utilidades

    private static VBox seccion(String titulo, Node contenido, double ancho) {
        Label l = new Label(titulo);
        l.getStyleClass().add("title-4");
        VBox v = new VBox(8, l, contenido);
        v.getStyleClass().add("seccion-programa");
        v.setMinWidth(ancho);
        v.setPrefWidth(ancho);
        VBox.setVgrow(contenido, Priority.ALWAYS);
        return v;
    }

    private static GridPane rejilla() {
        GridPane g = new GridPane();
        g.setHgap(6);
        g.setVgap(4);
        return g;
    }

    private static ColumnConstraints crece() {
        ColumnConstraints c = new ColumnConstraints();
        c.setHgrow(Priority.ALWAYS);
        c.setFillWidth(true);
        c.setHalignment(javafx.geometry.HPos.CENTER);
        return c;
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static Label encabezado(String texto) {
        Label l = etiqueta(texto);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setAlignment(Pos.CENTER);
        return l;
    }

    private static Label valor(String clase) {
        Label l = new Label();
        l.getStyleClass().add(clase);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setAlignment(Pos.CENTER);
        return l;
    }

    private static MenuItem item(String texto, String icono, Runnable accion) {
        MenuItem m = new MenuItem(texto, new FontIcon(icono));
        m.setOnAction(e -> accion.run());
        return m;
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(lista).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        ocupado.set(true);
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(false);
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(lista, "Aplicaciones del programa", n.getMessage());
            } else {
                DialogosFX.fallo(lista, accion, error);
            }
        });
    }
}
