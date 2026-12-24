package mx.sicra.fx.fitosanitario;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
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
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.fitosanitario.Agente;
import mx.sicra.core.fitosanitario.CapturaFito;
import mx.sicra.core.fitosanitario.CatalogoFito;
import mx.sicra.core.fitosanitario.Catalogo;
import mx.sicra.core.fitosanitario.Control;
import mx.sicra.core.fitosanitario.Ficha;
import mx.sicra.core.fitosanitario.FitoServicio;
import mx.sicra.core.fitosanitario.Foto;
import mx.sicra.core.fitosanitario.Predisposicion;
import mx.sicra.core.fitosanitario.ReglasFito;
import mx.sicra.core.fitosanitario.Relacion;
import mx.sicra.core.fitosanitario.TipoAgente;
import mx.sicra.core.fitosanitario.Umbral;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.ComboCultivoFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.fitosanitario.FilasFito.ControlFila;
import mx.sicra.fx.fitosanitario.FilasFito.Opcion;
import mx.sicra.fx.fitosanitario.FilasFito.PredisposicionFila;
import mx.sicra.fx.fitosanitario.FilasFito.RelacionFila;
import mx.sicra.fx.fitosanitario.FilasFito.UmbralFila;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Fitosanitario integral: lista de agentes (plagas, enfermedades y malezas) a la izquierda y, a la derecha, el agente y
 * su ficha en el cultivo elegido, en 7 fichas. «Guardar» graba todo junto (núcleo {@code mx.sicra.core.fitosanitario},
 * la misma fuente que la pantalla Swing); el catálogo SICRA se sincroniza o publica desde «Catálogo».
 */
final class FitosanitarioPantalla {

    private static final String[] TIPOS = {"Todos los tipos", "Plagas", "Enfermedades", "Malezas"};
    private static final String T_AGENTE = "Agente";
    private static final String T_UMBRALES = "Umbrales";
    private static final String T_PREDISP = "Predisposición";
    private static final String T_RELACIONES = "Relaciones";

    private final OpcionesFito opciones;
    private final FitoServicio servicio = new FitoServicio();
    private final CatalogoFito catalogo;
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();
    /** Hay un agente en edición (guardado o nuevo). */
    private final BooleanProperty enEdicion = new SimpleBooleanProperty();
    private final BooleanProperty pendiente = new SimpleBooleanProperty();
    private final BooleanProperty guardado = new SimpleBooleanProperty();
    /** Lo leído del agente en el cultivo (o el agente nuevo vacío); null = nada en edición. */
    private CapturaFito original;
    private boolean regresando;
    private boolean pintando;

    // ------------------------------------------------------------------ arriba y lista
    private final ComboCultivoFX cmbCultivo = new ComboCultivoFX();
    private final ComboBox<String> cmbTipo = new ComboBox<>(FXCollections.observableArrayList(TIPOS));
    private final TextField txtBuscar = new TextField();
    private final ObservableList<Agente> agentes = FXCollections.observableArrayList();
    private final FilteredList<Agente> filtrados = new FilteredList<>(agentes);
    private final ListView<Agente> lista = new ListView<>(filtrados);
    private final Label lblConteo = new Label();
    private Cultivo cultivoActual;

    // ------------------------------------------------------------------ Agente
    private final TextField txtNombre = new TextField();
    private final ComboBox<TipoAgente> cmbTipoAgente = new ComboBox<>(FXCollections.observableArrayList(
            TipoAgente.values()));
    private final TextField txtCientifico = new TextField();
    private final TextField txtSubtipo = new TextField();
    private final TextField txtAutor = new TextField();
    private final TextField txtOrden = new TextField();
    private final TextField txtFamilia = new TextField();
    private final TextField txtCausal = new TextField();
    private final Label lblCausal = etiqueta("");
    private final CheckBox chkVector = new CheckBox("Es vector de otro agente");
    private final TextArea txtMorfologia = area(4);
    private final Label lblMorfologia = etiqueta("");
    private final TextArea txtBiologia = area(4);
    private final Label lblBiologia = etiqueta("");
    private final Label lblOrigen = new Label();

    // ------------------------------------------------------------------ Ficha
    private final ComboBox<String> cmbEstatus = combo(ReglasFito.ESTATUS);
    private final ComboBox<String> cmbPotencial = combo(ReglasFito.POTENCIAL);
    private final ComboBox<String> cmbUnidad = combo(ReglasFito.UNIDADES);
    private final TextField txtNotaDano = new TextField();
    private final ComboBox<String> cmbEstado = new ComboBox<>(FXCollections.observableArrayList(ReglasFito.ESTADOS));
    private final ComboBox<String> cmbOrigenFicha = new ComboBox<>(FXCollections.observableArrayList(
            ReglasFito.ORIGENES));
    private final TextField txtAutorFicha = new TextField();
    private final TextArea txtDano = area(3);
    private final Label lblDano = etiqueta("");
    private final TextArea txtCondiciones = area(3);
    private final TextArea txtMonitoreo = area(3);
    private final TextArea txtCultural = area(3);
    private final TextArea txtBiologico = area(3);
    private final TextArea txtEtologico = area(3);
    private final TextArea txtGenetico = area(2);
    private final TextArea txtResistencia = area(2);
    private final TextArea txtNutricional = area(3);
    private final Label lblNutricional = etiqueta("");
    private final TextArea txtReferencias = area(2);
    private final TextArea txtNotas = area(2);

    // ------------------------------------------------------------------ tablas
    private final ObservableList<Opcion> etapas = FXCollections.observableArrayList(FilasFito.GENERAL);
    private final ObservableList<Opcion> otrosAgentes = FXCollections.observableArrayList();
    private final TablaFX<UmbralFila> tblUmbrales = new TablaFX<>();
    private final TablaFX<ControlFila> tblControl = new TablaFX<>();
    private final TablaFX<PredisposicionFila> tblPredisp = new TablaFX<>();
    private final TablaFX<RelacionFila> tblRelaciones = new TablaFX<>();

    // ------------------------------------------------------------------ galería
    private final ObservableList<Foto> fotos = FXCollections.observableArrayList();
    private final ListView<Foto> listaFotos = new ListView<>(fotos);
    private final Map<Integer, Image> miniaturas = new HashMap<>();
    private final ImageView vista = new ImageView();
    private final ToggleButton tgAjustar = new ToggleButton("Ajustar", new FontIcon("mdi2f-fit-to-page-outline"));
    private final DoubleProperty zoom = new SimpleDoubleProperty(1);
    private final Label lblFoto = new Label();
    private ScrollPane marcoVista;
    /** Lectura de fotos en curso: al cambiar de agente se ignora la anterior. */
    private int turnoFotos;

    private TabPane fichas;
    private Tab tabAgente;
    private Tab tabFicha;
    private Tab tabUmbrales;
    private Tab tabControl;
    private Tab tabPredisp;
    private Tab tabRelaciones;

