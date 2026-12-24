package mx.sicra.fx.movil;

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
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.aplicaciones.AplicacionElegible;
import mx.sicra.core.aplicaciones.PedidoAplicacion;
import mx.sicra.core.eventos.EventoEspecial;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.PedidoMelga;
import mx.sicra.core.movil.AplicacionReportada;
import mx.sicra.core.movil.BandejaServicio;
import mx.sicra.core.movil.BandejaServicio.Guardado;
import mx.sicra.core.movil.BandejaServicio.Validacion;
import mx.sicra.core.movil.DetalleReporte;
import mx.sicra.core.movil.EstadoReporte;
import mx.sicra.core.movil.FiltroBandeja;
import mx.sicra.core.movil.InsumoReportado;
import mx.sicra.core.movil.MelgaReportada;
import mx.sicra.core.movil.PersonaReportada;
import mx.sicra.core.movil.ReporteCampo;
import mx.sicra.core.personal.CambioSalario;
import mx.sicra.core.personal.SeleccionPersonal;
import mx.sicra.core.personal.YaAgregados;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.fx.aplicaciones.SelectorAplicacionFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.melgas.SelectorMelgaFX;
import mx.sicra.fx.personal.SelectorPersonalFX;
import mx.sicra.fx.personal.SelectorSalarioFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Bandeja de actividades reportadas desde SiCRA Móvil: arriba los reportes; abajo el reporte elegido (melgas, personal,
 * insumos y aplicaciones) para revisarlo y corregirlo EN MEMORIA, con un solo «Guardar» (decisión del usuario,
 * 24-dic-2026). «Validar» lo pasa a producción con el núcleo de Aplicación Múltiple: todo se reparte por plantas.
 */
final class BandejaPantalla {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DecimalFormatSymbols MX = DecimalFormatSymbols.getInstance(Locale.forLanguageTag("es-MX"));
    private static final DecimalFormat DINERO = new DecimalFormat("$#,##0.00;-$#,##0.00", MX);
    private static final DecimalFormat DOS = new DecimalFormat("#,##0.00", MX);

    // ------------------------------------------------------------------ renglones editables

    static final class FilaMelga {
        final MelgaReportada base;
        final ObjectProperty<Number> porcentaje;

        FilaMelga(MelgaReportada m) {
            base = m;
            porcentaje = new SimpleObjectProperty<>(m.porcentaje());
        }

        MelgaReportada renglon() {
            int p = porcentaje.get() == null ? 0 : porcentaje.get().intValue();
            return p == base.porcentaje() ? base : base.conPorcentaje(p);
        }
    }

    static final class FilaPersona {
        final PersonaReportada base;
        final ObjectProperty<Number> jornales;

        FilaPersona(PersonaReportada p) {
            base = p;
            jornales = new SimpleObjectProperty<>(p.jornales());
        }

        PersonaReportada renglon() {
            double j = num(jornales.get());
            return j == base.jornales() ? base : base.conJornales(j);
        }
    }

    static final class FilaInsumo {
        final InsumoReportado base;
        final ObjectProperty<Number> cantidad;

        FilaInsumo(InsumoReportado i) {
            base = i;
            cantidad = new SimpleObjectProperty<>(i.cantidad());
        }

        InsumoReportado renglon() {
            double c = num(cantidad.get());
            return c == base.cantidad() ? base : base.conCantidad(c);
        }
    }

    static final class FilaAplicacion {
        final AplicacionReportada base;
        final ObjectProperty<Number> unidades;

        FilaAplicacion(AplicacionReportada a) {
            base = a;
            unidades = new SimpleObjectProperty<>(a.unidades());
        }

        AplicacionReportada renglon() {
            double u = num(unidades.get());
            return u == base.unidades() ? base : base.conUnidades(u);
        }
    }

    private static double num(Number n) {
        return n == null ? 0 : n.doubleValue();
    }

    // ------------------------------------------------------------------ estado

    private final OpcionesBandeja opciones;
    private final BandejaServicio servicio;
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();
    /** Hay un reporte elegido. */
    private final BooleanProperty conReporte = new SimpleBooleanProperty();
    /** El reporte elegido sigue PENDIENTE: se edita, valida o rechaza. */
    private final BooleanProperty editable = new SimpleBooleanProperty();
    /** Lo de la pantalla difiere de lo leído. */
    private final BooleanProperty pendiente = new SimpleBooleanProperty();
    /** El reporte tal como se leyó; null = ninguno. */
    private DetalleReporte original;
    private boolean regresando;

    // ------------------------------------------------------------------ lista
    private final TablaFX<ReporteCampo> lista = new TablaFX<>();
    private final ComboBox<FiltroBandeja> cmbFiltro = new ComboBox<>(FXCollections.observableArrayList(
            FiltroBandeja.values()));
    private final TextField txtBuscar = new TextField();
    private final Label lblConteo = new Label();

