package mx.sicra.fx.lotes;

import java.sql.SQLException;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import mx.sicra.core.lotes.Borrado;
import mx.sicra.core.lotes.CapturaLote;
import mx.sicra.core.lotes.CapturaMelga;
import mx.sicra.core.lotes.Croquis;
import mx.sicra.core.lotes.CultivoLote;
import mx.sicra.core.lotes.Georreferencia;
import mx.sicra.core.lotes.Lote;
import mx.sicra.core.lotes.LotesRepositorio;
import mx.sicra.core.lotes.LotesServicio;
import mx.sicra.core.lotes.Melga;
import mx.sicra.core.lotes.MelgaImplicita;
import mx.sicra.core.lotes.Opcion;
import mx.sicra.core.lotes.Predio;
import mx.sicra.core.lotes.ReglasLotes;
import mx.sicra.core.lotes.SistemaCultivo;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Predios, lotes y melgas en fichas ligadas: elegir un predio habilita y carga sus lotes; elegir un lote, sus melgas
 * (sin saltar de ficha). Cada ficha: la tabla a la izquierda y el formulario a la derecha. Todas las reglas son las
 * del núcleo ({@link LotesServicio}).
 */
final class LotesPantalla {

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<String> FERTILIDAD = List.of("(no definida)", "ALTA", "MEDIA ALTA", "MEDIA",
            "MEDIA BAJA", "BAJA");
    private static final Opcion SIN_PROTOCOLO = new Opcion(null, "(ninguna)");
    private static final Opcion SIN_ORIGEN = new Opcion(null, "(sin especificar)");
    private static final Opcion ORIGEN_OTRO = new Opcion(-1, "Otro origen…");

    private final OpcionesLotes opciones;
    private final LotesServicio servicio;
    private final LotesRepositorio repo;
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final DecimalFormat dos = new DecimalFormat("#,##0.00");
    private final DecimalFormat entero = new DecimalFormat("#,##0");
    private final DecimalFormat campoSup = new DecimalFormat("0.00");

    private final TabPane fichas = new TabPane();
    private final Tab tabPredios = new Tab("Predios");
    private final Tab tabLotes = new Tab("Lotes");
    private final Tab tabMelgas = new Tab("Melgas");

    private List<CultivoLote> cultivos = List.of();
    private LotesFX.Destino pendiente;
    /** Al regresar una selección tras «Esc» no se vuelve a preguntar. */
    private boolean regresando;