    FitosanitarioPantalla(OpcionesFito opciones) {
        this.opciones = opciones;
        this.catalogo = new CatalogoFito(opciones.anfitrion() == null ? () -> "" : opciones.anfitrion()::hardwareId);
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1360, 860);
        FontIcon icono = new FontIcon("mdi2b-bug-outline");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Fitosanitario integral");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Fichas de plagas, enfermedades y malezas por cultivo: umbrales de acción, control químico "
                + "por grupo de modo de acción, predisposición nutricional y galería.");
        sub.getStyleClass().add("text-muted");
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 8, 0));

        cmbCultivo.setMaxWidth(Region.USE_PREF_SIZE);
        cmbCultivo.setPrefWidth(220);
        cmbCultivo.valueProperty().addListener((o, antes, ahora) -> {
            if (regresando || ahora == null || ahora.equals(cultivoActual)) {
                return;
            }
            siSinCambios(() -> {
                cultivoActual = ahora;
                cargarCultivo();
            }, () -> regresar(() -> cmbCultivo.setValue(antes)));
        });
        cmbTipo.getSelectionModel().select(0);
        cmbTipo.valueProperty().addListener(x -> filtrar());
        txtBuscar.setPromptText("Buscar por nombre común o científico");
        txtBuscar.setPrefColumnCount(26);
        txtBuscar.textProperty().addListener(x -> filtrar());
        HBox filtros = new HBox(8, etiqueta("Cultivo"), cmbCultivo, etiqueta("Tipo"), cmbTipo, etiqueta("Buscar"),
                txtBuscar);
        filtros.setAlignment(Pos.CENTER_LEFT);
        raiz.setTop(new VBox(6, cabeza, filtros));

        tabAgente = tab(T_AGENTE, "mdi2b-bug-outline", fichaAgente());
        tabFicha = tab("Ficha", "mdi2c-clipboard-text-outline", fichaCultivo());
        tabUmbrales = tab(T_UMBRALES, "mdi2a-alert-outline", fichaUmbrales());
        tabControl = tab("Control", "mdi2f-flask-outline", fichaControl());
        tabPredisp = tab(T_PREDISP, "mdi2l-leaf", fichaPredisposicion());
        tabRelaciones = tab(T_RELACIONES, "mdi2s-share-variant-outline", fichaRelaciones());
        fichas = new TabPane(tabAgente, tabFicha, tabUmbrales, tabControl, tabPredisp, tabRelaciones,
                tab("Galería", "mdi2i-image-multiple-outline", fichaGaleria()));
        fichas.disableProperty().bind(enEdicion.not());

        SplitPane split = new SplitPane(panelLista(), fichas);
        split.setDividerPositions(0.27);
        SplitPane.setResizableWithParent(split.getItems().get(0), false);
        BorderPane.setMargin(split, new Insets(8, 0, 0, 0));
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
        cmbTipoAgente.valueProperty().addListener((o, a, t) -> rotular(t));
        rotular(TipoAgente.PLAGA);
        vigilarCampos();
    }

    private Node panelLista() {
        lista.setPlaceholder(new Label("Sin agentes con ese filtro."));
        lista.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(Agente a, boolean vacio) {
                super.updateItem(a, vacio);
                if (vacio || a == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                Label nombre = new Label(a.nombreComun());
                nombre.setMinWidth(0);
                nombre.setStyle("-fx-font-weight: bold;");
                Label cientifico = new Label(a.nombreCientifico());
                cientifico.getStyleClass().add("text-muted");
                cientifico.setStyle("-fx-font-style: italic;");
                Label pildora = new Label(a.tipo().etiqueta());
                pildora.getStyleClass().addAll("pildora-fito", a.tipo().name().toLowerCase(Locale.ROOT));
                Region hueco = new Region();
                HBox.setHgrow(hueco, Priority.ALWAYS);
                VBox textos = new VBox(1, nombre);
                if (!a.nombreCientifico().isEmpty()) {
                    textos.getChildren().add(cientifico);
                }
                textos.setMinWidth(0);
                pildora.setMinWidth(Region.USE_PREF_SIZE);
                HBox h = new HBox(6, textos, hueco, pildora);
                h.setAlignment(Pos.CENTER_LEFT);
                h.setMaxWidth(Double.MAX_VALUE);
                setPrefWidth(0);
                setText(null);
                setGraphic(h);
            }
        });
        lista.getSelectionModel().selectedItemProperty().addListener((o, antes, ahora) -> {
            if (regresando || ahora == null) {
                return;
            }
            if (original != null && original.agente().id() == ahora.id()) {
                return;
            }
            siSinCambios(() -> cargarAgente(ahora.id()), () -> regresar(() -> {
                if (antes != null) {
                    lista.getSelectionModel().select(antes);
                } else {
                    lista.getSelectionModel().clearSelection();
                }
            }));
        });
        lblConteo.getStyleClass().add("text-muted");
        Label t = new Label("Agentes");
        t.getStyleClass().add("title-4");
        VBox v = new VBox(6, t, lista, lblConteo);
        VBox.setVgrow(lista, Priority.ALWAYS);
        v.setPadding(new Insets(0, 8, 0, 0));
        v.setMinWidth(260);
        return v;
    }

    private Node pie() {
        Button fundamento = new Button("Fundamento: nutrición y plagas", new FontIcon("mdi2b-book-open-variant"));
        fundamento.setTooltip(new Tooltip("Documento de consulta: cómo el balance nutrimental reduce la incidencia de "
                + "plagas y enfermedades (predisposición del hospedero y teoría de la trofobiosis)."));
        fundamento.setOnAction(e -> anfitrion(w -> opciones.anfitrion().fundamento(w)));
        fundamento.setVisible(opciones.anfitrion() != null);
        fundamento.setManaged(opciones.anfitrion() != null);
        MenuButton cat = menuCatalogo();
        cat.disableProperty().bind(ocupado);

        BarraAccionesFX barra = new BarraAccionesFX();
        barra.getNuevo().setText("Nuevo agente");
        barra.getNuevo().setTooltip(new Tooltip("Capturar un agente nuevo (Ctrl+N)"));
        barra.getBorrar().setText("Eliminar agente");
        barra.getGuardar().setTooltip(new Tooltip("Graba el agente, su ficha en el cultivo y sus relaciones (Ctrl+S)"));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.borrarHabilitadoProperty().bind(guardado.and(ocupado.not()));
        barra.guardarHabilitadoProperty().bind(pendiente.and(ocupado.not()));
        barra.setOnNuevo(() -> siSinCambios(this::nuevoAgente, null));
        barra.setOnBorrar(this::eliminarAgente);
        barra.setOnGuardar(() -> guardar(null));
        barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));

        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        trabajando.ocupadoProperty().bind(ocupado);
        HBox pie = new HBox(8, fundamento, cat, trabajando, hueco, barra);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        return pie;
    }

    // ------------------------------------------------------------------ fichas

    private Node fichaAgente() {
        for (TextField t : List.of(txtNombre, txtCientifico, txtSubtipo, txtAutor, txtOrden, txtFamilia, txtCausal)) {
            t.setPrefColumnCount(22);
        }
        FormatosFX.aplicar(txtNombre, FormatosFX.texto(150, false));
        FormatosFX.aplicar(txtCientifico, FormatosFX.texto(160, false));
        FormatosFX.aplicar(txtAutor, FormatosFX.texto(120, false));
        FormatosFX.aplicar(txtSubtipo, FormatosFX.texto(60, false));
        FormatosFX.aplicar(txtOrden, FormatosFX.texto(80, false));
        FormatosFX.aplicar(txtFamilia, FormatosFX.texto(100, false));
        FormatosFX.aplicar(txtCausal, FormatosFX.texto(200, false));
        cmbTipoAgente.setMaxWidth(Double.MAX_VALUE);
        GridPane g = rejilla();
        int f = 0;
        par(g, f++, etiqueta("Nombre común *"), txtNombre, etiqueta("Tipo de agente"), cmbTipoAgente);
        par(g, f++, etiqueta("Nombre científico"), txtCientifico, etiqueta("Subtipo"), txtSubtipo);
        par(g, f++, etiqueta("Autor (taxón)"), txtAutor, etiqueta("Orden"), txtOrden);
        par(g, f++, etiqueta("Familia"), txtFamilia, lblCausal, txtCausal);
        g.add(chkVector, 1, f++, 3, 1);
        f = ancho(g, f, lblMorfologia, txtMorfologia);
        f = ancho(g, f, lblBiologia, txtBiologia);
        Label nota = new Label("Estos datos del agente son los mismos en todos los cultivos.");
        nota.getStyleClass().add("text-muted");
        lblOrigen.getStyleClass().add("text-muted");
        g.add(new VBox(2, nota, lblOrigen), 1, f, 3, 1);
        return desplazable(g);
    }

    private Node fichaCultivo() {
        FormatosFX.aplicar(txtNotaDano, FormatosFX.texto(255, false));
        FormatosFX.aplicar(txtAutorFicha, FormatosFX.texto(120, false));
        cmbUnidad.setEditable(true);
        for (ComboBox<String> c : List.of(cmbEstatus, cmbPotencial, cmbUnidad, cmbEstado, cmbOrigenFicha)) {
            c.setMaxWidth(Double.MAX_VALUE);
        }
        GridPane g = rejilla();
        int f = 0;
        par(g, f++, etiqueta("Estatus en la zona"), cmbEstatus, etiqueta("Potencial de daño"), cmbPotencial);
        par(g, f++, etiqueta("Unidad de monitoreo"), cmbUnidad, etiqueta("Daño cuantitativo / nota"), txtNotaDano);
        par(g, f++, etiqueta("Estado de la ficha"), cmbEstado, etiqueta("Origen"), cmbOrigenFicha);
        par(g, f++, etiqueta("Autor de la ficha"), txtAutorFicha, new Label(), new Label());
        f = ancho(g, f, lblDano, txtDano);
        f = ancho(g, f, etiqueta("Condiciones favorables (clima + nutrición)"), txtCondiciones);
        f = ancho(g, f, etiqueta("Monitoreo / muestreo"), txtMonitoreo);
        f = ancho(g, f, etiqueta("Manejo cultural / preventivo"), txtCultural);
        f = ancho(g, f, etiqueta("Manejo biológico"), txtBiologico);
        f = ancho(g, f, etiqueta("Manejo etológico / físico"), txtEtologico);
        f = ancho(g, f, etiqueta("Manejo genético / varietal"), txtGenetico);
        f = ancho(g, f, etiqueta("Manejo de resistencia"), txtResistencia);
        f = ancho(g, f, lblNutricional, txtNutricional);
        f = ancho(g, f, etiqueta("Referencias"), txtReferencias);
        ancho(g, f, etiqueta("Notas locales"), txtNotas);
        return desplazable(g);
    }

    private Node fichaUmbrales() {
        tblUmbrales.columnaEditableCombo("Etapa", x -> x.etapa, etapas, Opcion::nombre);
        tblUmbrales.columnaEditableCombo("Operador", x -> x.operador, conVacio(ReglasFito.OPERADORES), s -> s)
                .columna().setMaxWidth(110);
        tblUmbrales.columnaEditableDecimalOpcional("Valor", x -> x.valor, 3).columna().setMaxWidth(120);
        tblUmbrales.columnaEditableTexto("Umbral (texto)", x -> x.texto, 255, false);
        tblUmbrales.columnaEditableTexto("Notas", x -> x.notas, 255, false);
        tblUmbrales.setMensajeVacio("Sin umbrales. «Agregar» captura el umbral de acción general o por etapa.");
        return fichaTabla(tblUmbrales, "Umbral de ACCIÓN: a partir de qué nivel de la plaga conviene intervenir. "
                + "El valor admite 3 decimales; un renglón sin etapa, valor ni texto no se guarda.",
                UmbralFila::new, UmbralFila::propiedades);
    }

    private Node fichaControl() {
        tblControl.columnaEditableTexto("Ingrediente activo", x -> x.ingrediente, 150, false);
        tblControl.columnaEditableCombo("Sistema", x -> x.sistema, conVacio(ReglasFito.SISTEMAS), s -> s)
                .columna().setMaxWidth(100);
        tblControl.columnaEditableTexto("Grupo", x -> x.codigo, 20, true).columna().setMaxWidth(90);
        tblControl.columnaEditableTexto("Dosis", x -> x.dosis, 120, false);
        tblControl.columnaEditableTexto("Momento", x -> x.momento, 160, false);
        tblControl.columnaEditableDecimalOpcional("PHI (d)", x -> x.phi, 0).columna().setMaxWidth(90);
        tblControl.columnaEditableDecimalOpcional("Reentrada (h)", x -> x.reentrada, 0).columna().setMaxWidth(110);
        tblControl.columnaEditableTexto("Notas", x -> x.notas, 255, false);
        tblControl.setMensajeVacio("Sin control químico capturado.");
        return fichaTabla(tblControl, "Rote grupos de modo de acción para manejar la resistencia. PHI = días entre la "
                + "última aplicación y la cosecha; reentrada = horas antes de volver a entrar al campo. Un renglón sin "
                + "ingrediente activo no se guarda.", () -> {
                    ControlFila c = new ControlFila();
                    TipoAgente t = cmbTipoAgente.getValue();
                    c.sistema.set(t == null ? "" : t.sistema());
                    return c;
                }, ControlFila::propiedades);
    }

    private Node fichaPredisposicion() {
        tblPredisp.columnaEditableCombo("Factor", x -> x.factor,
                FXCollections.observableArrayList(ReglasFito.FACTORES), s -> s)
                .validar((x, v) -> v != null && !v.isBlank() && tblPredisp.getDatos().stream()
                        .anyMatch(o -> o != x && v.equals(o.factor.get())) ? "Ese factor ya está en la lista" : null);
        tblPredisp.columnaEditableCombo("Nivel", x -> x.nivel,
                FXCollections.observableArrayList(ReglasFito.NIVELES), s -> s).columna().setMaxWidth(120);
        tblPredisp.columnaEditableTexto("Notas", x -> x.notas, 255, false);
        tblPredisp.setMensajeVacio("Sin factores de predisposición.");
        return fichaTabla(tblPredisp, "Factores nutricionales o ambientales que favorecen al agente (liga con "
                + "BioBalance): p. ej. N alto o K bajo.", PredisposicionFila::new, PredisposicionFila::propiedades);
    }

    private Node fichaRelaciones() {
        tblRelaciones.columnaEditableCombo("Agente relacionado", x -> x.agente, otrosAgentes, Opcion::nombre)
                .validar((x, v) -> v == null || v.id() <= 0 ? "Elija el agente" : null);
        tblRelaciones.columnaEditableCombo("Tipo de relación", x -> x.tipo,
                FXCollections.observableArrayList(ReglasFito.TIPOS_RELACION), ReglasFito::tipoRelacionLegible);
        tblRelaciones.columnaEditableTexto("Notas", x -> x.notas, 255, false);
        tblRelaciones.setMensajeVacio("Sin relaciones con otros agentes.");
        return fichaTabla(tblRelaciones, "Vectores, transmisión, facilitadores, antagonistas y hospederos alternos. "
                + "Las relaciones son del agente (valen para todos los cultivos).", () -> {
                    RelacionFila r = new RelacionFila();
                    if (!otrosAgentes.isEmpty()) {
                        r.agente.set(otrosAgentes.get(0));
                    }
                    return r;
                }, RelacionFila::propiedades);
    }

    private <T> Node fichaTabla(TablaFX<T> t, String nota, java.util.function.Supplier<T> nuevo,
            Function<T, javafx.beans.Observable[]> propiedades) {
        t.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Button agregar = new Button("Agregar", new FontIcon("mdi2p-plus"));
        agregar.setOnAction(e -> {
            T fila = nuevo.get();
            t.getDatos().add(fila);
            t.seleccionar(x -> x == fila);
        });
        Button quitar = new Button("Quitar", new FontIcon("mdi2m-minus"));
        quitar.disableProperty().bind(t.seleccionado().isNull());
        quitar.setOnAction(e -> {
            t.confirmarEdicion();
            t.getDatos().remove(t.seleccionado().get());
        });
        agregar.setMinWidth(Region.USE_PREF_SIZE);
        quitar.setMinWidth(Region.USE_PREF_SIZE);
        Label n = new Label(nota);
        n.getStyleClass().add("text-muted");
        n.setWrapText(true);
        n.setMinWidth(0);
        HBox.setHgrow(n, Priority.ALWAYS);
        HBox abajo = new HBox(8, agregar, quitar, n);
        abajo.setAlignment(Pos.CENTER_LEFT);
        VBox v = new VBox(8, t, abajo);
        VBox.setVgrow(t, Priority.ALWAYS);
        v.setPadding(new Insets(8));
        vigilar(t, propiedades);
        return v;
    }

    private Node fichaGaleria() {
        listaFotos.setPrefWidth(230);
        listaFotos.setPlaceholder(new Label("Sin fotos. «Agregar fotos…» (JPG o PNG)."));
        listaFotos.setCellFactory(l -> new ListCell<>() {
            @Override
            protected void updateItem(Foto f, boolean vacio) {
                super.updateItem(f, vacio);
                if (vacio || f == null) {
                    setText(null);
                    setGraphic(null);
                    return;
                }
                ImageView iv = new ImageView(miniaturas.get(f.id()));
                iv.setFitWidth(72);
                iv.setFitHeight(54);
                iv.setPreserveRatio(true);
                StackPane marco = new StackPane(iv);
                marco.setMinSize(72, 54);
                Label t = new Label(f.etiqueta().isEmpty() ? "(sin etiqueta)" : f.etiqueta());
                t.setWrapText(true);
                Label o = new Label(f.catalogo().esDeCatalogo() ? "Catálogo SICRA" : "Capturada aquí");
                o.getStyleClass().add("text-muted");
                HBox h = new HBox(8, marco, new VBox(2, t, o));
                h.setAlignment(Pos.CENTER_LEFT);
                setText(null);
                setGraphic(h);
            }
        });
        listaFotos.getSelectionModel().selectedItemProperty().addListener((o, a, f) -> mostrarFoto(f));

        vista.setPreserveRatio(true);
        vista.setSmooth(true);
        StackPane fondo = new StackPane(vista);
        marcoVista = new ScrollPane(fondo);
        marcoVista.setPannable(true);
        fondo.minWidthProperty().bind(Bindings.createDoubleBinding(
                () -> marcoVista.getViewportBounds().getWidth(), marcoVista.viewportBoundsProperty()));
        fondo.minHeightProperty().bind(Bindings.createDoubleBinding(
                () -> marcoVista.getViewportBounds().getHeight(), marcoVista.viewportBoundsProperty()));
        tgAjustar.setSelected(true);
        tgAjustar.setTooltip(new Tooltip("Ajustar la foto a la ventana; sin ajustar, zoom con los botones o "
                + "Ctrl + rueda del ratón"));
        Runnable acomodar = this::acomodarFoto;
        tgAjustar.selectedProperty().addListener(x -> acomodar.run());
        zoom.addListener(x -> acomodar.run());
        marcoVista.viewportBoundsProperty().addListener(x -> acomodar.run());
        marcoVista.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
            if (e.isShortcutDown() && vista.getImage() != null) {
                e.consume();
                zoomar(e.getDeltaY() > 0 ? 1.15 : 1 / 1.15);
            }
        });
        Button mas = new Button(null, new FontIcon("mdi2m-magnify-plus-outline"));
        mas.setTooltip(new Tooltip("Acercar"));
        mas.setOnAction(e -> zoomar(1.25));
        Button menos = new Button(null, new FontIcon("mdi2m-magnify-minus-outline"));
        menos.setTooltip(new Tooltip("Alejar"));
        menos.setOnAction(e -> zoomar(1 / 1.25));
        Button real = new Button("100 %");
        real.setOnAction(e -> {
            tgAjustar.setSelected(false);
            zoom.set(1);
        });
        lblFoto.getStyleClass().add("text-muted");
        HBox herramientas = new HBox(6, tgAjustar, menos, mas, real, lblFoto);
        herramientas.setAlignment(Pos.CENTER_LEFT);
        VBox derecha = new VBox(6, herramientas, marcoVista);
        VBox.setVgrow(marcoVista, Priority.ALWAYS);

        Button agregar = new Button("Agregar fotos…", new FontIcon("mdi2i-image-plus"));
        agregar.setMinWidth(Region.USE_PREF_SIZE);
        agregar.setOnAction(e -> agregarFotos());
        agregar.disableProperty().bind(guardado.not().or(ocupado));
        Button etiqueta = new Button(null, new FontIcon("mdi2t-tag-outline"));
        etiqueta.setTooltip(new Tooltip("Cambiar la etiqueta de la foto"));
        etiqueta.setOnAction(e -> etiquetarFoto());
        Button quitar = new Button(null, new FontIcon("mdi2d-delete-outline"));
        quitar.setTooltip(new Tooltip("Quitar la foto de la galería"));
        quitar.setOnAction(e -> quitarFoto());
        for (Button b : List.of(etiqueta, quitar)) {
            b.disableProperty().bind(listaFotos.getSelectionModel().selectedItemProperty().isNull().or(ocupado));
        }
        Label nota = new Label("Las fotos se guardan al momento (JPEG de hasta 1600 px) y son del agente: valen para "
                + "todos los cultivos.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        VBox izquierda = new VBox(6, listaFotos, new HBox(6, agregar, etiqueta, quitar), nota);
        VBox.setVgrow(listaFotos, Priority.ALWAYS);
        izquierda.setMinWidth(280);
        izquierda.setMaxWidth(340);
        HBox h = new HBox(10, izquierda, derecha);
        HBox.setHgrow(derecha, Priority.ALWAYS);
        h.setPadding(new Insets(8));
        return h;
    }

    // ------------------------------------------------------------------ catálogo

    private MenuButton menuCatalogo() {
        MenuItem canal = new MenuItem("Actualizar catálogo (canal oficial)", new FontIcon("mdi2c-cloud-download-outline"));
        canal.setOnAction(e -> siSinCambios(() -> operacionCatalogo("actualizar el catálogo",
                catalogo::sincronizarDesdeCanal), null));
        MenuItem archivo = new MenuItem("Sincronizar desde archivo…", new FontIcon("mdi2f-file-download-outline"));
        archivo.setOnAction(e -> siSinCambios(this::sincronizarArchivo, null));
        MenuItem url = new MenuItem("Sincronizar desde internet (URL)…", new FontIcon("mdi2w-web"));
        url.setOnAction(e -> siSinCambios(this::sincronizarUrl, null));
        MenuItem publicar = new MenuItem("Publicar catálogo… (instancia maestra)", new FontIcon("mdi2c-cloud-upload-outline"));
        publicar.setOnAction(e -> siSinCambios(this::publicar, null));
        MenuItem info = new MenuItem("Información / ID de hardware…", new FontIcon("mdi2i-information-outline"));
        info.setOnAction(e -> informacionCatalogo());
        MenuButton m = new MenuButton("Catálogo", new FontIcon("mdi2b-book-sync-outline"), canal, archivo, url);
        if (catalogo.puedePublicar()) {
            m.getItems().addAll(new SeparatorMenuItem(), publicar);
        }
        m.getItems().addAll(new SeparatorMenuItem(), info);
        m.setPopupSide(javafx.geometry.Side.TOP);
        m.setTooltip(new Tooltip("RECIBIR las fichas publicadas por la oficina (respeta lo creado o editado en este "
                + "equipo) o, en la instancia maestra, PUBLICARLAS firmadas."));
        return m;
    }

    private void operacionCatalogo(String accion, Callable<CatalogoFito.Resultado> op) {
        ejecutar(op, r -> {
            if (r.ok()) {
                DialogosFX.informar(raiz, "Catálogo", r.mensaje());
                recargarAgentes(original == null ? 0 : original.agente().id(), true);
            } else {
                DialogosFX.avisar(raiz, "Catálogo", r.mensaje());
            }
        }, accion);
    }

    private void sincronizarArchivo() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Paquete de catálogo");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Paquete de catálogo (*.json, *.json.gz)",
                "*.json", "*.gz"));
        File f = fc.showOpenDialog(ventanaFX());
        if (f != null) {
            Path p = f.toPath();
            operacionCatalogo("sincronizar el catálogo", () -> catalogo.sincronizar(p));
        }
    }

    private void sincronizarUrl() {
        String cfg = catalogo.catalogoUrlConfigurada();
        TextField t = new TextField(cfg == null ? "http://" : cfg);
        t.setPrefColumnCount(40);
        VBox campos = new VBox(6, etiqueta("URL del catálogo (.json o .json.gz)"), t);
        DialogosFX.formulario(raiz, "Sincronizar desde internet", campos, "Sincronizar",
                Bindings.createBooleanBinding(() -> !t.getText().isBlank() && !t.getText().strip().equals("http://"),
                        t.textProperty()),
                () -> {
                    String u = t.getText().strip();
                    operacionCatalogo("sincronizar el catálogo", () -> catalogo.sincronizarDesdeURL(u));
                });
    }

    private void publicar() {
        if (!catalogo.puedePublicar()) {
            DialogosFX.avisar(raiz, "Publicar catálogo", "Este equipo no tiene la clave privada del catálogo: solo la "
                    + "instancia maestra puede publicar.");
            return;
        }
        DialogosFX.confirmar(raiz, "Publicar catálogo", "Publicar PROMUEVE todas las fichas de este equipo a catálogo "
                + "SICRA con una versión nueva, que recibirán los demás equipos.", "Continuar", false, () -> {
                    if (catalogo.passwordConfigurada()) {
                        PasswordField pf = new PasswordField();
                        DialogosFX.formulario(raiz, "Contraseña maestra", new VBox(6, etiqueta("Contraseña"), pf),
                                "Publicar", Bindings.createBooleanBinding(() -> !pf.getText().isEmpty(),
                                        pf.textProperty()), () -> publicarEn(pf.getText()));
                    } else {
                        publicarEn(null);
                    }
                });
    }

    private void publicarEn(String password) {
        String prod = catalogo.destinoProdConfigurado();
        Path destino;
        if (prod != null) {
            destino = Path.of(prod);
        } else {
            FileChooser fc = new FileChooser();
            fc.setTitle("Guardar paquete de catálogo");
            fc.setInitialFileName("catalogo_fitosanitario.json");
            File f = fc.showSaveDialog(ventanaFX());
            if (f == null) {
                return;
            }
            destino = f.toPath();
        }
        operacionCatalogo("publicar el catálogo", () -> catalogo.publicar(destino, password));
    }

    private void informacionCatalogo() {
        ejecutar(() -> new String[]{catalogo.hardwareIdActual(), String.valueOf(catalogo.esInstanciaMaestra()),
            String.valueOf(catalogo.puedePublicar())}, d -> DialogosFX.informar(raiz, "Catálogo fitosanitario",
                "ID de hardware de este equipo:\n" + d[0] + "\n\n¿Es instancia maestra?  "
                + (Boolean.parseBoolean(d[1]) ? "sí" : "no") + "\nPuede publicar (tiene la clave privada):  "
                + (Boolean.parseBoolean(d[2]) ? "sí" : "no") + "\n\nPara designar este equipo como maestra, agregue en "
                + "config.conf:\ncatalogo_maestro_hwid=" + d[0]), "leer el ID de hardware");
    }

    // =================================================================================== carga

    void iniciar() {
        ejecutar(() -> {
            LinkedHashMap<Integer, String> m = servicio.cultivos();
            List<Cultivo> l = new ArrayList<>();
            m.forEach((id, n) -> l.add(new Cultivo(id, n, false)));
            return new Object[]{l, servicio.cultivoInicial(m.keySet())};
        }, r -> {
            @SuppressWarnings("unchecked")
            List<Cultivo> l = (List<Cultivo>) r[0];
            regresando = true;
            cmbCultivo.setCultivos(l);
            if (!cmbCultivo.seleccionarId((Integer) r[1]) && !l.isEmpty()) {
                cmbCultivo.setValue(l.get(0));
            }
            regresando = false;
            cultivoActual = cmbCultivo.getValue();
            cargarCultivo();
        }, "leer los cultivos");
    }

    /** Lee las etapas del cultivo y, si hay un agente en edición, su ficha en ese cultivo. */
    private void cargarCultivo() {
        int idAgente = original == null ? 0 : original.agente().id();
        boolean conAgente = original != null;
        tabFicha.setText(tituloFicha());
        recargarAgentes(idAgente, conAgente);
    }

    /** Relee la lista de agentes y, si {@code releer}, el agente {@code idAgente} (0 = nada o nuevo vacío). */
    private void recargarAgentes(int idAgente, boolean releer) {
        Cultivo c = cultivoActual;
        ejecutar(() -> new Object[]{servicio.agentes(null, null), c == null ? new LinkedHashMap<Integer, String>()
                : servicio.etapas(c.id())}, r -> {
            @SuppressWarnings("unchecked")
            List<Agente> l = (List<Agente>) r[0];
            @SuppressWarnings("unchecked")
            Map<Integer, String> e = (Map<Integer, String>) r[1];
            List<Opcion> op = new ArrayList<>();
            op.add(FilasFito.GENERAL);
            e.forEach((id, n) -> op.add(new Opcion(id, n)));
            etapas.setAll(op);
            regresando = true;
            agentes.setAll(l);
            filtrar();
            regresando = false;
            if (releer) {
                if (idAgente > 0) {
                    cargarAgente(idAgente);
                } else if (original != null) {
                    pintar(new CapturaFito(Agente.nuevo(), Ficha.vacia(0, c == null ? 0 : c.id(),
                            c == null ? "" : c.nombre()), List.of()), false);
                }
            } else {
                seleccionarEnLista(original == null ? 0 : original.agente().id());
            }
        }, "leer los agentes");
    }

    private void cargarAgente(int idAgente) {
        Cultivo c = cultivoActual;
        if (c == null) {
            return;
        }
        ejecutar(() -> servicio.captura(idAgente, c.id(), c.nombre()), cap -> {
            if (cap == null) {
                DialogosFX.avisar(raiz, "Agente", "El agente ya no existe: otro lo eliminó.");
                recargarAgentes(0, false);
                limpiar();
                return;
            }
            pintar(cap, true);
        }, "leer la ficha");
    }

    private void filtrar() {
        int tipo = cmbTipo.getSelectionModel().getSelectedIndex();
        TipoAgente t = tipo <= 0 ? null : TipoAgente.values()[tipo - 1];
        String q = txtBuscar.getText() == null ? "" : txtBuscar.getText().strip().toLowerCase(Locale.ROOT);
        boolean antes = regresando;
        regresando = true;
        filtrados.setPredicate(a -> (t == null || a.tipo() == t) && (q.isEmpty()
                || a.nombreComun().toLowerCase(Locale.ROOT).contains(q)
                || a.nombreCientifico().toLowerCase(Locale.ROOT).contains(q)));
        seleccionarEnLista(original == null ? 0 : original.agente().id());
        regresando = antes;
        lblConteo.setText(filtrados.size() == agentes.size() ? agentes.size() + " agente(s)"
                : filtrados.size() + " de " + agentes.size() + " agente(s)");
    }

    private void seleccionarEnLista(int idAgente) {
        boolean antes = regresando;
        regresando = true;
        Agente a = filtrados.stream().filter(x -> x.id() == idAgente).findFirst().orElse(null);
        if (a == null) {
            lista.getSelectionModel().clearSelection();
        } else {
            lista.getSelectionModel().select(a);
            lista.scrollTo(a);
        }
        regresando = antes;
    }

    // =================================================================================== pintar / leer

    /** Pone la captura en la pantalla; {@code conFotos}: relee también la galería. */
    private void pintar(CapturaFito c, boolean conFotos) {
        pintando = true;
        original = c;
        Agente a = c.agente();
        txtNombre.setText(a.nombreComun());
        cmbTipoAgente.setValue(a.tipo());
        txtCientifico.setText(a.nombreCientifico());
        txtSubtipo.setText(a.subtipo());
        txtAutor.setText(a.autor());
        txtOrden.setText(a.ordenTax());
        txtFamilia.setText(a.familiaTax());
        txtCausal.setText(a.agenteCausal());
        chkVector.setSelected(a.esVector());
        txtMorfologia.setText(a.morfologia());
        txtBiologia.setText(a.biologiaCiclo());
        lblOrigen.setText(origen(a.catalogo(), a.esNuevo()));
        Ficha f = c.ficha();
        cmbEstatus.setValue(f.estatusZona());
        cmbPotencial.setValue(f.potencialDano());
        cmbUnidad.setValue(f.unidadMonitoreo());
        txtNotaDano.setText(f.potencialDanoNota());
        cmbEstado.setValue(f.estado());
        cmbOrigenFicha.setValue(f.origen());
        txtAutorFicha.setText(f.autorFicha());
        txtDano.setText(f.danoSintomas());
        txtCondiciones.setText(f.condicionesFavorables());
        txtMonitoreo.setText(f.monitoreoMetodo());
        txtCultural.setText(f.manejoCultural());
        txtBiologico.setText(f.manejoBiologico());
        txtEtologico.setText(f.manejoEtologicoFisico());
        txtGenetico.setText(f.manejoGenetico());
        txtResistencia.setText(f.manejoResistencia());
        txtNutricional.setText(f.relacionNutricional());
        txtReferencias.setText(f.referencias());
        txtNotas.setText(f.notasLocales());
        tblUmbrales.setDatos(f.umbrales().stream().map(u -> UmbralFila.de(u, etapas)).toList());
        tblControl.setDatos(f.controles().stream().map(ControlFila::de).toList());
        tblPredisp.setDatos(f.predisposiciones().stream().map(PredisposicionFila::de).toList());
        otrosAgentes.setAll(agentes.stream().filter(x -> x.id() != a.id())
                .map(x -> new Opcion(x.id(), x.nombreComun())).toList());
        tblRelaciones.setDatos(c.relaciones().stream().map(RelacionFila::de).toList());
        pintando = false;
        enEdicion.set(true);
        guardado.set(!a.esNuevo());
        tabFicha.setText(tituloFicha());
        rotular(a.tipo());
        refrescarPendientes();
        seleccionarEnLista(a.id());
        if (conFotos) {
            leerFotos(a.id(), 0);
        }
    }

    private static String origen(Catalogo k, boolean nuevo) {
        if (nuevo) {
            return "Agente nuevo: al guardarlo queda capturado en este equipo.";
        }
        if (!k.esDeCatalogo()) {
            return "Capturado en este equipo.";
        }
        return "Del catálogo SICRA (versión " + k.version() + ")" + (k.modificadoLocal()
                ? " · editado aquí: la sincronización lo respeta." : ".");
    }

    private void limpiar() {
        pintando = true;
        original = null;
        for (TextField t : List.of(txtNombre, txtCientifico, txtSubtipo, txtAutor, txtOrden, txtFamilia, txtCausal,
                txtNotaDano, txtAutorFicha)) {
            t.clear();
        }
        for (TextArea t : List.of(txtMorfologia, txtBiologia, txtDano, txtCondiciones, txtMonitoreo, txtCultural,
                txtBiologico, txtEtologico, txtGenetico, txtResistencia, txtNutricional, txtReferencias, txtNotas)) {
            t.clear();
        }
        tblUmbrales.setDatos(List.of());
        tblControl.setDatos(List.of());
        tblPredisp.setDatos(List.of());
        tblRelaciones.setDatos(List.of());
        fotos.clear();
        vista.setImage(null);
        lblOrigen.setText("");
        pintando = false;
        enEdicion.set(false);
        guardado.set(false);
        refrescarPendientes();
    }

    /** Lo que hay en la pantalla, como captura del núcleo (con los ids de lo leído). */
    private CapturaFito leerCaptura() {
        Agente o = original.agente();
        Agente a = new Agente(o.id(), txtNombre.getText(), txtCientifico.getText(), txtAutor.getText(),
                cmbTipoAgente.getValue(), txtSubtipo.getText(), txtOrden.getText(), txtFamilia.getText(),
                txtCausal.getText(), chkVector.isSelected(), txtMorfologia.getText(), txtBiologia.getText(), o.activo(),
                o.catalogo());
        Ficha b = original.ficha();
        Ficha f = new Ficha(b.id(), o.id(), b.idCultivo(), b.cultivo(), valor(cmbEstatus), valor(cmbPotencial),
                txtNotaDano.getText(), valor(cmbUnidad), valor(cmbEstado), valor(cmbOrigenFicha),
                txtAutorFicha.getText(), txtDano.getText(), txtCondiciones.getText(), txtMonitoreo.getText(),
                txtCultural.getText(), txtBiologico.getText(), txtEtologico.getText(), txtGenetico.getText(),
                txtResistencia.getText(), txtNutricional.getText(), txtReferencias.getText(), txtNotas.getText(),
                b.version(), b.fechaRevision(), b.catalogo(),
                tblUmbrales.getDatos().stream().map(UmbralFila::registro).toList(),
                tblControl.getDatos().stream().map(ControlFila::registro).toList(),
                tblPredisp.getDatos().stream().map(PredisposicionFila::registro).toList());
        return new CapturaFito(a, f, tblRelaciones.getDatos().stream().map(RelacionFila::registro).toList());
    }

    private static String valor(ComboBox<String> c) {
        String v = c.isEditable() ? c.getEditor().getText() : c.getValue();
        return v == null ? "" : v;
    }

    // =================================================================================== pendientes

    private void vigilarCampos() {
        for (javafx.beans.Observable o : List.of(txtNombre.textProperty(), cmbTipoAgente.valueProperty(),
                txtCientifico.textProperty(), txtSubtipo.textProperty(), txtAutor.textProperty(),
                txtOrden.textProperty(), txtFamilia.textProperty(), txtCausal.textProperty(),
                chkVector.selectedProperty(), txtMorfologia.textProperty(), txtBiologia.textProperty(),
                cmbEstatus.valueProperty(), cmbPotencial.valueProperty(), cmbUnidad.valueProperty(),
                cmbUnidad.getEditor().textProperty(), txtNotaDano.textProperty(), cmbEstado.valueProperty(),
                cmbOrigenFicha.valueProperty(), txtAutorFicha.textProperty(), txtDano.textProperty(),
                txtCondiciones.textProperty(), txtMonitoreo.textProperty(), txtCultural.textProperty(),
                txtBiologico.textProperty(), txtEtologico.textProperty(), txtGenetico.textProperty(),
                txtResistencia.textProperty(), txtNutricional.textProperty(), txtReferencias.textProperty(),
                txtNotas.textProperty())) {
            o.addListener(x -> refrescarPendientes());
        }
    }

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

    /** Qué partes tienen cambios sin guardar, en el orden de las fichas. */
    private record Sucias(boolean agente, boolean ficha, boolean umbrales, boolean control, boolean predisp,
            boolean relaciones) {

        boolean alguna() {
            return agente || ficha || umbrales || control || predisp || relaciones;
        }

        String partes() {
            List<String> l = new ArrayList<>();
            if (agente) {
                l.add("el agente");
            }
            if (ficha) {
                l.add("la ficha");
            }
            if (umbrales) {
                l.add("los umbrales");
            }
            if (control) {
                l.add("el control químico");
            }
            if (predisp) {
                l.add("la predisposición");
            }
            if (relaciones) {
                l.add("las relaciones");
            }
            return String.join(", ", l);
        }
    }

    private Sucias sucias() {
        if (original == null) {
            return new Sucias(false, false, false, false, false, false);
        }
        CapturaFito c = ReglasFito.depurar(leerCaptura());
        CapturaFito o = original;
        Ficha f = c.ficha();
        Ficha b = o.ficha();
        boolean ficha = !f.conHijos(b.umbrales(), b.controles(), b.predisposiciones()).mismoContenido(b);
        return new Sucias(!c.agente().mismoContenido(o.agente()), ficha,
                !mismas(f.umbrales(), b.umbrales(), Umbral::mismo), !f.controles().equals(b.controles()),
                !f.predisposiciones().equals(b.predisposiciones()),
                !mismas(c.relaciones(), o.relaciones(), Relacion::mismo));
    }

    private static <T> boolean mismas(List<T> a, List<T> b, BiPredicate<T, T> igual) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!igual.test(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    /** Marca con «•» el título de cada ficha con cambios sin guardar y habilita «Guardar». */
    private void refrescarPendientes() {
        if (pintando || tabAgente == null) {
            return;
        }
        Sucias s = sucias();
        boolean nuevo = original != null && original.agente().esNuevo();
        pendiente.set(original != null && (s.alguna() || nuevo && !txtNombre.getText().isBlank()));
        tabAgente.setText(T_AGENTE + (s.agente() ? " •" : ""));
        tabFicha.setText(tituloFicha() + (s.ficha() ? " •" : ""));
        tabUmbrales.setText(T_UMBRALES + (s.umbrales() ? " •" : ""));
        tabControl.setText(tituloControl() + (s.control() ? " •" : ""));
        tabPredisp.setText(T_PREDISP + (s.predisp() ? " •" : ""));
        tabRelaciones.setText(T_RELACIONES + (s.relaciones() ? " •" : ""));
    }

    private String tituloFicha() {
        return "Ficha" + (cultivoActual == null ? "" : " (" + cultivoActual.nombre() + ")");
    }

    private String tituloControl() {
        TipoAgente t = cmbTipoAgente.getValue();
        return "Control (" + (t == null ? TipoAgente.PLAGA : t).sistema() + ")";
    }

    private void rotular(TipoAgente t) {
        TipoAgente x = t == null ? TipoAgente.PLAGA : t;
        lblMorfologia.setText(x.rotuloMorfologia());
        lblBiologia.setText(x.rotuloBiologia());
        lblCausal.setText(x.rotuloCausal());
        lblDano.setText(x.rotuloDano());
        lblNutricional.setText(x.rotuloNutricional());
        refrescarPendientes();
    }

    /**
     * Si hay algo sin guardar pregunta Guardar / Descartar. Guardar graba y, si se pudo, sigue; Descartar sigue sin
     * guardar; Esc se queda y ejecuta {@code cancelar}.
     */
    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        for (TablaFX<?> t : List.of(tblUmbrales, tblControl, tblPredisp, tblRelaciones)) {
            t.confirmarEdicion();
        }
        refrescarPendientes();
        if (!pendiente.get()) {
            seguir.run();
            return;
        }
        Sucias s = sucias();
        String que = s.alguna() ? s.partes() : "el agente nuevo";
        DialogosFX.decidir(raiz, "Cambios sin guardar", "Hay cambios sin guardar en " + que + ". «Guardar» los graba y "
                + "continúa; «Descartar» continúa sin guardarlos. Esc regresa a la edición.",
                "Guardar", () -> guardar(seguir), "Descartar", true, () -> {
                    if (original != null) {
                        pintar(original, false);
                    }
                    seguir.run();
                }, cancelar == null ? () -> { } : cancelar);
    }

    void antesDeCerrar(Runnable cerrar) {
        siSinCambios(cerrar, null);
    }

    private void regresar(Runnable r) {
        regresando = true;
        try {
            r.run();
        } finally {
            regresando = false;
        }
    }

    // =================================================================================== acciones

    private void nuevoAgente() {
        Cultivo c = cultivoActual;
        if (c == null) {
            DialogosFX.avisar(raiz, "Nuevo agente", "Elija primero el cultivo.");
            return;
        }
        regresar(() -> lista.getSelectionModel().clearSelection());
        pintar(new CapturaFito(Agente.nuevo(), Ficha.vacia(0, c.id(), c.nombre()), List.of()), false);
        fotos.clear();
        vista.setImage(null);
        lblFoto.setText("");
        fichas.getSelectionModel().select(tabAgente);
        txtNombre.requestFocus();
    }

    /** Graba todo junto; {@code despues} solo si quedó guardado (o no había cambios). */
    private void guardar(Runnable despues) {
        for (TablaFX<?> t : List.of(tblUmbrales, tblControl, tblPredisp, tblRelaciones)) {
            if (!t.confirmarEdicion()) {
                return;
            }
        }
        if (original == null) {
            return;
        }
        CapturaFito antes = original;
        CapturaFito nueva = leerCaptura();
        ejecutar(() -> servicio.guardar(antes, nueva), g -> {
            if (g instanceof FitoServicio.Guardado.Hecho h) {
                pintar(h.captura(), antes.agente().esNuevo());
                recargarAgentes(h.captura().agente().id(), false);
                DialogosFX.notificar(raiz, "Guardado: " + h.captura().agente().nombreComun() + " en "
                        + h.captura().ficha().cultivo());
                if (despues != null) {
                    despues.run();
                }
            } else if (g instanceof FitoServicio.Guardado.SinCambios) {
                refrescarPendientes();
                if (despues != null) {
                    despues.run();
                }
            } else if (g instanceof FitoServicio.Guardado.EnConflicto k) {
                DialogosFX.confirmar(raiz, "Cambiado en otra ventana", "Otra ventana, otro equipo o una "
                        + "sincronización del catálogo cambió este agente mientras lo editaba; no se guardó nada. "
                        + "¿Volver a leerlo? (se pierde lo capturado aquí)", "Volver a leer", true,
                        () -> pintar(k.actual(), true));
            }
        }, "guardar el agente");
    }

    private void eliminarAgente() {
        if (original == null || original.agente().esNuevo()) {
            return;
        }
        Agente a = original.agente();
        DialogosFX.confirmar(raiz, "Eliminar agente", "¿Eliminar «" + a.nombreComun() + "» con TODAS sus fichas (de "
                + "todos los cultivos), relaciones y fotos? No se puede deshacer.", "Eliminar", true,
                () -> ejecutar(() -> {
                    servicio.eliminarAgente(a.id());
                    return null;
                }, x -> {
                    limpiar();
                    recargarAgentes(0, false);
                    DialogosFX.notificar(raiz, "Eliminado: " + a.nombreComun());
                }, "eliminar el agente"));
    }

    // ------------------------------------------------------------------ fotos

    /** Lee la galería del agente (con miniaturas) y selecciona {@code idFoto} o la primera. */
    private void leerFotos(int idAgente, int idFoto) {
        int turno = ++turnoFotos;
        if (idAgente <= 0) {
            fotos.clear();
            vista.setImage(null);
            lblFoto.setText("");
            return;
        }
        ejecutar(() -> {
            List<Foto> l = servicio.fotos(idAgente);
            Map<Integer, Image> m = new HashMap<>();
            for (Foto f : l) {
                byte[] b = servicio.imagen(f.id()).orElse(null);
                if (b != null) {
                    m.put(f.id(), new Image(new ByteArrayInputStream(b), 144, 108, true, true));
                }
            }
            return new Object[]{l, m};
        }, r -> {
            if (turno != turnoFotos) {
                return;
            }
            @SuppressWarnings("unchecked")
            List<Foto> l = (List<Foto>) r[0];
            @SuppressWarnings("unchecked")
            Map<Integer, Image> m = (Map<Integer, Image>) r[1];
            miniaturas.clear();
            miniaturas.putAll(m);
            fotos.setAll(l);
            Foto sel = l.stream().filter(f -> f.id() == idFoto).findFirst().orElse(l.isEmpty() ? null : l.get(0));
            if (sel == null) {
                vista.setImage(null);
                lblFoto.setText("");
            } else {
                listaFotos.getSelectionModel().select(sel);
                mostrarFoto(sel);
            }
        }, "leer las fotos");
    }

    private void mostrarFoto(Foto f) {
        if (f == null) {
            return;
        }
        int turno = turnoFotos;
        ejecutar(() -> servicio.imagen(f.id()).map(b -> new Image(new ByteArrayInputStream(b))).orElse(null), img -> {
            if (turno != turnoFotos) {
                return;
            }
            vista.setImage(img);
            lblFoto.setText(img == null ? "Sin imagen" : (int) img.getWidth() + " × " + (int) img.getHeight() + " px");
            acomodarFoto();
        }, "abrir la foto");
    }

    private void acomodarFoto() {
        Image img = vista.getImage();
        if (img == null || marcoVista == null) {
            return;
        }
        if (tgAjustar.isSelected()) {
            double w = Math.max(50, marcoVista.getViewportBounds().getWidth() - 4);
            double h = Math.max(50, marcoVista.getViewportBounds().getHeight() - 4);
            double esc = Math.min(1, Math.min(w / img.getWidth(), h / img.getHeight()));
            vista.setFitWidth(img.getWidth() * esc);
            vista.setFitHeight(img.getHeight() * esc);
        } else {
            vista.setFitWidth(img.getWidth() * zoom.get());
            vista.setFitHeight(img.getHeight() * zoom.get());
        }
    }

    private void zoomar(double factor) {
        Image img = vista.getImage();
        if (img == null) {
            return;
        }
        if (tgAjustar.isSelected()) {
            zoom.set(vista.getFitWidth() / img.getWidth());
            tgAjustar.setSelected(false);
        }
        zoom.set(Math.max(0.1, Math.min(6, zoom.get() * factor)));
    }

    private void agregarFotos() {
        if (original == null || original.agente().esNuevo()) {
            DialogosFX.avisar(raiz, "Agregar fotos", "Guarde primero el agente para agregarle fotos.");
            return;
        }
        FileChooser fc = new FileChooser();
        fc.setTitle("Fotos del agente");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imágenes (jpg, png)", "*.jpg", "*.jpeg",
                "*.png", "*.JPG", "*.JPEG", "*.PNG"));
        List<File> archivos = fc.showOpenMultipleDialog(ventanaFX());
        if (archivos == null || archivos.isEmpty()) {
            return;
        }
        int idAgente = original.agente().id();
        ejecutar(() -> {
            List<String> malas = new ArrayList<>();
            int ultima = 0;
            for (File f : archivos) {
                try {
                    ultima = servicio.agregarFoto(idAgente, f.getName(), Files.readAllBytes(f.toPath()));
                } catch (ErrorNegocio | java.io.IOException e) {   // la base sí detiene todo
                    malas.add(f.getName() + ": " + e.getMessage());
                }
            }
            return new Object[]{ultima, malas};
        }, r -> {
            @SuppressWarnings("unchecked")
            List<String> malas = (List<String>) r[1];
            leerFotos(idAgente, (Integer) r[0]);
            int bien = archivos.size() - malas.size();
            if (!malas.isEmpty()) {
                DialogosFX.avisar(raiz, "Agregar fotos", bien + " foto(s) agregada(s). No se pudieron agregar:\n"
                        + String.join("\n", malas));
            } else {
                DialogosFX.notificar(raiz, bien + " foto(s) agregada(s)");
            }
        }, "agregar las fotos");
    }

    private void etiquetarFoto() {
        Foto f = listaFotos.getSelectionModel().getSelectedItem();
        if (f == null) {
            return;
        }
        TextField t = new TextField(f.etiqueta());
        FormatosFX.aplicar(t, FormatosFX.texto(120, false));
        t.setPrefColumnCount(30);
        DialogosFX.formulario(raiz, "Etiqueta de la foto", new VBox(6, etiqueta("Etiqueta (adulto, ninfa, síntoma…)"),
                t), "Guardar", Bindings.createBooleanBinding(() -> true), () -> ejecutar(() -> {
                    servicio.etiquetarFoto(f.id(), t.getText());
                    return null;
                }, x -> leerFotos(f.idAgente(), f.id()), "cambiar la etiqueta"));
    }

    private void quitarFoto() {
        Foto f = listaFotos.getSelectionModel().getSelectedItem();
        if (f == null) {
            return;
        }
        DialogosFX.confirmar(raiz, "Quitar foto", "¿Quitar la foto «" + (f.etiqueta().isEmpty() ? "sin etiqueta"
                : f.etiqueta()) + "» de la galería?", "Quitar", true, () -> ejecutar(() -> {
                    servicio.quitarFoto(f.id());
                    return null;
                }, x -> leerFotos(f.idAgente(), 0), "quitar la foto"));
    }

    // =================================================================================== utilidades

    private javafx.stage.Window ventanaFX() {
        return raiz.getScene() == null ? null : raiz.getScene().getWindow();
    }

    /** Lo del anfitrión (Swing), con la ventana de esta pantalla como dueña. */
    private void anfitrion(Consumer<java.awt.Window> accion) {
        if (opciones.anfitrion() == null) {
            return;
        }
        java.awt.Window w = VentanaFX.de(raiz).map(v -> (java.awt.Window) v).orElse(null);
        javax.swing.SwingUtilities.invokeLater(() -> accion.accept(w));
    }

    private static Tab tab(String texto, String icono, Node contenido) {
        Tab t = new Tab(texto, contenido);
        t.setGraphic(new FontIcon(icono));
        t.setClosable(false);
        return t;
    }

    private static Label etiqueta(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static TextArea area(int filas) {
        TextArea t = new TextArea();
        t.setPrefRowCount(filas);
        t.setWrapText(true);
        t.setTextFormatter(new javafx.scene.control.TextFormatter<String>(c ->
                c.getControlNewText().length() > 65_000 ? null : c));
        return t;
    }

    private static ComboBox<String> combo(List<String> opciones) {
        return new ComboBox<>(conVacio(opciones));
    }

    /** Las opciones con «» al inicio (sin dato). */
    private static ObservableList<String> conVacio(List<String> opciones) {
        ObservableList<String> l = FXCollections.observableArrayList("");
        l.addAll(opciones);
        return l;
    }

    private static GridPane rejilla() {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        g.setPadding(new Insets(10, 12, 10, 12));
        ColumnConstraints e1 = new ColumnConstraints();
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        c1.setFillWidth(true);
        ColumnConstraints e2 = new ColumnConstraints();
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setHgrow(Priority.ALWAYS);
        c2.setFillWidth(true);
        g.getColumnConstraints().addAll(e1, c1, e2, c2);
        return g;
    }

    private static void par(GridPane g, int fila, Node e1, Node c1, Node e2, Node c2) {
        g.add(e1, 0, fila);
        g.add(c1, 1, fila);
        g.add(e2, 2, fila);
        g.add(c2, 3, fila);
    }

    private static int ancho(GridPane g, int fila, Label e, TextArea t) {
        e.setWrapText(true);
        e.setMaxWidth(170);
        e.setMinWidth(120);
        GridPane.setValignment(e, javafx.geometry.VPos.TOP);
        g.add(e, 0, fila);
        g.add(t, 1, fila, 3, 1);
        return fila + 1;
    }

    private static ScrollPane desplazable(Node n) {
        ScrollPane s = new ScrollPane(n);
        s.setFitToWidth(true);
        return s;
    }

    /** «leer las fotos» → «Leyendo las fotos», para el aviso de trabajo. */
    static String gerundio(String accion) {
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
    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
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