    // ------------------------------------------------------------------ detalle
    private final Label lblTitulo = new Label();
    private final Label lblEstado = new Label();
    private final Label lblCambios = new Label();
    private final Label lblUbicacion = new Label();
    private final Label lblObs = new Label();
    private final Label lblMotivo = new Label();
    private final TablaFX<FilaMelga> tMelgas = new TablaFX<>();
    private final TablaFX<FilaPersona> tPersonal = new TablaFX<>();
    private final TablaFX<FilaInsumo> tInsumos = new TablaFX<>();
    private final TablaFX<FilaAplicacion> tAplic = new TablaFX<>();
    private final Label lblResumen = new Label();
    private final ComboBox<EventoEspecial> cmbEvento = new ComboBox<>(FXCollections.observableArrayList(
            EventoEspecial.values()));
    private final TabPane pestanas = new TabPane();

    BandejaPantalla(OpcionesBandeja opciones) {
        this.opciones = opciones;
        this.servicio = new BandejaServicio(ProveedorConexion.POOL, opciones.auditar());
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1360, 880);
        FontIcon icono = new FontIcon("mdi2c-cellphone-check");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Actividades reportadas desde el campo");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Revise y corrija lo que mandan los encargados desde SiCRA Móvil; al validarlo pasa a "
                + "producción repartido por plantas, igual que Aplicación Múltiple.");
        sub.getStyleClass().add("text-muted");
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 8, 0));
        raiz.setTop(cabeza);

        SplitPane split = new SplitPane(panelLista(), panelDetalle());
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.38);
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
    }

    private Node panelLista() {
        lista.columnaId("#", ReporteCampo::id);
        TableColumn<ReporteCampo, String> est = lista.columnaTexto("Estado", r -> r.estado().etiqueta());
        pildora(est);
        est.setMaxWidth(120);
        lista.columnaTexto("Fecha", r -> r.fechaActividad() == null ? "" : DIA.format(r.fechaActividad()))
                .setMaxWidth(100);
        lista.columnaTexto("Reportó", ReporteCampo::reportante).setPrefWidth(150);
        lista.columnaTexto("Ubicación (melga principal)", ReporteCampo::ubicacion).setPrefWidth(380);
        lista.columnaTexto("Actividad", ReporteCampo::actividad).setPrefWidth(230);
        lista.columnaTexto("Boleta", r -> r.boleta() > 0 ? String.valueOf(r.boleta()) : "").setMaxWidth(80);
        lista.columnaTexto("Reportado", r -> r.fechaReporte() == null ? "" : DIA_HORA.format(r.fechaReporte()))
                .setPrefWidth(130);
        lista.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        lista.setMensajeVacio("Sin reportes con este filtro.");
        txtBuscar.setPromptText("Buscar por #, quién reportó, ubicación o actividad");
        txtBuscar.setPrefColumnCount(28);
        lista.filtrarCon(txtBuscar.textProperty(), r -> r.id() + " " + r.reportante() + " " + r.ubicacion() + " "
                + r.actividad() + " " + (r.boleta() > 0 ? r.boleta() : ""));
        lblConteo.getStyleClass().add("text-muted");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> lista.filasVisibles().get() + " de "
                + lista.getDatos().size() + " reporte(s)", lista.filasVisibles(), lista.getDatos()));
        cmbFiltro.setValue(FiltroBandeja.PENDIENTES);
        cmbFiltro.valueProperty().addListener((o, a, b) -> {
            if (!regresando && b != null) {
                siSinCambios(() -> recargarLista(original == null ? 0 : original.reporte().id()),
                        () -> regresar(() -> cmbFiltro.setValue(a)));
            }
        });
        lista.seleccionado().addListener((o, antes, ahora) -> {
            if (regresando || ahora == null) {
                return;
            }
            if (original != null && original.reporte().id() == ahora.id()) {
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
        Button refrescar = new Button("Refrescar", new FontIcon("mdi2r-refresh"));
        refrescar.setOnAction(e -> siSinCambios(() -> recargarLista(original == null ? 0 : original.reporte().id()),
                null));
        refrescar.disableProperty().bind(ocupado);
        Label t = new Label("Reportes");
        t.getStyleClass().add("title-4");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox arriba = new HBox(8, t, hueco, etiqueta("Mostrar"), cmbFiltro, etiqueta("Buscar"), txtBuscar, lblConteo,
                refrescar);
        arriba.setAlignment(Pos.CENTER_LEFT);
        VBox v = new VBox(6, arriba, lista);
        VBox.setVgrow(lista, Priority.ALWAYS);
        v.setPadding(new Insets(0, 0, 8, 0));
        return v;
    }

    private Node panelDetalle() {
        lblTitulo.getStyleClass().add("title-4");
        lblEstado.getStyleClass().add("pildora-mtto");
        lblEstado.setVisible(false);
        lblCambios.getStyleClass().addAll("pildora-mtto", "amarillo");
        lblCambios.setText("Cambios sin guardar");
        lblCambios.visibleProperty().bind(pendiente);
        HBox cab = new HBox(8, lblTitulo, lblEstado, lblCambios);
        cab.setAlignment(Pos.CENTER_LEFT);
        lblUbicacion.getStyleClass().add("text-muted");
        lblObs.setWrapText(true);
        lblMotivo.setWrapText(true);
        lblMotivo.getStyleClass().add("texto-riesgo");

        construirMelgas();
        construirPersonal();
        construirInsumos();
        construirAplicaciones();
        pestanas.getTabs().addAll(
                pestana("Melgas", "mdi2v-view-grid-outline", tMelgas, botones(
                        boton("Agregar melga…", "mdi2p-plus", this::agregarMelga, false),
                        boton("Quitar", "mdi2m-minus", () -> quitar(tMelgas), true))),
                pestana("Personal", "mdi2a-account-group-outline", tPersonal, botones(
                        boton("Agregar personal…", "mdi2p-plus", this::agregarPersonal, false),
                        boton("Quitar", "mdi2m-minus", () -> quitar(tPersonal), true),
                        boton("Salario a seleccionados…", "mdi2c-cash", this::salarioASeleccionados, true),
                        boton("Jornales a seleccionados…", "mdi2c-calendar-check", this::jornalesASeleccionados,
                                true))),
                pestana("Insumos", "mdi2f-flask-outline", tInsumos, botones(
                        boton("Agregar insumos…", "mdi2p-plus", this::agregarInsumos, false),
                        boton("Quitar", "mdi2m-minus", () -> quitar(tInsumos), true))),
                pestana("Aplicaciones", "mdi2s-spray", tAplic, botones(
                        boton("Agregar aplicación…", "mdi2p-plus", this::agregarAplicacion, false),
                        boton("Quitar", "mdi2m-minus", () -> quitar(tAplic), true),
                        botonVerAplicacion())));
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        lblResumen.getStyleClass().add("text-muted");
        lblResumen.setWrapText(true);
        VBox v = new VBox(6, cab, lblUbicacion, lblObs, lblMotivo, pestanas, lblResumen);
        VBox.setVgrow(pestanas, Priority.ALWAYS);
        v.setPadding(new Insets(8, 0, 0, 0));
        v.disableProperty().bind(conReporte.not());
        return v;
    }

    private void construirMelgas() {
        tMelgas.columnaTexto("Melga", f -> f.base.nombre()).setPrefWidth(420);
        tMelgas.columnaDecimal("Superficie (ha)", f -> f.base.superficie(), 2).setPrefWidth(110);
        tMelgas.columnaEntero("Plantas", f -> f.base.plantas()).setPrefWidth(100);
        tMelgas.columnaEditableEntero("% trabajado", f -> f.porcentaje)
                .editableSi(f -> editable.get())
                .validar((f, v) -> v == null || v.intValue() < 1 || v.intValue() > 100 ? "Entre 1 y 100" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(100);
        tMelgas.columnaDecimal("Plantas equivalentes", f -> parte(f).plantasEquivalentes(), 0).setPrefWidth(140);
        tMelgas.columnaDecimal("Parte (%)", f -> parte(f).fraccion() * 100, 2).setPrefWidth(90);
        tMelgas.setMensajeVacio("Sin melgas: use «Agregar melga…»");
    }

    private void construirPersonal() {
        tPersonal.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tPersonal.columnaTexto("Persona", f -> f.base.nombre()).setPrefWidth(300);
        tPersonal.columnaTexto("Salario", f -> f.base.conSalario() ? f.base.salario() : "(sin salario)")
                .setPrefWidth(260);
        tPersonal.columnaDecimal("Tarifa", f -> f.base.tarifa(), 2).setPrefWidth(90);
        tPersonal.columnaEditableDecimal("Jornales", f -> f.jornales, 2)
                .editableSi(f -> editable.get())
                .validar((f, v) -> v == null || v.doubleValue() <= 0 ? "Debe ser mayor a cero" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(90);
        tPersonal.columnaDecimal("Importe", f -> f.base.tarifa() * num(f.jornales.get()), 2).setPrefWidth(100);
        tPersonal.setFilaAtenuada(f -> !f.base.conSalario());
        tPersonal.setMensajeVacio("Sin personal: use «Agregar personal…»");
    }

    private void construirInsumos() {
        tInsumos.columnaTexto("Insumo", f -> f.base.nombre()).setPrefWidth(300);
        tInsumos.columnaTexto("Unidad", f -> f.base.unidad()).setPrefWidth(70);
        tInsumos.columnaDecimal("Precio", f -> f.base.precio(), 2).setPrefWidth(90);
        tInsumos.columnaEditableDecimal("Cantidad total", f -> f.cantidad, 4)
                .editableSi(f -> editable.get())
                .validar((f, v) -> v == null || v.doubleValue() <= 0 ? "Debe ser mayor a cero" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(110);
        tInsumos.columnaDecimal("Importe", f -> f.base.precio() * num(f.cantidad.get()), 2).setPrefWidth(100);
        tInsumos.columnaTexto("Categoría", f -> f.base.categoria()).setPrefWidth(150);
        tInsumos.columnaTexto("Fabricante", f -> f.base.fabricante()).setPrefWidth(150);
        tInsumos.setFilaAtenuada(f -> f.base.idPrecio() <= 0);
        tInsumos.setMensajeVacio("Sin insumos a mano. La cantidad es la TOTAL: se reparte entre las melgas por plantas.");
    }

    private void construirAplicaciones() {
        tAplic.columnaId("ID", f -> f.base.idAplicacion());
        tAplic.columnaTexto("Aplicación del programa", f -> f.base.descripcion()).setPrefWidth(420);
        tAplic.columnaTexto("Fecha programada", f -> f.base.fecha() == null ? "" : DIA.format(f.base.fecha()))
                .setPrefWidth(130);
        tAplic.columnaEditableDecimal("Unidades totales", f -> f.unidades, 4)
                .editableSi(f -> editable.get())
                .validar((f, v) -> v == null || v.doubleValue() <= 0 ? "Debe ser mayor a cero" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(130);
        tAplic.setAlActivar(f -> verAplicacion());
        tAplic.setMensajeVacio("Sin aplicaciones del programa. Doble clic en una para ver su desglose.");
    }

    private Node pie() {
        cmbEvento.setValue(EventoEspecial.NINGUNO);
        cmbEvento.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(EventoEspecial e) {
                return e == null ? "" : e == EventoEspecial.NINGUNO ? "Actividad normal" : e.texto();
            }

            @Override
            public EventoEspecial fromString(String s) {
                return null;
            }
        });
        cmbEvento.setTooltip(new Tooltip("Al validar, la actividad de las melgas se registra como Siembra, Inducción "
                + "floral o Malla sombra (como en Aplicación Múltiple)."));
        cmbEvento.disableProperty().bind(editable.not().or(ocupado));
        Button validar = new Button("Validar → pasar a producción", new FontIcon("mdi2c-check-decagram"));
        validar.getStyleClass().add("accent");
        validar.disableProperty().bind(editable.not().or(ocupado));
        validar.setOnAction(e -> validar());
        Button rechazar = new Button("Rechazar…", new FontIcon("mdi2c-close-octagon-outline"));
        rechazar.getStyleClass().add("danger");
        rechazar.disableProperty().bind(editable.not().or(ocupado));
        rechazar.setOnAction(e -> rechazar());
        BarraAccionesFX barra = new BarraAccionesFX();
        BarraAccionesFX.ocultar(barra.getNuevo());
        barra.getBorrar().setText("Descartar cambios");
        barra.getGuardar().setTooltip(new Tooltip("Graba las correcciones del reporte (Ctrl+S)"));
        barra.borrarHabilitadoProperty().bind(pendiente.and(ocupado.not()));
        barra.guardarHabilitadoProperty().bind(pendiente.and(ocupado.not()));
        barra.setOnBorrar(this::descartar);
        barra.setOnGuardar(() -> guardar(null));
        barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        trabajando.ocupadoProperty().bind(ocupado);
        HBox pie = new HBox(8, etiqueta("Registrar como"), cmbEvento, validar, rechazar, trabajando, hueco, barra);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        return pie;
    }

    // =================================================================================== carga

    void iniciar() {
        limpiar();
        recargarLista(0);
    }

    private void recargarLista(int seleccionarId) {
        FiltroBandeja f = cmbFiltro.getValue() == null ? FiltroBandeja.PENDIENTES : cmbFiltro.getValue();
        ejecutar(() -> servicio.listar(f), l -> {
            regresar(() -> {
                lista.setDatos(l);
                if (seleccionarId > 0 && !lista.seleccionar(x -> x.id() == seleccionarId)) {
                    lista.getSelectionModel().clearSelection();
                }
            });
            if (original != null && l.stream().noneMatch(x -> x.id() == original.reporte().id())) {
                limpiar();
            }
        }, "leer los reportes");
    }

    private void cargar(int idReporte) {
        ejecutar(() -> servicio.detalle(idReporte).orElse(null), d -> {
            if (d == null) {
                DialogosFX.avisar(raiz, "Reporte", "El reporte ya no existe.");
                limpiar();
                recargarLista(0);
                return;
            }
            pintar(d);
        }, "leer el reporte");
    }

    private void pintar(DetalleReporte d) {
        original = d;
        ReporteCampo r = d.reporte();
        conReporte.set(true);
        editable.set(r.pendiente());
        lblTitulo.setText("Reporte #" + r.id() + " · " + r.actividad() + " · "
                + (r.fechaActividad() == null ? "?" : DIA.format(r.fechaActividad())) + " · reportó "
                + r.reportante());
        pildora(lblEstado, r.estado());
        lblUbicacion.setText(r.ubicacion() + (r.boleta() > 0 ? "   ·   Boleta " + r.boleta() : ""));
        lblObs.setText(r.observaciones().isBlank() ? "Sin observaciones del encargado."
                : "Observaciones: " + r.observaciones());
        boolean rech = r.estado() == EstadoReporte.RECHAZADA && !r.motivoRechazo().isBlank();
        lblMotivo.setText(rech ? "Motivo del rechazo: " + r.motivoRechazo() : "");
        lblMotivo.setVisible(rech);
        lblMotivo.setManaged(rech);
        cmbEvento.setValue(r.pendiente() ? EventoEspecial.NINGUNO : EventoEspecial.de(r.statusAplicado()));
        tMelgas.setDatos(d.melgas().stream().map(FilaMelga::new).toList());
        tPersonal.setDatos(d.personas().stream().map(FilaPersona::new).toList());
        tInsumos.setDatos(d.insumos().stream().map(FilaInsumo::new).toList());
        tAplic.setDatos(d.aplicaciones().stream().map(FilaAplicacion::new).toList());
        titulos();
        regresar(() -> {
            lista.getDatos().replaceAll(x -> x.id() == r.id() ? r : x);
            lista.seleccionar(x -> x.id() == r.id());
        });
        revisar();
    }

    private void limpiar() {
        original = null;
        conReporte.set(false);
        editable.set(false);
        lblTitulo.setText("Elija un reporte de la lista");
        lblEstado.setVisible(false);
        lblUbicacion.setText("");
        lblObs.setText("");
        lblMotivo.setVisible(false);
        lblMotivo.setManaged(false);
        tMelgas.setDatos(List.of());
        tPersonal.setDatos(List.of());
        tInsumos.setDatos(List.of());
        tAplic.setDatos(List.of());
        titulos();
        revisar();
    }

    /** El reporte como está en pantalla. */
    private DetalleReporte actual() {
        return original.con(tMelgas.getDatos().stream().map(FilaMelga::renglon).toList(),
                tPersonal.getDatos().stream().map(FilaPersona::renglon).toList(),
                tInsumos.getDatos().stream().map(FilaInsumo::renglon).toList(),
                tAplic.getDatos().stream().map(FilaAplicacion::renglon).toList());
    }

    /** Marca de pendiente, reparto por plantas y resumen de costos. */
    private void revisar() {
        if (original == null) {
            pendiente.set(false);
            lblResumen.setText("");
            return;
        }
        DetalleReporte d = actual();
        pendiente.set(!d.mismoContenido(original));
        tMelgas.refresh();
        double mo = d.personas().stream().mapToDouble(p -> p.tarifa() * p.jornales()).sum();
        double ins = d.insumos().stream().mapToDouble(i -> i.precio() * i.cantidad()).sum();
        long sinSalario = d.personas().stream().filter(p -> !p.conSalario()).count();
        lblResumen.setText(d.melgas().size() + " melga(s) · mano de obra " + DINERO.format(mo) + " · insumos a mano "
                + DINERO.format(ins) + (d.aplicaciones().isEmpty() ? "" : " · " + d.aplicaciones().size()
                + " aplicación(es) del programa") + (sinSalario > 0 ? " · ⚠ " + sinSalario
                + " persona(s) sin salario: asígnelo antes de validar" : "")
                + (original.reporte().pendiente() ? ". Al validar todo se reparte entre las melgas por plantas × % "
                + "trabajado." : original.reporte().estado() == EstadoReporte.VALIDADA ? ". Ya está en producción "
                + "(boleta " + original.reporte().boleta() + "); solo consulta." : ". Rechazado; solo consulta."));
        titulos();
    }

    /** Parte de la melga en el reparto (por plantas × %), con lo que hay en pantalla. */
    private BandejaServicio.Parte parte(FilaMelga f) {
        List<MelgaReportada> ms = tMelgas.getDatos().stream().map(FilaMelga::renglon).toList();
        int i = tMelgas.getDatos().indexOf(f);
        List<BandejaServicio.Parte> partes = BandejaServicio.reparto(ms);
        return i >= 0 && i < partes.size() ? partes.get(i) : new BandejaServicio.Parte(f.base, 0, 0);
    }

    private void titulos() {
        List<Tab> t = pestanas.getTabs();
        if (t.size() == 4) {
            t.get(0).setText("Melgas (" + tMelgas.getDatos().size() + ")");
            t.get(1).setText("Personal (" + tPersonal.getDatos().size() + ")");
            t.get(2).setText("Insumos (" + tInsumos.getDatos().size() + ")");
            t.get(3).setText("Aplicaciones (" + tAplic.getDatos().size() + ")");
        }
    }

    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        revisar();
        if (!pendiente.get()) {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", "El reporte tiene correcciones sin guardar. «Guardar» las "
                + "graba y continúa; «Descartar» continúa sin guardarlas. Esc regresa a la edición.",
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

    private void descartar() {
        if (original != null && pendiente.get()) {
            DialogosFX.confirmar(raiz, "Descartar cambios", "¿Descartar las correcciones sin guardar del reporte #"
                    + original.reporte().id() + "?", "Descartar", true, () -> pintar(original));
        }
    }

    /** Graba las correcciones; {@code despues} solo si quedaron guardadas (o no había cambios). */
    private void guardar(Runnable despues) {
        if (original == null || !tablasListas()) {
            return;
        }
        DetalleReporte antes = original;
        DetalleReporte nuevo = actual();
        try {
            BandejaServicio.validarEdicion(nuevo);
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(raiz, "No se puede guardar", e.getMessage());
            return;
        }
        ejecutar(() -> servicio.guardar(antes, nuevo), g -> {
            if (g instanceof Guardado.Hecho h) {
                pintar(h.detalle());
                DialogosFX.notificar(raiz, "Reporte #" + antes.reporte().id() + " guardado");
                if (despues != null) {
                    despues.run();
                }
            } else if (g instanceof Guardado.SinCambios) {
                revisar();
                if (despues != null) {
                    despues.run();
                }
            } else if (g instanceof Guardado.EnConflicto k) {
                conflicto(k.actual(), antes.reporte().id());
            }
        }, "guardar el reporte");
    }

    private void conflicto(DetalleReporte actual, int id) {
        DialogosFX.avisar(raiz, actual == null ? "Reporte eliminado" : "Cambiado en otro equipo",
                (actual == null ? "El reporte ya no existe" : actual.reporte().pendiente()
                ? "Otra ventana u otro equipo cambió este reporte mientras lo revisaba"
                : "Otra ventana u otro equipo ya lo " + (actual.reporte().estado() == EstadoReporte.VALIDADA
                ? "validó" : "rechazó")) + "; no se grabó nada. Se muestran los datos actuales.");
        if (actual == null) {
            limpiar();
        } else {
            pintar(actual);
        }
        recargarLista(actual == null ? 0 : id);
    }

    private void validar() {
        if (original == null || !original.reporte().pendiente() || !tablasListas()) {
            return;
        }
        if (pendiente.get()) {
            DialogosFX.elegir(raiz, "Cambios sin guardar", "El reporte tiene correcciones sin guardar. Para validarlo "
                    + "primero se graban.", "Guardar y validar", () -> guardar(this::validar), null, null);
            return;
        }
        DetalleReporte d = original;
        EventoEspecial ev = cmbEvento.getValue() == null ? EventoEspecial.NINGUNO : cmbEvento.getValue();
        long sinSalario = d.personas().stream().filter(p -> !p.conSalario()).count();
        if (sinSalario > 0) {
            tabla(1);
            DialogosFX.avisar(raiz, "Personal sin salario", sinSalario + " persona(s) no tienen salario. Asígnelo con "
                    + "«Salario a seleccionados…» antes de validar.");
            return;
        }
        DialogosFX.confirmar(raiz, "Validar reporte #" + d.reporte().id(), "Se pasará a producción como «"
                + (ev == EventoEspecial.NINGUNO ? "actividad normal" : ev.texto()) + "»: una actividad por cada una de "
                + "las " + d.melgas().size() + " melga(s), con la misma boleta. La mano de obra, los insumos y las "
                + "aplicaciones se reparten por plantas × % trabajado, igual que en Aplicación Múltiple. ¿Continuar?",
                "Validar", false, () -> ejecutar(() -> servicio.validar(d.reporte().id(), d, opciones.idUsuario(), ev,
                        LocalDate.now()), v -> {
                    if (v instanceof Validacion.Hecha h) {
                        DialogosFX.notificar(raiz, "Reporte #" + d.reporte().id() + " validado con la boleta "
                                + h.boleta() + " (" + h.ids().size() + " actividad(es))");
                        if (h.aviso() != null && !h.aviso().isBlank()) {
                            DialogosFX.informar(raiz, "Validado", h.aviso());
                        }
                        cargar(d.reporte().id());
                        recargarLista(d.reporte().id());
                        pedirSwing(w -> opciones.anfitrion().boleta(w, h.boleta()));
                    } else if (v instanceof Validacion.EnConflicto k) {
                        conflicto(k.actual(), d.reporte().id());
                    }
                }, "validar el reporte"));
    }

    private void rechazar() {
        if (original == null || !original.reporte().pendiente()) {
            return;
        }
        DetalleReporte d = original;
        TextField motivo = new TextField();
        FormatosFX.aplicar(motivo, FormatosFX.texto(BandejaServicio.MAX_MOTIVO, false));
        motivo.setPromptText("p. ej. Faltó la melga B-03; corrija y reporte de nuevo");
        Label ayuda = new Label("El encargado verá el motivo en «Mis reportes» del móvil. "
                + (pendiente.get() ? "Las correcciones sin guardar se descartan." : ""));
        ayuda.setWrapText(true);
        ayuda.getStyleClass().add("text-muted");
        VBox campos = new VBox(8, new Label("Motivo del rechazo *"), motivo, ayuda);
        var puede = Bindings.createBooleanBinding(() -> !motivo.getText().isBlank(), motivo.textProperty());
        DialogosFX.formulario(raiz, "Rechazar reporte #" + d.reporte().id(), campos, "Rechazar", puede,
                () -> ejecutar(() -> {
                    servicio.rechazar(d.reporte().id(), motivo.getText(), opciones.idUsuario());
                    return Boolean.TRUE;
                }, x -> {
                    DialogosFX.notificar(raiz, "Reporte #" + d.reporte().id() + " rechazado");
                    pendiente.set(false);
                    cargar(d.reporte().id());
                    recargarLista(d.reporte().id());
                }, "rechazar el reporte"), null, 520);
        Platform.runLater(motivo::requestFocus);
    }

    // ------------------------------------------------------------------ altas por selectores

    private void agregarMelga() {
        Set<Integer> ya = new HashSet<>();
        tMelgas.getDatos().forEach(f -> ya.add(f.base.idMelga()));
        PedidoMelga pedido = PedidoMelga.delLote(original.reporte().idLote(), ya);
        enSwing(w -> {
            var r = SelectorMelgaFX.seleccionar(w, TemaFX.tema(), pedido, "reportes-campo", opciones.idUsuario());
            Platform.runLater(() -> r.ifPresent(this::anadirMelga));
        });
    }

    private void anadirMelga(MelgaElegible m) {
        if (tMelgas.getDatos().stream().anyMatch(f -> f.base.idMelga() == m.id())) {
            return;
        }
        String nombre = m.predio() + " › " + m.lote() + " › " + m.ciclo() + " › " + m.nombre();
        tMelgas.getDatos().add(new FilaMelga(new MelgaReportada(0, m.id(), nombre, m.superficie(), m.plantas(), 100)));
        revisar();
    }

    private void agregarPersonal() {
        List<Integer> ids = tPersonal.getDatos().stream().map(f -> f.base.idEmpleado()).toList();
        YaAgregados ya = YaAgregados.sinRepetir(ids);   // una persona va una sola vez por reporte
        enSwing(w -> {
            var r = SelectorPersonalFX.seleccionar(w, TemaFX.tema(), ya, opciones.idUsuario());
            Platform.runLater(() -> r.ifPresent(this::anadirPersonal));
        });
    }

    private void anadirPersonal(SeleccionPersonal s) {
        int n = 0;
        for (var e : s.empleados()) {
            if (tPersonal.getDatos().stream().anyMatch(f -> f.base.idEmpleado() == e.id())) {
                continue;
            }
            var sal = s.salario();
            tPersonal.getDatos().add(new FilaPersona(sal == null
                    ? new PersonaReportada(0, e.id(), e.nombre(), 0, "", 0, 0, 1)
                    : new PersonaReportada(0, e.id(), e.nombre(), sal.idInsumo(), sal.nombre(), sal.idPrecio(),
                            sal.precio(), 1)));
            n++;
        }
        revisar();
        if (n > 0) {
            DialogosFX.notificar(raiz, (n == 1 ? "1 persona agregada" : n + " personas agregadas")
                    + " con 1 jornal: revise sus jornales");
        }
    }

    private List<FilaPersona> personasElegidas() {
        List<FilaPersona> sel = tPersonal.getSelectionModel().getSelectedItems().stream().distinct().toList();
        if (sel.isEmpty()) {
            DialogosFX.avisar(raiz, "Personal", "Seleccione una o varias personas de la lista (Ctrl o Mayús para "
                    + "elegir varias).");
        }
        return sel;
    }

    private void salarioASeleccionados() {
        List<FilaPersona> sel = personasElegidas();
        if (sel.isEmpty()) {
            return;
        }
        List<CambioSalario.Actual> actuales = sel.stream()
                .map(f -> new CambioSalario.Actual(f.base.idSalario(), f.base.tarifa())).toList();
        enSwing(w -> {
            var r = SelectorSalarioFX.seleccionar(w, TemaFX.tema(), actuales);
            Platform.runLater(() -> r.ifPresent(s -> {
                for (FilaPersona f : sel) {
                    int i = tPersonal.getDatos().indexOf(f);
                    if (i >= 0) {
                        tPersonal.getDatos().set(i, new FilaPersona(f.renglon().conSalario(s.idInsumo(), s.nombre(),
                                s.idPrecio(), s.precio())));
                    }
                }
                revisar();
            }));
        });
    }

    private void jornalesASeleccionados() {
        List<FilaPersona> sel = personasElegidas();
        if (sel.isEmpty()) {
            return;
        }
        TextField txt = new TextField();
        FormatosFX.aplicar(txt, FormatosFX.decimal(2, false));
        txt.setPromptText("p. ej. 1.5");
        VBox campos = new VBox(8, new Label("Jornales para " + sel.size() + " persona(s)"), txt);
        var puede = Bindings.createBooleanBinding(() -> {
            var v = FormatosFX.leerDecimal(txt.getText());
            return v != null && v.doubleValue() > 0;
        }, txt.textProperty());
        DialogosFX.formulario(raiz, "Jornales a seleccionados", campos, "Aplicar", puede, () -> {
            double j = FormatosFX.leerDecimal(txt.getText()).doubleValue();
            sel.forEach(f -> f.jornales.set(j));
            tPersonal.refresh();
            revisar();
        });
        Platform.runLater(txt::requestFocus);
    }

    private void agregarInsumos() {
        Set<Integer> ya = new HashSet<>();
        tInsumos.getDatos().forEach(f -> ya.add(f.base.idInsumo()));
        var op = new OpcionesSelectorInsumos(List.of(), opciones.idEmpresa(), 0, true, false, false, true, true, ya,
                "ActividadesReportadas", opciones.idUsuario());
        enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos", op);
            Platform.runLater(() -> r.ifPresent(this::anadirInsumos));
        });
    }

    private void anadirInsumos(List<InsumoElegible> elegidos) {
        int n = 0;
        for (InsumoElegible i : elegidos) {
            if (!i.tienePrecio() || tInsumos.getDatos().stream().anyMatch(f -> f.base.idInsumo() == i.id())) {
                continue;
            }
            tInsumos.getDatos().add(new FilaInsumo(new InsumoReportado(0, i.id(), i.nombre(), i.unidad(), i.idPrecio(),
                    i.precio(), 0, i.marca(), "", i.categoria(), "")));
            n++;
        }
        revisar();
        if (n > 0) {
            DialogosFX.notificar(raiz, "Escriba la cantidad TOTAL de cada insumo (se reparte por plantas)");
        }
    }

    private void agregarAplicacion() {
        int idPrograma = original.reporte().idPrograma();
        if (idPrograma <= 0) {
            DialogosFX.avisar(raiz, "Aplicaciones", "El lote del reporte no tiene programa de nutrición asignado.");
            return;
        }
        Set<Integer> ya = new HashSet<>();
        tAplic.getDatos().forEach(f -> ya.add(f.base.idAplicacion()));
        PedidoAplicacion pedido = new PedidoAplicacion(idPrograma, ya);
        enSwing(w -> {
            var r = SelectorAplicacionFX.seleccionar(w, TemaFX.tema(), pedido, "Programa del lote");
            Platform.runLater(() -> r.ifPresent(this::anadirAplicacion));
        });
    }

    private void anadirAplicacion(AplicacionElegible a) {
        if (tAplic.getDatos().stream().anyMatch(f -> f.base.idAplicacion() == a.id())) {
            return;
        }
        tAplic.getDatos().add(new FilaAplicacion(new AplicacionReportada(0, a.id(), a.descripcion(), a.fecha(), 0)));
        revisar();
        DialogosFX.notificar(raiz, "Escriba las unidades TOTALES de la aplicación (se reparten por plantas)");
    }

    private <T> void quitar(TablaFX<T> t) {
        List<T> sel = new ArrayList<>(t.getSelectionModel().getSelectedItems());
        if (sel.isEmpty()) {
            DialogosFX.avisar(raiz, "Quitar", "Seleccione el renglón a quitar.");
            return;
        }
        t.getDatos().removeAll(sel);
        revisar();
    }

    private Button botonVerAplicacion() {
        Button b = new Button("Ver aplicación", new FontIcon("mdi2f-file-eye-outline"));
        b.setTooltip(new Tooltip("Desglose de la aplicación del programa (también con doble clic)"));
        b.setOnAction(e -> verAplicacion());
        b.setVisible(opciones.anfitrion() != null);
        b.setManaged(opciones.anfitrion() != null);
        return b;
    }

    private void verAplicacion() {
        FilaAplicacion f = tAplic.seleccionado().get();
        if (f != null) {
            int id = f.base.idAplicacion();
            pedirSwing(w -> opciones.anfitrion().verAplicacion(w, id));
        }
    }

    // =================================================================================== utilidades

    /** Termina una edición de celda en curso; {@code false} si alguna celda tiene un valor inválido. */
    private boolean tablasListas() {
        for (TablaFX<?> t : List.of(tMelgas, tPersonal, tInsumos, tAplic)) {
            if (!t.confirmarEdicion()) {
                return false;
            }
        }
        return true;
    }

    private void tabla(int i) {
        pestanas.getSelectionModel().select(i);
    }

    private Tab pestana(String titulo, String icono, TablaFX<?> tabla, Node botones) {
        VBox v = new VBox(6, tabla, botones);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        v.setPadding(new Insets(6, 0, 0, 0));
        Tab t = new Tab(titulo, v);
        t.setGraphic(new FontIcon(icono));
        return t;
    }

    private static HBox botones(Button... b) {
        HBox h = new HBox(8, b);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    /** Botón de edición del reporte: solo con el reporte PENDIENTE; {@code pideSeleccion}: no hace falta atarlo. */
    private Button boton(String texto, String icono, Runnable accion, boolean pideSeleccion) {
        Button b = new Button(texto, new FontIcon(icono));
        b.setOnAction(e -> accion.run());
        b.disableProperty().bind(editable.not().or(ocupado));
        return b;
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    private void pedirSwing(Consumer<java.awt.Window> accion) {
        if (opciones.anfitrion() != null) {
            enSwing(accion);
        }
    }

    private static String clase(EstadoReporte e) {
        return e == null ? "sin-datos" : switch (e) {
            case PENDIENTE -> "amarillo";
            case VALIDADA -> "verde";
            case RECHAZADA -> "rojo";
        };
    }

    private static void pildora(Label l, EstadoReporte e) {
        l.getStyleClass().removeAll("verde", "amarillo", "rojo", "sin-datos");
        l.getStyleClass().add(clase(e));
        l.setText(e == null ? "" : e.etiqueta());
        l.setVisible(e != null);
    }

    private static void pildora(TableColumn<ReporteCampo, String> col) {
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
                ReporteCampo r = vacio || getTableRow() == null ? null : getTableRow().getItem();
                if (vacio || r == null) {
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