    LotesPantalla(OpcionesLotes opciones, LotesServicio servicio) {
        this.opciones = opciones;
        this.servicio = servicio;
        this.repo = servicio.repositorio();
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1420, 900);
        FontIcon icono = new FontIcon("mdi2v-view-grid-outline");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Predios, lotes y melgas");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Elija un predio para ver sus lotes y un lote para ver sus melgas.");
        sub.getStyleClass().add("text-muted");
        Label empresa = new Label(opciones.razonSocial() == null ? "" : "Empresa: " + opciones.razonSocial());
        empresa.getStyleClass().add("text-muted");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub), hueco, empresa);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 10, 0));
        raiz.setTop(cabeza);

        tabPredios.setContent(fichaPredios());
        tabLotes.setContent(fichaLotes());
        tabMelgas.setContent(fichaMelgas());
        for (Tab t : List.of(tabPredios, tabLotes, tabMelgas)) {
            t.setClosable(false);
        }
        fichas.getTabs().setAll(tabPredios, tabLotes, tabMelgas);
        tabLotes.setDisable(true);
        tabMelgas.setDisable(true);
        raiz.setCenter(fichas);
        raiz.setBottom(pie());
    }

    private Node pie() {
        Button sinNutricion = new Button("Días sin nutrición");
        Button aportes = new Button("Aportes IA/Bioest/Si…");
        Button cosecha = new Button("Programa de cosecha");
        Button expediente = new Button("Expediente del lote");
        Button cerrar = new Button("Cerrar");
        sinNutricion.setOnAction(e -> {
            Lote l = loteGuardado();
            anfitrion(w -> opciones.anfitrion().diasSinNutricion(w, l.id(), l.nombre()));
        });
        aportes.setOnAction(e -> pedirRangoAportes());
        cosecha.setOnAction(e -> anfitrion(w -> opciones.anfitrion().programaCosecha(w)));
        expediente.setOnAction(e -> {
            Lote l = loteGuardado();
            anfitrion(w -> opciones.anfitrion().expediente(w, l.id()));
        });
        cerrar.setOnAction(e -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));
        var sinLote = loteActual.isNull().or(ocupado);
        sinNutricion.disableProperty().bind(sinLote);
        aportes.disableProperty().bind(sinLote);
        expediente.disableProperty().bind(sinLote);
        cosecha.disableProperty().bind(ocupado);
        sinNutricion.setTooltip(new Tooltip("Días sin nutrición del lote elegido (todos los lotes: Informes)"));
        aportes.setTooltip(new Tooltip("Aportes semanales de hormonales, bioestimulantes y silicio del lote elegido"));
        boolean conAnfitrion = opciones.anfitrion() != null;
        for (Button b : List.of(sinNutricion, aportes, cosecha, expediente)) {
            b.setVisible(conAnfitrion);
            b.setManaged(conAnfitrion);
        }
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox pie = new HBox(8, lblEstado, hueco, sinNutricion, aportes, cosecha, expediente, cerrar);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        lblEstado.getStyleClass().add("text-muted");
        return pie;
    }

    private final Label lblEstado = new Label();

    /** Tabla a la izquierda (con búsqueda y conteo), formulario a la derecha, barra de acciones abajo. */
    private Node ficha(String clave, TablaFX<?> tabla, TextField buscar, Label conteo, Label tituloForm,
            Node formulario, BarraAccionesFX barra) {
        buscar.setPromptText("Buscar");
        HBox.setHgrow(buscar, Priority.ALWAYS);
        conteo.getStyleClass().add("text-muted");
        conteo.setMinWidth(Region.USE_PREF_SIZE);
        HBox arriba = new HBox(6, buscar, conteo);
        arriba.setAlignment(Pos.CENTER_LEFT);
        VBox izq = new VBox(6, arriba, tabla);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        izq.setPadding(new Insets(8, 8, 0, 0));
        izq.setMinWidth(300);
        tituloForm.getStyleClass().add("title-4");
        ScrollPane scroll = new ScrollPane(formulario);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("edge-to-edge");
        VBox der = new VBox(8, tituloForm, scroll, barra);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        der.setPadding(new Insets(8, 0, 0, 14));
        der.setMinWidth(560);
        BarraAccionesFX.ocultar(barra.getCerrar());
        SplitPane split = new SplitPane(izq, der);
        DivisorFX.recordar(split, "lotesFX." + clave, 0.38);
        return split;
    }

    private static GridPane rejilla() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        g.getColumnConstraints().setAll(new ColumnConstraints(), crece(), new ColumnConstraints(), crece());
        g.getColumnConstraints().get(0).setMinWidth(Region.USE_PREF_SIZE);
        g.getColumnConstraints().get(2).setMinWidth(Region.USE_PREF_SIZE);
        return g;
    }

    private static ColumnConstraints crece() {
        ColumnConstraints c = new ColumnConstraints();
        c.setHgrow(Priority.ALWAYS);
        c.setMinWidth(120);
        return c;
    }

    private static Label etiqueta(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    /** Campo de solo lectura + botón «Elegir…». */
    private static HBox conBoton(TextField campo, Button boton) {
        campo.setEditable(false);
        campo.setFocusTraversable(false);
        boton.setMinWidth(Region.USE_PREF_SIZE);
        HBox h = new HBox(6, campo, boton);
        HBox.setHgrow(campo, Priority.ALWAYS);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private static <T> void convertidor(ComboBox<T> c, java.util.function.Function<T, String> texto) {
        c.setConverter(new StringConverter<>() {
            @Override
            public String toString(T t) {
                return t == null ? "" : texto.apply(t);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        });
        c.setMaxWidth(Double.MAX_VALUE);
    }

    // =================================================================================== PREDIOS

    private final TablaFX<Predio> tablaPredios = new TablaFX<>();
    private final TextField buscarPredio = new TextField();
    private final Label conteoPredios = new Label();
    private final Label tituloPredio = new Label();
    private final TextField txtNombrePredio = new TextField();
    private final TextField txtMunicipio = new TextField();
    private final Button btnMunicipio = new Button("Elegir…");
    private final TextField txtSupPredio = new TextField();
    private final TextField txtPropietario = new TextField();
    private final ComboBox<String> cmbTenencia = new ComboBox<>();
    private final Label lblVencimiento = new Label();
    private final Button btnVencimiento = new Button("Registrar vencimiento…");
    private final Button btnContratos = new Button("Contratos de arrendamiento…");
    private final Label lblResumenPredio = new Label();
    private final BarraAccionesFX barraPredio = new BarraAccionesFX();
    private final ObjectProperty<Predio> predioActual = new SimpleObjectProperty<>();
    private final BooleanProperty editandoPredio = new SimpleBooleanProperty();
    private final BooleanProperty conVencimientos = new SimpleBooleanProperty();
    private int idMunicipio;
    private String huellaPredio = "";

    private Node fichaPredios() {
        tablaPredios.columnaId("ID", Predio::id);
        tablaPredios.columnaTexto("Predio", Predio::nombre).setPrefWidth(200);
        tablaPredios.columnaTexto("Municipio", p -> p.municipio() == null ? "" : p.municipio()).setPrefWidth(140);
        tablaPredios.columnaDecimal("Sup. (ha)", Predio::superficie, 2).setPrefWidth(80);
        tablaPredios.columnaTexto("Tenencia", Predio::tenencia).setPrefWidth(90);
        tablaPredios.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaPredios.filtrarCon(buscarPredio.textProperty(), p -> p.id() + " " + p.nombre() + " " + p.municipio() + " "
                + p.propietario() + " " + p.tenencia());
        tablaPredios.setMensajeVacio("La empresa no tiene predios");
        conteoPredios.textProperty().bind(Bindings.createStringBinding(() -> conteo(tablaPredios.filasVisibles().get(),
                "predio", "predios"), tablaPredios.filasVisibles()));
        tablaPredios.seleccionado().addListener((o, a, p) -> {
            if (regresando || p == null || p.equals(predioActual.get())) {
                return;
            }
            siSinCambios(() -> abrirPredio(p), () -> regresar(() -> seleccionarEn(tablaPredios, predioActual.get())));
        });

        FormatosFX.aplicar(txtNombrePredio, FormatosFX.texto(85, true));
        FormatosFX.aplicar(txtPropietario, FormatosFX.texto(85, true));
        FormatosFX.aplicar(txtSupPredio, FormatosFX.decimal(4, false));
        cmbTenencia.getItems().setAll(Predio.TENENCIAS);
        cmbTenencia.setPromptText("Seleccione tipo de tenencia");
        cmbTenencia.setMaxWidth(Double.MAX_VALUE);
        btnMunicipio.setOnAction(e -> elegirMunicipio());
        // Con la tenencia GUARDADA: un predio que se acaba de cambiar a RENTADO se guarda primero (y entonces se
        // recuerda el vencimiento). Uno que ya no es rentado pero tiene vencimientos los puede corregir o borrar.
        btnVencimiento.setOnAction(e -> {
            Predio p = predioActual.get();
            enSwing(w -> {
                VencimientosRentaFX.abrir(w, TemaFX.tema(), p, opciones.auditar());
                Platform.runLater(() -> {
                    if (p.equals(predioActual.get())) {
                        leerVencimiento(p);
                    }
                });
            });
        });
        btnContratos.setOnAction(e -> anfitrion(w -> opciones.anfitrion().contratos(w)));
        btnVencimiento.disableProperty().bind(Bindings.createBooleanBinding(() -> predioActual.get() == null
                || !(predioActual.get().rentado() || conVencimientos.get()) || ocupado.get(), predioActual,
                conVencimientos, ocupado));
        btnVencimiento.setText("Vencimientos de renta…");
        btnVencimiento.setTooltip(new Tooltip("Registrar, corregir o eliminar las fechas de vencimiento de la renta "
                + "del predio (con la tenencia guardada)"));
        btnContratos.disableProperty().bind(ocupado);
        lblResumenPredio.getStyleClass().add("text-muted");
        lblResumenPredio.setWrapText(true);

        GridPane g = rejilla();
        g.addRow(0, etiqueta("Nombre del predio *"), txtNombrePredio);
        GridPane.setColumnSpan(txtNombrePredio, 3);
        g.addRow(1, etiqueta("Municipio *"), conBoton(txtMunicipio, btnMunicipio), etiqueta("Superficie (ha) *"),
                txtSupPredio);
        g.addRow(2, etiqueta("Propietario *"), txtPropietario);
        GridPane.setColumnSpan(txtPropietario, 3);
        g.addRow(3, etiqueta("Tenencia *"), cmbTenencia, etiqueta("Último vencimiento"), lblVencimiento);
        HBox renta = new HBox(8, btnVencimiento, btnContratos);
        g.add(renta, 1, 4, 3, 1);
        g.add(lblResumenPredio, 0, 5, 4, 1);
        g.setPadding(new Insets(4, 8, 4, 0));
        for (Node n : List.of(txtNombrePredio, txtMunicipio, btnMunicipio, txtSupPredio, txtPropietario, cmbTenencia)) {
            n.disableProperty().bind(editandoPredio.not().or(ocupado));
        }
        tituloPredio.textProperty().bind(Bindings.createStringBinding(() -> !editandoPredio.get()
                ? "Elija un predio o «Nuevo predio»" : predioActual.get() == null ? "Predio nuevo (sin guardar)"
                : predioActual.get().nombre(), editandoPredio, predioActual));

        barraPredio.getNuevo().setText("Nuevo predio");
        barraPredio.getBorrar().setText("Eliminar predio");
        barraPredio.nuevoHabilitadoProperty().bind(ocupado.not());
        barraPredio.borrarHabilitadoProperty().bind(predioActual.isNotNull().and(ocupado.not()));
        barraPredio.guardarHabilitadoProperty().bind(editandoPredio.and(ocupado.not()));
        barraPredio.setOnNuevo(() -> siSinCambios(this::nuevoPredio, null));
        barraPredio.setOnGuardar(() -> guardarPredio(null));
        barraPredio.setOnBorrar(this::borrarPredio);
        return ficha("predios", tablaPredios, buscarPredio, conteoPredios, tituloPredio, g, barraPredio);
    }

    private String huellaPredio() {
        return String.join("|", txtNombrePredio.getText(), String.valueOf(idMunicipio), txtSupPredio.getText(),
                txtPropietario.getText(), String.valueOf(cmbTenencia.getValue()));
    }

    private boolean predioSucio() {
        return editandoPredio.get() && !huellaPredio().equals(huellaPredio);
    }

    private void cargarPredios(Runnable despues) {
        ejecutar(() -> repo.predios(opciones.idEmpresa()), l -> {
            regresar(() -> tablaPredios.setDatos(l));
            if (despues != null) {
                despues.run();
            }
        }, "leer los predios");
    }

    private void nuevoPredio() {
        regresar(() -> tablaPredios.getSelectionModel().clearSelection());
        predioActual.set(null);
        idMunicipio = 0;
        txtNombrePredio.clear();
        txtMunicipio.clear();
        txtSupPredio.clear();
        txtPropietario.clear();
        cmbTenencia.setValue(null);
        lblVencimiento.setText("");
        lblResumenPredio.setText("");
        editandoPredio.set(true);
        huellaPredio = huellaPredio();
        cerrarLote();
        tabLotes.setDisable(true);
        tabLotes.setText("Lotes");
        txtNombrePredio.requestFocus();
    }

    private void abrirPredio(Predio p) {
        abrirPredioY(p, null);
    }

    private void leerVencimiento(Predio p) {
        lblVencimiento.getStyleClass().removeAll("revision-error", "revision-aviso");
        lblVencimiento.setText("—");
        conVencimientos.set(false);
        ejecutar(() -> repo.ultimoVencimientoRenta(p.id()), f -> {
            if (!p.equals(predioActual.get())) {
                return;
            }
            conVencimientos.set(f != null);
            if (f != null) {
                ReglasLotes.PlazoRenta plazo = ReglasLotes.plazoRenta(f, LocalDate.now());
                lblVencimiento.setText(FECHA.format(f) + (p.rentado() ? "  ·  " + plazo.texto() : ""));
                if (p.rentado() && plazo.dias() <= ReglasLotes.AVISO_RENTA_DIAS) {
                    lblVencimiento.getStyleClass().add(plazo.vencido() ? "revision-error" : "revision-aviso");
                }
            } else if (p.rentado()) {
                lblVencimiento.setText("SIN FECHA");
                lblVencimiento.getStyleClass().add("revision-error");
                DialogosFX.notificar(raiz, "Recuerde ingresar la fecha del vencimiento de la Renta");
            }
        }, "leer el vencimiento de la renta");
    }

    private Predio predioCapturado() {
        Predio p = predioActual.get();
        return new Predio(p == null ? 0 : p.id(), opciones.idEmpresa(), txtNombrePredio.getText().trim(), idMunicipio,
                txtMunicipio.getText(), decimal(txtSupPredio), txtPropietario.getText().trim(), cmbTenencia.getValue());
    }

    private void guardarPredio(Runnable siGuardo) {
        Predio capt = predioCapturado();
        ejecutar(() -> {
            int id = servicio.guardarPredio(capt);
            return new Object[]{id, servicio.avisoVencimiento(new Predio(id, capt.idEmpresa(), capt.nombre(),
                    capt.idMunicipio(), capt.municipio(), capt.superficie(), capt.propietario(), capt.tenencia()))};
        }, r -> {
            int id = (int) r[0];
            huellaPredio = huellaPredio();
            DialogosFX.notificar(raiz, capt.id() == 0 ? "Predio guardado" : "Predio actualizado");
            if (r[1] != null) {
                DialogosFX.informar(raiz, "Predio rentado", (String) r[1]
                        + ": use «Registrar vencimiento…».");
            }
            predioActual.set(null);
            cargarPredios(() -> {
                Predio p = tablaPredios.getDatos().stream().filter(x -> x.id() == id).findFirst().orElse(null);
                if (p != null) {
                    seleccionarEn(tablaPredios, p);
                    abrirPredio(p);
                }
                if (siGuardo != null) {
                    siGuardo.run();
                }
            });
        }, "guardar el predio");
    }

    private void borrarPredio() {
        Predio p = predioActual.get();
        DialogosFX.confirmar(raiz, "Eliminar predio", "¿Eliminar el predio «" + p.nombre()
                + "»? Solo se puede si no tiene lotes, vencimientos de renta, contratos ni movimientos de almacén.",
                "Eliminar", true, () -> ejecutar(() -> servicio.borrarPredio(p.id()), r -> {
                    if (r != Borrado.Predio.OK) {
                        DialogosFX.avisar(raiz, "Eliminar predio", r.mensaje());
                        return;
                    }
                    DialogosFX.notificar(raiz, r.mensaje());
                    predioActual.set(null);
                    editandoPredio.set(false);
                    tabLotes.setDisable(true);
                    tabLotes.setText("Lotes");
                    cerrarLote();
                    cargarPredios(null);
                }, "eliminar el predio"));
    }

    private void elegirMunicipio() {
        int actual = idMunicipio;
        enSwing(w -> {
            var r = mx.sicra.fx.municipios.SelectorMunicipioFX.seleccionar(w, TemaFX.tema(), actual);
            Platform.runLater(() -> r.ifPresent(m -> {
                idMunicipio = m.id();
                txtMunicipio.setText(m.nombre());
            }));
        });
    }

    // =================================================================================== LOTES

    private final TablaFX<Lote> tablaLotes = new TablaFX<>();
    private final TextField buscarLote = new TextField();
    private final Label conteoLotes = new Label();
    private final Label tituloLote = new Label();
    private final TextField txtNombreLote = new TextField();
    private final ComboBox<Opcion> cmbCiclo = new ComboBox<>();
    private final Button btnCiclos = new Button("Ciclos…");
    private final ComboBox<CultivoLote> cmbCultivo = new ComboBox<>();
    private final TextField txtSupLote = new TextField();
    private final TextField txtPrograma = new TextField();
    private final Button btnPrograma = new Button("Elegir…");
    private final ComboBox<Opcion> cmbProtocolo = new ComboBox<>();
    private final ComboBox<Opcion> cmbEstacion = new ComboBox<>();
    private final Label lblEstadoLote = new Label();
    private final Button btnEstadoLote = new Button();
    private final ComboBox<String> cmbFertilidad = new ComboBox<>();
    private final Label lblObjetivo = etiqueta("Cosecha objetivo");
    private final DatePicker dpObjetivo = new DatePicker();
    private final Label lblCicloObjetivo = etiqueta("Ciclo objetivo (días)");
    private final TextField txtCicloObjetivo = new TextField();
    private final DatePicker dpSiembraLote = new DatePicker();
    private final TextField txtDensidadLote = new TextField();
    private final TextField txtVariedadLote = new TextField();
    private final Button btnVariedadLote = new Button("Elegir…");
    private final TextField txtRendimiento = new TextField();
    private final TextField txtLatitud = new TextField();
    private final ComboBox<String> cmbHemLat = new ComboBox<>();
    private final TextField txtLongitud = new TextField();
    private final ComboBox<String> cmbHemLon = new ComboBox<>();
    private final Button btnMapa = new Button("Ver en mapa");
    private final Label lblResumenLote = new Label();
    private final ComboBox<String> cmbRiego = new ComboBox<>();
    private final ComboBox<String> cmbFertirriego = siNo();
    private final ComboBox<String> cmbEncamado = siNo();
    private final TextField txtHileras = new TextField();
    private final TextField txtAnchoCama = new TextField();
    private final TextField txtDistCamas = new TextField();
    private final TextField txtDistHileras = new TextField();
    private final TextField txtDistPlantas = new TextField();
    private final ComboBox<String> cmbSiembra = new ComboBox<>();
    private final TextField txtOrientacion = new TextField();
    private final ComboBox<String> cmbAcolchado = siNo();
    private final ComboBox<String> cmbColor = new ComboBox<>();
    private final ComboBox<String> cmbCobertura = siNo();
    private final ComboBox<String> cmbMallasombra = siNo();
    private final ImageView imgCroquis = new ImageView();
    private final Label lblCroquis = new Label();
    private final Button btnCroquis = new Button("Ver / cargar croquis…");
    private final CheckBox chkAutoCroquis = new CheckBox("Cargar la vista previa al elegir el lote");
    private final BarraAccionesFX barraLote = new BarraAccionesFX();
    private final ObjectProperty<Lote> loteActual = new SimpleObjectProperty<>();
    private final BooleanProperty editandoLote = new SimpleBooleanProperty();
    private final BooleanProperty granos = new SimpleBooleanProperty();
    private final List<Node> soloGranos = new ArrayList<>();
    private int idProgNut;
    private int idVariedadLote;
    private String huellaLote = "";

    private static final List<String> RIEGO_COD = List.of("TEMPORAL", "GOTEO", "ASPERSION", "MICROASPERSION",
            "GRAVEDAD");
    private static final List<String> RIEGO_TXT = List.of("Temporal / Sin riego", "Goteo", "Aspersión",
            "Microaspersión", "Gravedad (rodado)");
    private static final List<String> SIEMBRA_COD = List.of("RECTANGULAR", "TRESBOLILLO");
    private static final List<String> SIEMBRA_TXT = List.of("Rectangular / Marco real", "Tresbolillo");
    private static final List<String> COLOR_COD = List.of("PLATA", "NEGRO", "BLANCO", "TRANSPARENTE", "OTRO");
    private static final List<String> COLOR_TXT = List.of("Plata", "Negro", "Blanco", "Transparente", "Otro");
    private static final String NO_ESPECIFICADO = "(no especificado)";

    private static ComboBox<String> siNo() {
        ComboBox<String> c = new ComboBox<>();
        c.getItems().setAll(NO_ESPECIFICADO, "Sí", "No");
        c.setValue(NO_ESPECIFICADO);
        c.setMaxWidth(Double.MAX_VALUE);
        return c;
    }

    private Node fichaLotes() {
        tablaLotes.columnaId("ID", Lote::id);
        tablaLotes.columnaTexto("Lote", Lote::nombre).setPrefWidth(180);
        tablaLotes.columnaTexto("Ciclo", Lote::ciclo).setPrefWidth(110);
        tablaLotes.columnaDecimal("Sup. (ha)", Lote::superficie, 2).setPrefWidth(80);
        tablaLotes.columnaTexto("Estado", Lote::estado).setPrefWidth(80);
        tablaLotes.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaLotes.setFilaAtenuada(l -> !l.activo());
        tablaLotes.filtrarCon(buscarLote.textProperty(), l -> l.id() + " " + l.nombre() + " " + l.ciclo() + " " + l.estado() + " "
                + l.programa());
        tablaLotes.setMensajeVacio("El predio no tiene lotes");
        conteoLotes.textProperty().bind(Bindings.createStringBinding(() -> conteo(tablaLotes.filasVisibles().get(),
                "lote", "lotes"), tablaLotes.filasVisibles()));
        tablaLotes.seleccionado().addListener((o, a, l) -> {
            if (regresando || l == null || l.equals(loteActual.get())) {
                return;
            }
            siSinCambios(() -> abrirLote(l), () -> regresar(() -> seleccionarEn(tablaLotes, loteActual.get())));
        });

        FormatosFX.aplicar(txtNombreLote, FormatosFX.texto(60, true));
        FormatosFX.aplicar(txtSupLote, FormatosFX.decimal(4, false));
        FormatosFX.aplicar(txtCicloObjetivo, FormatosFX.entero(4));
        FormatosFX.aplicar(txtDensidadLote, FormatosFX.entero(7));
        FormatosFX.aplicar(txtRendimiento, FormatosFX.decimal(2, false));
        for (TextField t : List.of(txtHileras, txtAnchoCama, txtDistCamas, txtDistHileras, txtDistPlantas)) {
            FormatosFX.aplicar(t, FormatosFX.entero(5));
        }
        FormatosFX.aplicar(txtOrientacion, FormatosFX.texto(20, false));
        convertidor(cmbCiclo, Opcion::nombre);
        convertidor(cmbCultivo, CultivoLote::nombre);
        convertidor(cmbProtocolo, Opcion::nombre);
        convertidor(cmbEstacion, Opcion::nombre);
        cmbFertilidad.getItems().setAll(FERTILIDAD);
        cmbFertilidad.setMaxWidth(Double.MAX_VALUE);
        cmbFertilidad.setTooltip(new Tooltip("Fertilidad del suelo del lote, para descontar el aporte del suelo"));
        cmbProtocolo.setTooltip(new Tooltip("Plantilla de protocolo de cultivo propia del lote"));
        cmbRiego.getItems().setAll(conNoEspecificado(RIEGO_TXT));
        cmbSiembra.getItems().setAll(conNoEspecificado(SIEMBRA_TXT));
        cmbColor.getItems().setAll(conNoEspecificado(COLOR_TXT));
        for (ComboBox<String> c : List.of(cmbRiego, cmbSiembra, cmbColor)) {
            c.setValue(NO_ESPECIFICADO);
            c.setMaxWidth(Double.MAX_VALUE);
        }
        txtOrientacion.setPromptText("p. ej. N–S");
        cmbHemLat.getItems().setAll("N", "S");
        cmbHemLon.getItems().setAll("E", "W");
        cmbHemLat.setValue("N");
        cmbHemLon.setValue("W");
        txtLatitud.setPromptText("14°15'26.25\" o decimal");
        txtLongitud.setPromptText("97°04'34\" o decimal");
        txtLatitud.focusedProperty().addListener((o, a, f) -> {
            if (!f) {
                normalizar(txtLatitud, cmbHemLat, true);
            }
        });
        txtLongitud.focusedProperty().addListener((o, a, f) -> {
            if (!f) {
                normalizar(txtLongitud, cmbHemLon, false);
            }
        });
        cmbEncamado.valueProperty().addListener((o, a, v) -> {
            boolean si = "Sí".equals(v);
            if (!si) {
                txtDistCamas.clear();
            }
        });
        cmbCultivo.valueProperty().addListener((o, a, c) -> {
            if (!regresando) {
                alCambiarCultivo(c, true);
            }
        });
        btnCiclos.setOnAction(e -> enSwing(w -> {
            mx.sicra.fx.ciclos.CiclosFX.abrir(w, TemaFX.tema());
            Platform.runLater(this::recargarCiclos);
        }));
        btnPrograma.setOnAction(e -> elegirPrograma());
        btnVariedadLote.setOnAction(e -> elegirVariedad(idVariedadLote, (id, n) -> {
            idVariedadLote = id;
            txtVariedadLote.setText(n);
        }));
        btnEstadoLote.setOnAction(e -> cambiarEstado());
        btnMapa.setOnAction(e -> {
            Lote l = loteActual.get();
            int id = l == null ? 0 : l.id();
            anfitrion(w -> opciones.anfitrion().mapa(w, id, lem -> Platform.runLater(() -> {
                Lote act = loteActual.get();
                if (act != null && act.id() == lem.idLote()) {
                    mostrarCoordenadas(lem.latitud(), lem.longitud());
                }
            })));
        });
        btnCroquis.setOnAction(e -> {
            Lote l = loteActual.get();
            anfitrion(w -> opciones.anfitrion().verCroquis(w, l.id(), l.nombre(),
                    () -> Platform.runLater(() -> vistaCroquis(l.id()))));
        });
        chkAutoCroquis.setSelected(true);
        chkAutoCroquis.selectedProperty().addListener((o, a, s) -> {
            Lote l = loteActual.get();
            if (s && l != null) {
                vistaCroquis(l.id());
            } else if (!s) {
                imgCroquis.setImage(null);
                lblCroquis.setText("Carga automática desactivada");
            }
        });
        btnMapa.setTooltip(new Tooltip("Mapa de lotes centrado en este lote (sin lote elegido: todos); ahí se puede "
                + "ubicar o mover con el ratón"));

        GridPane g = rejilla();
        int y = 0;
        g.addRow(y++, etiqueta("Nombre del lote *"), txtNombreLote, etiqueta("Cultivo *"), cmbCultivo);
        g.addRow(y++, etiqueta("Ciclo *"), conCombo(cmbCiclo, btnCiclos), etiqueta("Superficie (ha) *"), txtSupLote);
        g.addRow(y++, etiqueta("Programa *"), conBoton(txtPrograma, btnPrograma));
        GridPane.setColumnSpan(g.getChildren().get(g.getChildren().size() - 1), 3);
        g.addRow(y++, etiqueta("Plantilla de protocolo"), cmbProtocolo, etiqueta("Estación climática"), cmbEstacion);
        g.addRow(y++, lblObjetivo, dpObjetivo, lblCicloObjetivo, txtCicloObjetivo);
        g.addRow(y++, etiqueta("Fertilidad del suelo"), cmbFertilidad, etiqueta("Estado"),
                new HBox(8, lblEstadoLote, btnEstadoLote));
        Label lSiembra = etiqueta("Fecha de siembra *");
        Label lDens = etiqueta("Densidad (pl/ha) *");
        Label lVar = etiqueta("Variedad *");
        Label lRend = etiqueta("Rend. objetivo (kg/ha)");
        HBox var = conBoton(txtVariedadLote, btnVariedadLote);
        g.addRow(y++, lSiembra, dpSiembraLote, lDens, txtDensidadLote);
        g.addRow(y++, lVar, var, lRend, txtRendimiento);
        soloGranos.addAll(List.of(lSiembra, dpSiembraLote, lDens, txtDensidadLote, lVar, var, lRend, txtRendimiento));
        for (Node n : soloGranos) {
            n.visibleProperty().bind(granos);
            n.managedProperty().bind(granos);
        }
        dpObjetivo.setMaxWidth(Double.MAX_VALUE);
        dpSiembraLote.setMaxWidth(Double.MAX_VALUE);
        lblEstadoLote.setMinWidth(Region.USE_PREF_SIZE);
        btnEstadoLote.setMinWidth(Region.USE_PREF_SIZE);

        GridPane geo = rejilla();
        geo.addRow(0, etiqueta("Latitud"), conCombo(txtLatitud, cmbHemLat), etiqueta("Longitud"),
                conCombo(txtLongitud, cmbHemLon));
        geo.add(btnMapa, 1, 1);
        TitledPane tGeo = new TitledPane("Georreferencia (punto medio del lote)", geo);

        GridPane sc = rejilla();
        sc.addRow(0, etiqueta("Sistema de riego"), cmbRiego, etiqueta("Fertirriego"), cmbFertirriego);
        sc.addRow(1, etiqueta("Encamado"), cmbEncamado, etiqueta("Hileras por cama"), txtHileras);
        sc.addRow(2, etiqueta("Ancho de cama (cm)"), txtAnchoCama, etiqueta("Dist. entre camas (cm)"), txtDistCamas);
        sc.addRow(3, etiqueta("Dist. entre hileras (cm)"), txtDistHileras, etiqueta("Dist. entre plantas (cm)"),
                txtDistPlantas);
        sc.addRow(4, etiqueta("Sistema de siembra"), cmbSiembra, etiqueta("Orientación"), txtOrientacion);
        sc.addRow(5, etiqueta("Acolchado plástico"), cmbAcolchado, etiqueta("Color de acolchado"), cmbColor);
        sc.addRow(6, etiqueta("Cobertura plástica"), cmbCobertura, etiqueta("Mallasombra"), cmbMallasombra);
        TitledPane tSc = new TitledPane("Sistema de cultivo", sc);
        tSc.setExpanded(false);

        imgCroquis.setFitWidth(300);
        imgCroquis.setFitHeight(200);
        imgCroquis.setPreserveRatio(true);
        lblCroquis.getStyleClass().add("text-muted");
        StackPane vista = new StackPane(lblCroquis, imgCroquis);
        vista.setMinSize(300, 120);
        vista.setAlignment(Pos.CENTER_LEFT);
        VBox croquis = new VBox(6, vista, new HBox(10, btnCroquis, chkAutoCroquis));
        TitledPane tCroquis = new TitledPane("Croquis", croquis);

        lblResumenLote.getStyleClass().add("text-muted");
        lblResumenLote.setWrapText(true);
        VBox form = new VBox(10, g, lblResumenLote, tGeo, tSc, tCroquis);
        form.setPadding(new Insets(4, 8, 4, 0));

        for (Node n : List.of(txtNombreLote, cmbCiclo, btnCiclos, txtSupLote, btnPrograma, cmbProtocolo, cmbEstacion,
                cmbFertilidad, dpObjetivo, txtCicloObjetivo, dpSiembraLote, txtDensidadLote, btnVariedadLote,
                txtRendimiento, txtLatitud, cmbHemLat, txtLongitud, cmbHemLon, cmbRiego, cmbFertirriego, cmbEncamado,
                txtHileras, txtAnchoCama, txtDistHileras, txtDistPlantas, cmbSiembra, txtOrientacion, cmbAcolchado,
                cmbColor, cmbCobertura, cmbMallasombra)) {
            n.disableProperty().bind(editandoLote.not().or(ocupado));
        }
        txtDistCamas.disableProperty().bind(editandoLote.not().or(ocupado).or(cmbEncamado.valueProperty()
                .isNotEqualTo("Sí")));
        // El cultivo se fija al crear el lote.
        cmbCultivo.disableProperty().bind(editandoLote.not().or(ocupado).or(loteActual.isNotNull()));
        btnEstadoLote.disableProperty().bind(loteActual.isNull().or(ocupado));
        btnCroquis.disableProperty().bind(loteActual.isNull().or(ocupado));
        btnMapa.disableProperty().bind(ocupado);
        tituloLote.textProperty().bind(Bindings.createStringBinding(() -> !editandoLote.get()
                ? "Elija un lote o «Nuevo lote»" : loteActual.get() == null ? "Lote nuevo (sin guardar)"
                : loteActual.get().nombre() + " · " + loteActual.get().ciclo(), editandoLote, loteActual));

        barraLote.getNuevo().setText("Nuevo lote");
        barraLote.getBorrar().setText("Eliminar lote");
        barraLote.nuevoHabilitadoProperty().bind(predioActual.isNotNull().and(ocupado.not()));
        barraLote.borrarHabilitadoProperty().bind(loteActual.isNotNull().and(ocupado.not()));
        barraLote.guardarHabilitadoProperty().bind(editandoLote.and(ocupado.not()));
        barraLote.setOnNuevo(() -> siSinCambios(this::nuevoLote, null));
        barraLote.setOnGuardar(() -> guardarLote(null));
        barraLote.setOnBorrar(this::borrarLote);
        return ficha("lotes", tablaLotes, buscarLote, conteoLotes, tituloLote, form, barraLote);
    }

    private static List<String> conNoEspecificado(List<String> l) {
        List<String> r = new ArrayList<>();
        r.add(NO_ESPECIFICADO);
        r.addAll(l);
        return r;
    }

    private static HBox conCombo(Node principal, Node extra) {
        HBox h = new HBox(6, principal, extra);
        HBox.setHgrow(principal, Priority.ALWAYS);
        if (principal instanceof Region r) {
            r.setMaxWidth(Double.MAX_VALUE);
        }
        if (extra instanceof Region r) {
            r.setMinWidth(Region.USE_PREF_SIZE);
        }
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private String huellaLote() {
        return String.join("|", txtNombreLote.getText(), String.valueOf(cmbCiclo.getValue()),
                String.valueOf(cmbCultivo.getValue()), txtSupLote.getText(), String.valueOf(idProgNut),
                String.valueOf(cmbProtocolo.getValue()), String.valueOf(cmbEstacion.getValue()),
                String.valueOf(cmbFertilidad.getValue()), String.valueOf(dpObjetivo.getValue()),
                txtCicloObjetivo.getText(), String.valueOf(dpSiembraLote.getValue()), txtDensidadLote.getText(),
                String.valueOf(idVariedadLote), txtRendimiento.getText(), txtLatitud.getText(), cmbHemLat.getValue(),
                txtLongitud.getText(), cmbHemLon.getValue(), String.valueOf(sistemaCapturado()));
    }

    private boolean loteSucio() {
        return editandoLote.get() && !huellaLote().equals(huellaLote);
    }

    private void cargarLotes(Predio p, Runnable despues) {
        ejecutar(() -> repo.lotes(p.id()), l -> {
            regresar(() -> tablaLotes.setDatos(l));
            if (despues != null) {
                despues.run();
            }
        }, "leer los lotes");
    }

    private void cerrarLote() {
        regresar(() -> {
            tablaLotes.getSelectionModel().clearSelection();
            if (predioActual.get() == null) {
                tablaLotes.setDatos(List.of());
            }
        });
        loteActual.set(null);
        editandoLote.set(false);
        limpiarLote();
        cerrarMelga();
        tabMelgas.setDisable(true);
        tabMelgas.setText("Melgas");
        tablaMelgas.setDatos(List.of());
    }

    private void limpiarLote() {
        regresar(() -> {
            txtNombreLote.clear();
            cmbCiclo.setValue(null);
            cmbCultivo.setValue(null);
            txtSupLote.clear();
            txtPrograma.clear();
            idProgNut = 0;
            cmbProtocolo.getItems().setAll(SIN_PROTOCOLO);
            cmbProtocolo.setValue(SIN_PROTOCOLO);
            cmbEstacion.setValue(cmbEstacion.getItems().isEmpty() ? null : cmbEstacion.getItems().get(0));
            cmbFertilidad.setValue(FERTILIDAD.get(0));
            dpObjetivo.setValue(null);
            txtCicloObjetivo.clear();
            dpSiembraLote.setValue(null);
            txtDensidadLote.clear();
            txtVariedadLote.clear();
            idVariedadLote = 0;
            txtRendimiento.clear();
            mostrarCoordenadas(null, null);
            mostrarSistema(SistemaCultivo.vacio());
            lblEstadoLote.setText("");
            btnEstadoLote.setText("Cerrar lote");
            lblResumenLote.setText("");
            imgCroquis.setImage(null);
            lblCroquis.setText("");
            granos.set(false);
        });
        rotularObjetivo(false);
    }

    private void nuevoLote() {
        regresar(() -> tablaLotes.getSelectionModel().clearSelection());
        loteActual.set(null);
        cerrarMelga();
        tabMelgas.setDisable(true);
        tabMelgas.setText("Melgas");
        tablaMelgas.setDatos(List.of());
        limpiarLote();
        editandoLote.set(true);
        huellaLote = huellaLote();
        txtNombreLote.requestFocus();
    }

    private CultivoLote cultivo(int id) {
        return cultivos.stream().filter(c -> c.id() == id).findFirst().orElse(null);
    }

    private void abrirLote(Lote l) {
        loteActual.set(l);
        CultivoLote c = cultivo(l.idCultivo());
        regresar(() -> {
            txtNombreLote.setText(l.nombre());
            cmbCiclo.setValue(cmbCiclo.getItems().stream().filter(o -> Objects.equals(o.id(), l.idCiclo())).findFirst()
                    .orElse(null));
            cmbCultivo.setValue(c);
            txtSupLote.setText(campoSup.format(l.superficie()));
            txtPrograma.setText(l.programa());
            idProgNut = l.idProgNut();
            cmbEstacion.setValue(cmbEstacion.getItems().stream().filter(o -> Objects.equals(o.id(), l.idEstacion()))
                    .findFirst().orElse(cmbEstacion.getItems().isEmpty() ? null : cmbEstacion.getItems().get(0)));
            cmbFertilidad.setValue(l.fertilidadSuelo() == null || l.fertilidadSuelo().isBlank() ? FERTILIDAD.get(0)
                    : l.fertilidadSuelo());
            txtRendimiento.setText(l.rendimientoObjetivo() == null ? ""
                    : String.valueOf(Math.round(l.rendimientoObjetivo())));
            mostrarCoordenadas(l.latitud(), l.longitud());
            mostrarEstado(l.activo());
            granos.set(c != null && !c.seSubdivideEnMelgas());
            dpSiembraLote.setValue(null);
            txtDensidadLote.clear();
            txtVariedadLote.clear();
            idVariedadLote = 0;
        });
        rotularObjetivo(c != null && c.usaInduccionFloral());
        editandoLote.set(true);
        tabMelgas.setDisable(c == null || !c.seSubdivideEnMelgas());
        tabMelgas.setText(c != null && !c.seSubdivideEnMelgas() ? "Melgas (no aplica: el lote es la unidad)"
                : "Melgas · " + l.nombre());
        cerrarMelga();
        int ddtifCache;
        try {
            ddtifCache = servicio.ddtif();
        } catch (SQLException e) {
            ddtifCache = 170;
        }
        final int ddtif = ddtifCache;
        ejecutar(() -> new Object[]{repo.protocolos(l.idCultivo()), repo.sistemaCultivo(l.id()), repo.melgas(l.id()),
            c != null && !c.seSubdivideEnMelgas() ? repo.melgaImplicita(l.id()) : null,
            servicio.resumen(l, c, repo.melgas(l.id())), repo.lotesParaOrigen(opciones.idEmpresa())}, r -> {
                @SuppressWarnings("unchecked")
                List<Opcion> prot = (List<Opcion>) r[0];
                @SuppressWarnings("unchecked")
                List<Melga> melgas = (List<Melga>) r[2];
                @SuppressWarnings("unchecked")
                List<Opcion> origenes = (List<Opcion>) r[5];
                regresar(() -> {
                    llenarProtocolos(prot, l.idProtocolo());
                    mostrarSistema((SistemaCultivo) r[1]);
                    ReglasLotes.ObjetivoCaptura o = ReglasLotes.objetivoParaCaptura(c != null
                            && c.usaInduccionFloral(), l, ddtif);
                    dpObjetivo.setValue(o.fecha());
                    txtCicloObjetivo.setText(o.cicloDias() == null ? "" : String.valueOf(o.cicloDias()));
                    MelgaImplicita im = (MelgaImplicita) r[3];
                    if (im != null) {
                        dpSiembraLote.setValue(im.fechaSiembra());
                        txtDensidadLote.setText(String.valueOf(Math.round(im.densidad())));
                        idVariedadLote = im.idVariedad();
                        txtVariedadLote.setText(im.variedad() == null ? "" : im.variedad());
                    }
                    tablaMelgas.setDatos(melgas);
                    llenarOrigenes(origenes);
                });
                mostrarResumen((ReglasLotes.ResumenLote) r[4]);
                huellaLote = huellaLote();
                if (chkAutoCroquis.isSelected()) {
                    vistaCroquis(l.id());
                } else {
                    lblCroquis.setText("Carga automática desactivada");
                }
                seguirPendienteMelga();
            }, "leer el lote");
    }

    private void mostrarResumen(ReglasLotes.ResumenLote r) {
        lblResumenLote.setText("No. de plantas: " + entero.format(r.noPlantas()) + "   ·   Superficie de melgas: "
                + dos.format(r.superficie()) + " ha   ·   Densidad promedio: " + entero.format(r.densidad())
                + " pl/ha" + (r.delPrograma() ? " (del programa)" : ""));
    }

    private void mostrarEstado(boolean activo) {
        lblEstadoLote.setText(activo ? "ACTIVO" : "CERRADO");
        lblEstadoLote.getStyleClass().removeAll("revision-ok", "revision-error", "text-bold");
        lblEstadoLote.getStyleClass().addAll(activo ? "revision-ok" : "revision-error", "text-bold");
        btnEstadoLote.setText(activo ? "Cerrar lote" : "Reactivar lote");
    }

    private void llenarProtocolos(List<Opcion> prot, Integer elegido) {
        List<Opcion> l = new ArrayList<>();
        l.add(SIN_PROTOCOLO);
        l.addAll(prot);
        cmbProtocolo.getItems().setAll(l);
        cmbProtocolo.setValue(l.stream().filter(o -> o.id() != null && Objects.equals(o.id(), elegido)).findFirst()
                .orElse(SIN_PROTOCOLO));
    }

    /** Lote nuevo: el cultivo decide la plantilla, si es de granos y cómo se rotula el objetivo. */
    private void alCambiarCultivo(CultivoLote c, boolean recargarProtocolos) {
        granos.set(c != null && !c.seSubdivideEnMelgas());
        rotularObjetivo(c != null && c.usaInduccionFloral());
        if (recargarProtocolos && c != null) {
            ejecutar(() -> repo.protocolos(c.id()), p -> llenarProtocolos(p, null), "leer las plantillas");
        }
    }

    private void rotularObjetivo(boolean induccion) {
        lblObjetivo.setText(induccion ? "Inducción objetivo" : "Cosecha objetivo");
        lblCicloObjetivo.setText(induccion ? "Ciclo a inducción (días)" : "Ciclo objetivo (días)");
        dpObjetivo.setTooltip(new Tooltip(induccion
                ? "Fecha de INDUCCIÓN objetivo. La cosecha objetivo se deriva = inducción + días estimados a cosecha."
                : "Fecha de cosecha planeada del lote (opcional)."));
        txtCicloObjetivo.setTooltip(new Tooltip(induccion ? "Días de siembra a inducción" : "Días de siembra a cosecha"));
    }

    private void mostrarCoordenadas(Double lat, Double lon) {
        txtLatitud.setText(lat == null ? "" : Georreferencia.aDMS(lat));
        cmbHemLat.setValue(lat == null ? "N" : Georreferencia.hemisferioLat(lat));
        txtLongitud.setText(lon == null ? "" : Georreferencia.aDMS(lon));
        cmbHemLon.setValue(lon == null ? "W" : Georreferencia.hemisferioLon(lon));
    }

    private static void normalizar(TextField campo, ComboBox<String> hem, boolean lat) {
        String t = campo.getText().trim();
        Double d = Georreferencia.parse(t);
        if (d == null) {
            return;
        }
        String h = Georreferencia.hemisferioDelTexto(t, lat);
        if (h != null) {
            hem.setValue(h);
        }
        campo.setText(Georreferencia.aDMS(d));
    }

    private void mostrarSistema(SistemaCultivo s) {
        cmbRiego.setValue(texto(RIEGO_COD, RIEGO_TXT, s.sistemaRiego()));
        cmbFertirriego.setValue(siNo(s.fertirriego()));
        cmbEncamado.setValue(siNo(s.encamado()));
        txtHileras.setText(numero(s.hilerasPorCama()));
        txtAnchoCama.setText(numero(s.anchoCamaCm()));
        txtDistCamas.setText(numero(s.distEntreCamasCm()));
        txtDistHileras.setText(numero(s.distEntreHilerasCm()));
        txtDistPlantas.setText(numero(s.distEntrePlantasCm()));
        cmbSiembra.setValue(texto(SIEMBRA_COD, SIEMBRA_TXT, s.sistemaSiembra()));
        txtOrientacion.setText(s.orientacion() == null ? "" : s.orientacion());
        cmbAcolchado.setValue(siNo(s.acolchadoPlastico()));
        cmbColor.setValue(texto(COLOR_COD, COLOR_TXT, s.colorAcolchado()));
        cmbCobertura.setValue(siNo(s.coberturaPlastica()));
        cmbMallasombra.setValue(siNo(s.mallasombra()));
    }

    private SistemaCultivo sistemaCapturado() {
        Integer encamado = siNo(cmbEncamado.getValue());
        return new SistemaCultivo(codigo(RIEGO_COD, RIEGO_TXT, cmbRiego.getValue()), siNo(cmbFertirriego.getValue()),
                encamado, entero(txtHileras), entero(txtAnchoCama),
                encamado != null && encamado == 1 ? entero(txtDistCamas) : null, entero(txtDistHileras),
                entero(txtDistPlantas), codigo(SIEMBRA_COD, SIEMBRA_TXT, cmbSiembra.getValue()),
                txtOrientacion.getText().isBlank() ? null : txtOrientacion.getText().trim(),
                siNo(cmbAcolchado.getValue()), codigo(COLOR_COD, COLOR_TXT, cmbColor.getValue()),
                siNo(cmbCobertura.getValue()), siNo(cmbMallasombra.getValue()));
    }

    private static String texto(List<String> cod, List<String> txt, String c) {
        int i = c == null ? -1 : cod.indexOf(c);
        return i < 0 ? NO_ESPECIFICADO : txt.get(i);
    }

    private static String codigo(List<String> cod, List<String> txt, String t) {
        int i = t == null ? -1 : txt.indexOf(t);
        return i < 0 ? null : cod.get(i);
    }

    private static String siNo(Integer v) {
        return v == null ? NO_ESPECIFICADO : v == 1 ? "Sí" : "No";
    }

    private static Integer siNo(String t) {
        return "Sí".equals(t) ? Integer.valueOf(1) : "No".equals(t) ? Integer.valueOf(0) : null;
    }

    private static String numero(Integer v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static Integer entero(TextField t) {
        try {
            return t.getText().isBlank() ? null : Integer.valueOf(t.getText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static double decimal(TextField t) {
        var d = FormatosFX.leerDecimal(t.getText().trim());
        return d == null ? 0 : d.doubleValue();
    }

    private void recargarCiclos() {
        ejecutar(repo::ciclos, l -> {
            Opcion antes = cmbCiclo.getValue();
            regresar(() -> {
                cmbCiclo.getItems().setAll(l);
                cmbCiclo.setValue(antes == null ? null : l.stream().filter(o -> Objects.equals(o.id(), antes.id()))
                        .findFirst().orElse(null));
            });
        }, "leer los ciclos");
    }

    private void elegirPrograma() {
        anfitrion(w -> opciones.anfitrion().elegirPrograma(w).ifPresent(p -> Platform.runLater(() -> {
            idProgNut = p.id();
            txtPrograma.setText(p.nombre());
            // Programa generado desde una plantilla: se sugiere como plantilla del lote si aún no hay una.
            if (cmbProtocolo.getValue() == null || cmbProtocolo.getValue().id() == null) {
                ejecutar(() -> repo.protocoloBaseDePrograma(p.id()), base -> {
                    if (base > 0) {
                        cmbProtocolo.getItems().stream().filter(o -> Objects.equals(o.id(), base)).findFirst()
                                .ifPresent(cmbProtocolo::setValue);
                    }
                }, "leer la plantilla del programa");
            }
        })));
    }

    private CapturaLote loteCapturado() {
        Lote l = loteActual.get();
        Predio p = predioActual.get();
        Opcion ciclo = cmbCiclo.getValue();
        Double lat = Georreferencia.leer(txtLatitud.getText(), cmbHemLat.getValue(), true);
        Double lon = Georreferencia.leer(txtLongitud.getText(), cmbHemLon.getValue(), false);
        Integer dens = entero(txtDensidadLote);
        var rend = FormatosFX.leerDecimal(txtRendimiento.getText().trim());
        String fert = cmbFertilidad.getValue();
        return new CapturaLote(l == null ? 0 : l.id(), p.id(), idProgNut, txtPrograma.getText(),
                ciclo == null || ciclo.id() == null ? 0 : ciclo.id(), ciclo == null ? null : ciclo.nombre(),
                txtNombreLote.getText().trim(), decimal(txtSupLote), cmbCultivo.getValue(),
                cmbEstacion.getValue() == null ? null : cmbEstacion.getValue().id(), dpObjetivo.getValue(),
                ReglasLotes.cicloCapturado(txtCicloObjetivo.getText()),
                fert == null || fert.equals(FERTILIDAD.get(0)) ? null : fert,
                rend == null ? null : rend.doubleValue(), lat, lon,
                cmbProtocolo.getValue() == null ? null : cmbProtocolo.getValue().id(), sistemaCapturado(),
                dpSiembraLote.getValue(), dens == null ? 0 : dens, idVariedadLote);
    }

    private void guardarLote(Runnable siGuardo) {
        CapturaLote c;
        try {
            c = loteCapturado();
        } catch (IllegalArgumentException e) {
            DialogosFX.avisar(raiz, "Georreferencia", e.getMessage());
            return;
        }
        Predio p = predioActual.get();
        ejecutar(() -> servicio.guardarLote(c), id -> {
            huellaLote = huellaLote();
            DialogosFX.notificar(raiz, c.id() == 0 ? "Lote guardado" : "Lote actualizado");
            loteActual.set(null);
            cargarLotes(p, () -> {
                Lote l = tablaLotes.getDatos().stream().filter(x -> x.id() == id).findFirst().orElse(null);
                if (l != null) {
                    seleccionarEn(tablaLotes, l);
                    abrirLote(l);
                }
                if (siGuardo != null) {
                    siGuardo.run();
                }
            });
        }, "guardar el lote");
    }

    private void cambiarEstado() {
        Lote l = loteActual.get();
        String accion = l.activo() ? "Cerrar" : "Reactivar";
        DialogosFX.confirmar(raiz, accion + " lote", "¿" + accion + " el lote «" + l.nombre() + "»?"
                + (l.activo() ? " Se registra hoy como su fecha de cierre." : ""), accion, false,
                () -> ejecutar(() -> servicio.cambiarEstado(l), activo -> {
                    mostrarEstado(activo);
                    Predio p = predioActual.get();
                    cargarLotes(p, () -> tablaLotes.getDatos().stream().filter(x -> x.id() == l.id()).findFirst()
                            .ifPresent(x -> {
                                loteActual.set(x);
                                regresar(() -> seleccionarEn(tablaLotes, x));
                            }));
                }, "cambiar el estado del lote"));
    }

    private void borrarLote() {
        Lote l = loteActual.get();
        DialogosFX.confirmar(raiz, "Eliminar lote", "¿Eliminar el lote «" + l.nombre() + "»? Esta acción no se "
                + "puede deshacer.", "Eliminar", true, () -> ejecutar(() -> servicio.borrarLote(l.id()), r -> {
                    if (r != Borrado.Lote.OK) {
                        DialogosFX.avisar(raiz, "Eliminar lote", r.mensaje());
                        return;
                    }
                    DialogosFX.notificar(raiz, r.mensaje());
                    cerrarLote();
                    cargarLotes(predioActual.get(), null);
                }, "eliminar el lote"));
    }

    private void vistaCroquis(int idLote) {
        imgCroquis.setImage(null);
        lblCroquis.setText("Cargando croquis…");
        TareaFX.ejecutar(() -> {
            Croquis c = repo.croquis(idLote);
            if (c == null) {
                return null;
            }
            try (var doc = org.apache.pdfbox.Loader.loadPDF(c.pdf())) {
                return SwingFXUtils.toFXImage(new org.apache.pdfbox.rendering.PDFRenderer(doc).renderImage(0, 1.0f,
                        org.apache.pdfbox.rendering.ImageType.RGB), null);
            }
        }, img -> {
            Lote l = loteActual.get();
            if (l == null || l.id() != idLote) {
                return;
            }
            imgCroquis.setImage(img);
            lblCroquis.setText(img == null ? "El lote no tiene croquis cargado" : "");
        }, error -> lblCroquis.setText("Error al cargar el croquis"));
    }

    private Lote loteGuardado() {
        return loteActual.get();
    }

    private void pedirRangoAportes() {
        Lote l = loteActual.get();
        DatePicker desde = new DatePicker();
        DatePicker hasta = new DatePicker();
        Label nota = new Label("Rango de fechas opcional. Vacío = el ciclo del lote; el acumulado es solo de ese "
                + "periodo.");
        nota.setWrapText(true);
        nota.getStyleClass().add("text-muted");
        GridPane g = rejilla();
        g.add(nota, 0, 0, 4, 1);
        g.addRow(1, etiqueta("Desde"), desde, etiqueta("Hasta"), hasta);
        var valido = Bindings.createBooleanBinding(() -> desde.getValue() == null || hasta.getValue() == null
                || !desde.getValue().isAfter(hasta.getValue()), desde.valueProperty(), hasta.valueProperty());
        DialogosFX.formulario(raiz, "Aportes semanales — " + l.nombre(), g, "Generar", valido,
                () -> anfitrion(w -> opciones.anfitrion().aportesSemanales(w, l.id(), desde.getValue(),
                        hasta.getValue())), null, 520);
    }

    // =================================================================================== MELGAS

    private final TablaFX<Melga> tablaMelgas = new TablaFX<>();
    private final TextField buscarMelga = new TextField();
    private final Label conteoMelgas = new Label();
    private final Label tituloMelga = new Label();
    private final TextField txtIdent = new TextField();
    private final TextField txtPlantas = new TextField();
    private final TextField txtSupMelga = new TextField();
    private final Label lblDensidadMelga = new Label();
    private final Label lblTipoPlanta = etiqueta("Tipo de planta *");
    private final TextField txtTipoPlanta = new TextField();
    private final Button btnTipoPlanta = new Button("Elegir…");
    private final TextField txtVariedad = new TextField();
    private final Button btnVariedad = new Button("Elegir…");
    private final DatePicker dpSiembra = new DatePicker();
    private final Label lblObjetivoMelga = etiqueta("Cosecha objetivo");
    private final DatePicker dpObjetivoMelga = new DatePicker();
    private final CheckBox chkCosechada = new CheckBox("Cosechada");
    private final CheckBox chkDistribuible = new CheckBox("A distribuir (gastos del lote)");
    private final Label lblOrigen = etiqueta("Origen del hijuelo");
    private final ComboBox<Opcion> cmbOrigen = new ComboBox<>();
    private final TextField txtOrigenOtro = new TextField();
    private final BarraAccionesFX barraMelga = new BarraAccionesFX();
    private final ObjectProperty<Melga> melgaActual = new SimpleObjectProperty<>();
    private final BooleanProperty editandoMelga = new SimpleBooleanProperty();
    private final BooleanProperty requiereTipo = new SimpleBooleanProperty(true);
    private int idTipoPlanta;
    private int idVariedad;
    private String huellaMelga = "";

    private Node fichaMelgas() {
        tablaMelgas.columnaId("ID", Melga::id);
        tablaMelgas.columnaTexto("Melga", Melga::identificacion).setPrefWidth(110);
        tablaMelgas.columnaDecimal("Sup. (ha)", Melga::superficie, 2).setPrefWidth(75);
        tablaMelgas.columnaEntero("Plantas", Melga::noPlantas).setPrefWidth(80);
        tablaMelgas.columnaTexto("Siembra", m -> m.fechaSiembra() == null ? "" : FECHA.format(m.fechaSiembra()))
                .setPrefWidth(85);
        tablaMelgas.columnaTexto("Variedad", Melga::variedad).setPrefWidth(100);
        tablaMelgas.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaMelgas.setFilaAtenuada(Melga::cosechada);
        tablaMelgas.filtrarCon(buscarMelga.textProperty(), m -> m.id() + " " + m.identificacion() + " " + m.variedad() + " "
                + m.tipoPlanta());
        tablaMelgas.setMensajeVacio("El lote no tiene melgas");
        conteoMelgas.textProperty().bind(Bindings.createStringBinding(() -> conteo(tablaMelgas.filasVisibles().get(),
                "melga", "melgas"), tablaMelgas.filasVisibles()));
        tablaMelgas.seleccionado().addListener((o, a, m) -> {
            if (regresando || m == null || m.equals(melgaActual.get())) {
                return;
            }
            siSinCambios(() -> abrirMelga(m), () -> regresar(() -> seleccionarEn(tablaMelgas, melgaActual.get())));
        });

        FormatosFX.aplicar(txtIdent, FormatosFX.texto(13, true));
        FormatosFX.aplicar(txtPlantas, FormatosFX.entero(9));
        FormatosFX.aplicar(txtSupMelga, FormatosFX.decimal(4, false));
        FormatosFX.aplicar(txtOrigenOtro, FormatosFX.texto(100, false));
        convertidor(cmbOrigen, Opcion::nombre);
        dpSiembra.setMaxWidth(Double.MAX_VALUE);
        dpObjetivoMelga.setMaxWidth(Double.MAX_VALUE);
        lblDensidadMelga.getStyleClass().add("text-muted");
        txtPlantas.textProperty().addListener((o, a, b) -> densidadMelga());
        txtSupMelga.textProperty().addListener((o, a, b) -> densidadMelga());
        btnTipoPlanta.setOnAction(e -> elegirTipoPlanta());
        btnVariedad.setOnAction(e -> elegirVariedad(idVariedad, (id, n) -> {
            idVariedad = id;
            txtVariedad.setText(n);
        }));
        txtOrigenOtro.setPromptText("Origen externo (vivero, productor…)");
        txtOrigenOtro.disableProperty().bind(editandoMelga.not().or(ocupado).or(cmbOrigen.valueProperty()
                .isNotEqualTo(ORIGEN_OTRO)));
        cmbOrigen.valueProperty().addListener((o, a, v) -> {
            if (v != ORIGEN_OTRO && !regresando) {
                txtOrigenOtro.clear();
            }
        });

        GridPane g = rejilla();
        g.addRow(0, etiqueta("Identificación *"), txtIdent, etiqueta("Fecha de siembra *"), dpSiembra);
        g.addRow(1, etiqueta("No. de plantas *"), txtPlantas, etiqueta("Superficie (ha) *"), txtSupMelga);
        g.addRow(2, etiqueta("Densidad"), lblDensidadMelga, lblObjetivoMelga, dpObjetivoMelga);
        HBox tipo = conBoton(txtTipoPlanta, btnTipoPlanta);
        g.addRow(3, lblTipoPlanta, tipo, etiqueta("Variedad *"), conBoton(txtVariedad, btnVariedad));
        tipo.visibleProperty().bind(requiereTipo);
        lblTipoPlanta.visibleProperty().bind(requiereTipo);
        g.addRow(4, lblOrigen, cmbOrigen, etiqueta("Otro"), txtOrigenOtro);
        g.add(new HBox(18, chkCosechada, chkDistribuible), 1, 5, 3, 1);
        g.setPadding(new Insets(4, 8, 4, 0));
        for (Node n : List.of(txtIdent, txtPlantas, txtSupMelga, btnTipoPlanta, btnVariedad, dpSiembra,
                dpObjetivoMelga, chkCosechada, chkDistribuible, cmbOrigen)) {
            n.disableProperty().bind(editandoMelga.not().or(ocupado));
        }
        tituloMelga.textProperty().bind(Bindings.createStringBinding(() -> !editandoMelga.get()
                ? "Elija una melga o «Nueva melga»" : melgaActual.get() == null ? "Melga nueva (sin guardar)"
                : "Melga " + melgaActual.get().identificacion(), editandoMelga, melgaActual));

        barraMelga.getNuevo().setText("Nueva melga");
        barraMelga.getBorrar().setText("Eliminar melga");
        barraMelga.nuevoHabilitadoProperty().bind(loteActual.isNotNull().and(ocupado.not()));
        barraMelga.borrarHabilitadoProperty().bind(melgaActual.isNotNull().and(ocupado.not()));
        barraMelga.guardarHabilitadoProperty().bind(editandoMelga.and(ocupado.not()));
        barraMelga.setOnNuevo(() -> siSinCambios(this::nuevaMelga, null));
        barraMelga.setOnGuardar(() -> guardarMelga(null));
        barraMelga.setOnBorrar(this::borrarMelga);
        return ficha("melgas", tablaMelgas, buscarMelga, conteoMelgas, tituloMelga, g, barraMelga);
    }

    private void densidadMelga() {
        Integer pl = entero(txtPlantas);
        double sup = decimal(txtSupMelga);
        lblDensidadMelga.setText(pl == null || sup <= 0 ? "—"
                : entero.format(ReglasLotes.densidad(pl, sup)) + " pl/ha");
    }

    private void llenarOrigenes(List<Opcion> lotes) {
        List<Opcion> l = new ArrayList<>();
        l.add(SIN_ORIGEN);
        l.addAll(lotes);
        l.add(ORIGEN_OTRO);
        cmbOrigen.getItems().setAll(l);
        cmbOrigen.setValue(SIN_ORIGEN);
    }

    private String huellaMelga() {
        return String.join("|", txtIdent.getText(), txtPlantas.getText(), txtSupMelga.getText(),
                String.valueOf(idTipoPlanta), String.valueOf(idVariedad), String.valueOf(dpSiembra.getValue()),
                String.valueOf(dpObjetivoMelga.getValue()), String.valueOf(chkCosechada.isSelected()),
                String.valueOf(chkDistribuible.isSelected()), String.valueOf(cmbOrigen.getValue()),
                txtOrigenOtro.getText());
    }

    private boolean melgaSucia() {
        return editandoMelga.get() && !huellaMelga().equals(huellaMelga);
    }

    private void cerrarMelga() {
        regresar(() -> tablaMelgas.getSelectionModel().clearSelection());
        melgaActual.set(null);
        editandoMelga.set(false);
        limpiarMelga();
    }

    private void limpiarMelga() {
        CultivoLote c = loteActual.get() == null ? null : cultivo(loteActual.get().idCultivo());
        boolean req = c == null || c.requiereTipoPlanta();
        requiereTipo.set(req);
        lblOrigen.setText(req ? "Origen del hijuelo" : "Origen del material de siembra");
        boolean ind = c != null && c.usaInduccionFloral();
        lblObjetivoMelga.setText(ind ? "Inducción objetivo" : "Cosecha objetivo");
        regresar(() -> {
            txtIdent.clear();
            txtPlantas.clear();
            txtSupMelga.clear();
            txtTipoPlanta.clear();
            txtVariedad.clear();
            idTipoPlanta = 0;
            idVariedad = 0;
            dpSiembra.setValue(null);
            dpObjetivoMelga.setValue(null);
            chkCosechada.setSelected(false);
            chkDistribuible.setSelected(false);
            cmbOrigen.setValue(cmbOrigen.getItems().isEmpty() ? null : cmbOrigen.getItems().get(0));
            txtOrigenOtro.clear();
        });
        densidadMelga();
    }

    private void nuevaMelga() {
        regresar(() -> tablaMelgas.getSelectionModel().clearSelection());
        melgaActual.set(null);
        limpiarMelga();
        dpSiembra.setValue(LocalDate.now());
        editandoMelga.set(true);
        huellaMelga = huellaMelga();
        txtIdent.requestFocus();
    }

    private void abrirMelga(Melga m) {
        melgaActual.set(m);
        limpiarMelga();
        CultivoLote c = cultivo(loteActual.get().idCultivo());
        int ddtif;
        try {
            ddtif = servicio.ddtif();
        } catch (SQLException e) {
            ddtif = 170;
        }
        int dd = ddtif;
        regresar(() -> {
            txtIdent.setText(m.identificacion());
            txtPlantas.setText(String.valueOf(m.noPlantas()));
            txtSupMelga.setText(campoSup.format(m.superficie()));
            idTipoPlanta = m.idTipoPlanta();
            txtTipoPlanta.setText(m.tipoPlanta());
            idVariedad = m.idVariedad();
            txtVariedad.setText(m.variedad());
            dpSiembra.setValue(m.fechaSiembra());
            dpObjetivoMelga.setValue(ReglasLotes.objetivoMelgaParaCaptura(c != null && c.usaInduccionFloral(), m, dd));
            chkCosechada.setSelected(m.cosechada());
            chkDistribuible.setSelected(m.distribuible());
            if (m.origenIdLote() != null) {
                cmbOrigen.setValue(cmbOrigen.getItems().stream().filter(o -> o.id() != null && o.id() > 0
                        && o.nombre().equalsIgnoreCase(String.valueOf(m.origenNombre()))).findFirst()
                        .orElse(SIN_ORIGEN));
            } else if (m.origenExterno() != null && !m.origenExterno().isBlank()) {
                cmbOrigen.setValue(ORIGEN_OTRO);
                txtOrigenOtro.setText(m.origenExterno());
            }
        });
        densidadMelga();
        editandoMelga.set(true);
        huellaMelga = huellaMelga();
    }

    private void elegirTipoPlanta() {
        CultivoLote c = cultivo(loteActual.get().idCultivo());
        int actual = idTipoPlanta;
        enSwing(w -> {
            var r = mx.sicra.fx.tiposplanta.SelectorTipoPlantaFX.seleccionar(w, TemaFX.tema(),
                    c == null ? 0 : c.id(), c == null ? "" : c.nombre(), actual);
            Platform.runLater(() -> r.ifPresent(t -> {
                idTipoPlanta = t.id();
                txtTipoPlanta.setText(t.nombre());
            }));
        });
    }

    private void elegirVariedad(int actual, java.util.function.BiConsumer<Integer, String> alElegir) {
        CultivoLote c = loteActual.get() != null ? cultivo(loteActual.get().idCultivo()) : cmbCultivo.getValue();
        if (c == null) {
            DialogosFX.avisar(raiz, "Variedad", "Seleccione primero el cultivo del lote.");
            return;
        }
        enSwing(w -> {
            var r = mx.sicra.fx.variedades.SelectorVariedadFX.seleccionar(w, TemaFX.tema(), c.id(), c.nombre(),
                    actual);
            Platform.runLater(() -> r.ifPresent(v -> alElegir.accept(v.id(), v.nombre())));
        });
    }

    private void guardarMelga(Runnable siGuardo) {
        Melga m = melgaActual.get();
        Lote l = loteActual.get();
        CultivoLote c = cultivo(l.idCultivo());
        Opcion origen = cmbOrigen.getValue();
        Integer pl = entero(txtPlantas);
        CapturaMelga cap = new CapturaMelga(m == null ? 0 : m.id(), l.id(), txtIdent.getText().trim(), idTipoPlanta,
                txtTipoPlanta.getText(), idVariedad, txtVariedad.getText(), decimal(txtSupMelga), pl == null ? 0 : pl,
                dpSiembra.getValue(), chkCosechada.isSelected(), chkDistribuible.isSelected(),
                dpObjetivoMelga.getValue(), origen == null || origen == ORIGEN_OTRO ? null : origen.id(),
                origen == ORIGEN_OTRO, txtOrigenOtro.getText(), c == null || c.requiereTipoPlanta(),
                c != null && c.usaInduccionFloral());
        ejecutar(() -> {
            int id = servicio.guardarMelga(cap);
            List<Melga> melgas = repo.melgas(l.id());
            return new Object[]{id, melgas, servicio.resumen(l, c, melgas)};
        }, r -> {
            int id = (int) r[0];
            @SuppressWarnings("unchecked")
            List<Melga> melgas = (List<Melga>) r[1];
            huellaMelga = huellaMelga();
            DialogosFX.notificar(raiz, cap.id() == 0 ? "Melga guardada" : "Melga actualizada");
            melgaActual.set(null);
            regresar(() -> tablaMelgas.setDatos(melgas));
            mostrarResumen((ReglasLotes.ResumenLote) r[2]);
            melgas.stream().filter(x -> x.id() == id).findFirst().ifPresent(x -> {
                regresar(() -> seleccionarEn(tablaMelgas, x));
                abrirMelga(x);
            });
            if (siGuardo != null) {
                siGuardo.run();
            }
        }, "guardar la melga");
    }

    private void borrarMelga() {
        Melga m = melgaActual.get();
        Lote l = loteActual.get();
        DialogosFX.confirmar(raiz, "Eliminar melga", "¿Eliminar la melga «" + m.identificacion() + "»?", "Eliminar",
                true, () -> ejecutar(() -> {
                    Borrado.Melga r = servicio.borrarMelga(m.id());
                    List<Melga> melgas = repo.melgas(l.id());
                    return new Object[]{r, melgas, servicio.resumen(l, cultivo(l.idCultivo()), melgas)};
                }, r -> {
                    Borrado.Melga b = (Borrado.Melga) r[0];
                    if (b != Borrado.Melga.OK) {
                        DialogosFX.avisar(raiz, "Eliminar melga", b.mensaje());
                        return;
                    }
                    DialogosFX.notificar(raiz, b.mensaje());
                    cerrarMelga();
                    @SuppressWarnings("unchecked")
                    List<Melga> melgas = (List<Melga>) r[1];
                    regresar(() -> tablaMelgas.setDatos(melgas));
                    mostrarResumen((ReglasLotes.ResumenLote) r[2]);
                }, "eliminar la melga"));
    }

    // =================================================================================== arranque y navegación

    void iniciar(LotesFX.Destino destino) {
        pendiente = destino;
        ejecutar(() -> new Object[]{repo.cultivos(), repo.ciclos(), repo.estaciones(),
            repo.predios(opciones.idEmpresa()), servicio.ddtif()}, r -> {
                @SuppressWarnings("unchecked")
                List<CultivoLote> cs = (List<CultivoLote>) r[0];
                @SuppressWarnings("unchecked")
                List<Opcion> ciclos = (List<Opcion>) r[1];
                @SuppressWarnings("unchecked")
                List<Opcion> est = (List<Opcion>) r[2];
                @SuppressWarnings("unchecked")
                List<Predio> predios = (List<Predio>) r[3];
                cultivos = cs;
                regresar(() -> {
                    cmbCultivo.getItems().setAll(cs);
                    cmbCiclo.getItems().setAll(ciclos);
                    cmbEstacion.getItems().setAll(est);
                    tablaPredios.setDatos(predios);
                });
                limpiarLote();
                seguirPendiente();
            }, "abrir Predios, lotes y melgas");
    }

    /** «Ir a corregir»: predio, lote y melga. */
    void irA(LotesFX.Destino d) {
        siSinCambios(() -> {
            pendiente = d;
            seguirPendiente();
        }, null);
    }

    private void seguirPendiente() {
        LotesFX.Destino d = pendiente;
        if (d == null || d.idPredio() <= 0) {
            pendiente = null;
            return;
        }
        Predio p = tablaPredios.getDatos().stream().filter(x -> x.id() == d.idPredio()).findFirst().orElse(null);
        if (p == null) {
            pendiente = null;
            DialogosFX.notificar(raiz, "El predio ya no está disponible");
            return;
        }
        regresar(() -> seleccionarEn(tablaPredios, p));
        predioActual.set(null);
        abrirPredioY(p, () -> {
            if (d.idLote() <= 0) {
                pendiente = null;
                return;
            }
            Lote l = tablaLotes.getDatos().stream().filter(x -> x.id() == d.idLote()).findFirst().orElse(null);
            if (l == null) {
                pendiente = null;
                DialogosFX.notificar(raiz, "El lote ya no está disponible");
                return;
            }
            regresar(() -> seleccionarEn(tablaLotes, l));
            fichas.getSelectionModel().select(tabLotes);
            abrirLote(l);   // al terminar sigue con la melga (seguirPendienteMelga)
        });
    }

    private void abrirPredioY(Predio p, Runnable despues) {
        predioActual.set(p);
        idMunicipio = p.idMunicipio();
        txtNombrePredio.setText(p.nombre());
        txtMunicipio.setText(p.municipio() == null ? "" : p.municipio());
        txtSupPredio.setText(campoSup.format(p.superficie()));
        txtPropietario.setText(p.propietario());
        cmbTenencia.setValue(Predio.TENENCIAS.contains(p.tenencia()) ? p.tenencia() : null);
        editandoPredio.set(true);
        huellaPredio = huellaPredio();
        leerVencimiento(p);
        cerrarLote();
        tabLotes.setDisable(false);
        tabLotes.setText("Lotes · " + p.nombre());
        cargarLotes(p, despues);
    }

    private void seguirPendienteMelga() {
        LotesFX.Destino d = pendiente;
        if (d == null) {
            return;
        }
        pendiente = null;
        if (d.idMelga() <= 0 || tabMelgas.isDisable()) {
            return;
        }
        tablaMelgas.getDatos().stream().filter(x -> x.id() == d.idMelga()).findFirst().ifPresent(m -> {
            regresar(() -> seleccionarEn(tablaMelgas, m));
            fichas.getSelectionModel().select(tabMelgas);
            abrirMelga(m);
        });
    }

    // =================================================================================== cambios sin guardar

    void antesDeCerrar(Runnable cerrar) {
        siSinCambios(cerrar, null);
    }

    /**
     * Si alguna ficha tiene cambios sin guardar pregunta Guardar / Descartar (la de más adentro primero). Guardar
     * graba y, si se pudo, sigue; Descartar sigue sin guardar; Esc se queda y ejecuta {@code cancelar}.
     */
    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        Runnable quedarse = cancelar == null ? () -> { } : cancelar;
        String que;
        Consumer<Runnable> guardar;
        Runnable descartar;
        if (melgaSucia()) {
            que = "La melga en edición";
            guardar = this::guardarMelga;
            descartar = () -> huellaMelga = huellaMelga();
        } else if (loteSucio()) {
            que = "El lote en edición";
            guardar = this::guardarLote;
            descartar = () -> huellaLote = huellaLote();
        } else if (predioSucio()) {
            que = "El predio en edición";
            guardar = this::guardarPredio;
            descartar = () -> huellaPredio = huellaPredio();
        } else {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", que + " tiene cambios sin guardar. «Guardar» los graba y "
                + "continúa; «Descartar» continúa sin guardarlos. Esc regresa a la edición.", "Guardar",
                () -> guardar.accept(() -> siSinCambios(seguir, cancelar)), "Descartar", true, () -> {
                    descartar.run();
                    siSinCambios(seguir, cancelar);
                }, quedarse);
    }

    // =================================================================================== auxiliares

    private static String conteo(int n, String uno, String varios) {
        return n + " " + (n == 1 ? uno : varios);
    }

    private <T> void seleccionarEn(TablaFX<T> tabla, T valor) {
        if (valor == null) {
            tabla.getSelectionModel().clearSelection();
        } else {
            tabla.seleccionar(x -> x.equals(valor));
        }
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

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    private void anfitrion(Consumer<java.awt.Window> accion) {
        if (opciones.anfitrion() == null) {
            DialogosFX.notificar(raiz, "No disponible en esta prueba");
            return;
        }
        enSwing(accion);
    }

    /** Trabajo de base de datos fuera del hilo de la pantalla; las reglas no cumplidas se avisan tal cual. */
    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        ocupado.set(true);
        lblEstado.setText("Trabajando…");
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(false);
            lblEstado.setText("");
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(false);
            lblEstado.setText("");
            if (error instanceof ErrorNegocio e) {
                DialogosFX.avisar(raiz, "No se puede " + accion, e.getMessage());
            } else {
                DialogosFX.fallo(raiz, accion, error);
            }
        });
    }
}
