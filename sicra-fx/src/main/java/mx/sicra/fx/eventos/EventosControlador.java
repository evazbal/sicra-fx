package mx.sicra.fx.eventos;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import mx.sicra.core.actividades.Actividad;
import mx.sicra.core.actividades.AlcanceActividades;
import mx.sicra.core.eventos.ActividadMelga;
import mx.sicra.core.eventos.CabeceraActividad;
import mx.sicra.core.eventos.CapturaActividad;
import mx.sicra.core.eventos.EventoEspecial;
import mx.sicra.core.eventos.EventosServicio;
import mx.sicra.core.eventos.LoteCampo;
import mx.sicra.core.eventos.NavegacionCampo;
import mx.sicra.core.eventos.PredioCampo;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.MelgasSeleccionServicio;
import mx.sicra.core.melgas.PedidoMelga;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.actividades.SelectorActividadesFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.melgas.SelectorMelgaFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Eventos: actividades de campo por melga. Predio → Lote → Melga; a la izquierda las actividades de la melga y a la
 * derecha la actividad con su mano de obra, insumos y aplicaciones. Un solo «Guardar» graba todo con
 * {@link EventosServicio} (reglas únicas, las mismas de la pantalla Swing).
 */
public class EventosControlador {

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Mismo orden e índices (1..21) que {@code Procesos.Eventos.EventosReportes.ejecutar}. */
    public static final List<String> REPORTES = List.of(
            "Nómina de un período",
            "Recibo de nómina por período",
            "Reporte de la actividad",
            "Actividades por melga (resumen)",
            "Actividades por melga (detalle)",
            "Actividades por lote (resumen)",
            "Actividades por lote (detalle)",
            "Acumulado de macronutrientes × ha del lote",
            "Acumulado de micronutrientes × ha del lote",
            "Acumulado de macronutrientes × planta del lote",
            "Acumulado de micronutrientes × planta del lote",
            "Acumulado de macronutrientes de la melga",
            "Acumulado de micronutrientes de la melga",
            "Acumulado de macronutrientes × planta de la melga",
            "Acumulado de micronutrientes × planta de la melga",
            "Gráfico de inversión por categoría del lote",
            "Gráfico de distribución de mano de obra del lote",
            "Concentrado de insumos aplicados al lote",
            "Actividades del lote",
            "Boleta electrónica de campo (detalle)",
            "Boleta electrónica de campo (resumen)");

    /** Lo capturado en la cabecera, para saber si hay cambios. */
    record Estado(LocalDate fecha, int idActividad, String boleta, String obs, EventoEspecial evento) {
    }

    @FXML private Label lblEmpresa;
    @FXML private ComboBox<PredioCampo> cmbPredio;
    @FXML private ComboBox<LoteCampo> cmbLote;
    @FXML private ComboBox<MelgaElegible> cmbMelga;
    @FXML private Label lblLote;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<ActividadMelga> tabla;
    @FXML private Button btnMover;
    @FXML private Button btnPorBoleta;
    @FXML private Label lblTitulo;
    @FXML private TextField txtActividad;
    @FXML private Button btnActividad;
    @FXML private DatePicker dpFecha;
    @FXML private TextField txtObs;
    @FXML private TextField txtBoleta;
    @FXML private ComboBox<EventoEspecial> cmbEvento;
    @FXML private Label lblMensaje;
    @FXML private CapturaCampoFX captura;
    @FXML private ComboBox<String> cmbReporte;
    @FXML private Button btnReporte;
    @FXML private Button btnMultiple;
    @FXML private Button btnOrden;
    @FXML private BarraAccionesFX barra;

    private final EventosServicio servicio = new EventosServicio();
    private final NavegacionCampo navegacion = new NavegacionCampo();
    private final MelgasSeleccionServicio melgas = new MelgasSeleccionServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final BooleanProperty editando = new SimpleBooleanProperty();
    private final SimpleObjectProperty<ActividadMelga> actual = new SimpleObjectProperty<>();
    private final ReadOnlyBooleanWrapper cabeceraCambiada = new ReadOnlyBooleanWrapper();
    private final SimpleIntegerProperty idActividad = new SimpleIntegerProperty();
    private final DecimalFormat dos = new DecimalFormat("#,##0.00");
    private final Button btnDescartar = new Button("Descartar");
    private OpcionesEventos opciones = OpcionesEventos.minimas(0);
    private Estado cargado;
    /** Boleta que propuso la pantalla para la actividad nueva (0 = la escribió el usuario). */
    private int boletaSugerida;
    /** Al regresar un combo o la selección tras «Cancelar» no se vuelve a preguntar. */
    private boolean regresando;
    /** A dónde ir cuando terminen de cargar los combos (Salud de datos, irA). */
    private EventosFX.Destino pendiente;
    private MelgaElegible melgaEdicion;
    private LoteCampo loteEdicion;

    @FXML
    private void initialize() {
        FormatosFX.aplicar(txtBoleta, FormatosFX.entero(9));
        FormatosFX.aplicar(txtObs, FormatosFX.texto(EventosServicio.MAX_OBSERVACIONES, false));
        FormatosFX.hastaHoy(dpFecha);
        cmbEvento.getItems().setAll(EventoEspecial.values());
        cmbEvento.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(EventoEspecial e) { return e == null ? "" : e.texto(); }
            @Override public EventoEspecial fromString(String s) { return null; }
        });
        cmbMelga.setCellFactory(l -> new CeldaMelga());
        cmbMelga.setButtonCell(new CeldaMelga());

        cmbPredio.valueProperty().addListener((o, a, b) -> cambiarCombo(() -> regresar(() -> cmbPredio.setValue(a)),
                () -> cargarLotes(b)));
        cmbLote.valueProperty().addListener((o, a, b) -> cambiarCombo(() -> regresar(() -> cmbLote.setValue(a)),
                () -> cargarMelgas(b)));
        cmbMelga.valueProperty().addListener((o, a, b) -> cambiarCombo(() -> regresar(() -> cmbMelga.setValue(a)),
                () -> cargarActividades(0)));

        fija(tabla.columnaTexto("Fecha", a -> a.fecha() == null ? "" : FECHA.format(a.fecha())), 82);
        tabla.columnaTexto("Actividad", ActividadMelga::concepto).setPrefWidth(200);
        fija(tabla.columnaTexto("Boleta", a -> a.boleta() > 0 ? String.valueOf(a.boleta()) : "—"), 60);
        fija(tabla.columnaTexto("Evento", a -> a.especial() == EventoEspecial.NINGUNO ? "" : a.especial().texto()),
                66);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tabla.filtrarCon(txtBuscar.textProperty(), a -> a.concepto() + " " + a.boleta() + " "
                + a.especial().texto() + " " + (a.fecha() == null ? "" : FECHA.format(a.fecha())));
        tabla.setMensajeVacio("Elija predio, lote y melga");
        tabla.seleccionado().addListener((o, a, s) -> {
            if (regresando || s == null || (actual.get() != null && s.id() == actual.get().id())) {
                return;
            }
            siSinCambios(() -> {
                regresar(() -> seleccionarEnLista(s));
                abrir(s);
            }, () -> regresar(() -> seleccionarEnLista(actual.get())));
        });
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " actividad" : " actividades");
        }, tabla.filasVisibles()));

        dpFecha.valueProperty().addListener((o, a, b) -> revisar());
        txtBoleta.textProperty().addListener((o, a, b) -> revisar());
        txtObs.textProperty().addListener((o, a, b) -> revisar());
        cmbEvento.valueProperty().addListener((o, a, b) -> revisar());
        idActividad.addListener((o, a, b) -> revisar());
        captura.cambiadoProperty().addListener((o, a, b) -> avisarEvento());

        var hayMelga = cmbMelga.valueProperty().isNotNull();
        var puedeEditar = editando.and(ocupado.not());
        for (var n : List.of(dpFecha, txtObs, txtBoleta, cmbEvento, btnActividad)) {
            n.disableProperty().bind(puedeEditar.not());
        }
        txtActividad.disableProperty().bind(editando.not());
        captura.editableProperty().bind(puedeEditar);
        captura.disableProperty().bind(editando.not());
        var cambios = cabeceraCambiada.or(captura.cambiadoProperty());
        btnMover.disableProperty().bind(actual.isNull().or(ocupado).or(cambios));
        btnPorBoleta.disableProperty().bind(ocupado);
        btnReporte.disableProperty().bind(cmbReporte.valueProperty().isNull().or(cmbLote.valueProperty().isNull())
                .or(ocupado));
        btnMultiple.disableProperty().bind(cmbLote.valueProperty().isNull().or(ocupado));
        btnOrden.disableProperty().bind(cmbLote.valueProperty().isNull().or(ocupado));
        cmbReporte.getItems().setAll(REPORTES);
        cmbPredio.disableProperty().bind(ocupado);
        cmbLote.disableProperty().bind(ocupado.or(cmbPredio.valueProperty().isNull()));
        cmbMelga.disableProperty().bind(ocupado.or(cmbLote.valueProperty().isNull()).or(Bindings.createBooleanBinding(
                () -> cmbLote.getValue() != null && !cmbLote.getValue().subdivide(), cmbLote.valueProperty())));

        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> !editando.get() ? "Sin actividad en edición"
                : actual.get() == null ? "Actividad nueva (sin guardar)"
                : actual.get().concepto() + " del " + FECHA.format(actual.get().fecha()), editando, actual));

        barra.getNuevo().setText("Nueva actividad");
        barra.getBorrar().setText("Eliminar");
        btnDescartar.getStyleClass().add("button-outlined");
        btnDescartar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        btnDescartar.setOnAction(e -> descartar());
        btnDescartar.disableProperty().bind(editando.not().or(ocupado).or(cambios.not().and(actual.isNotNull())));
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnDescartar);
        barra.guardarHabilitadoProperty().bind(puedeEditar.and(cambios.or(actual.isNull())));
        barra.borrarHabilitadoProperty().bind(actual.isNotNull().and(ocupado.not()));
        barra.nuevoHabilitadoProperty().bind(hayMelga.and(ocupado.not()));
        barra.setOnNuevo(this::nueva);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        terminarEdicion();
    }

    private static void fija(javafx.scene.control.TableColumn<?, ?> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    void configurar(OpcionesEventos op, EventosFX.Destino destino) {
        this.opciones = op;
        lblEmpresa.setText(op.razonSocial() == null || op.razonSocial().isBlank() ? ""
                : "Empresa: " + op.razonSocial());
        captura.configurar(op.idEmpresa(), op.idUsuario(), this::verAplicacion);
        boolean anfitrion = op.anfitrion() != null;
        for (var n : List.of(cmbReporte, btnReporte, btnMultiple, btnOrden)) {
            n.setVisible(anfitrion);
            n.setManaged(anfitrion);
        }
        pendiente = destino;
        ocupado.set(true);
        TareaFX.ejecutar(() -> navegacion.predios(op.idEmpresa()), l -> {
            ocupado.set(false);
            regresar(() -> cmbPredio.getItems().setAll(l));
            if (pendiente != null) {
                irAPendiente();
            } else if (l.size() == 1) {
                cmbPredio.setValue(l.get(0));
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "leer los predios", error);
        });
    }

    /** «Ir a corregir»: abre predio, lote, melga y la actividad. */
    void irA(EventosFX.Destino d) {
        siSinCambios(() -> {
            terminarEdicion();
            pendiente = d;
            irAPendiente();
        }, null);
    }

    private void irAPendiente() {
        EventosFX.Destino d = pendiente;
        if (d == null) {
            return;
        }
        PredioCampo p = cmbPredio.getItems().stream().filter(x -> x.id() == d.idPredio()).findFirst().orElse(null);
        if (p == null) {
            pendiente = null;
            DialogosFX.notificar(tabla, "El predio ya no está disponible");
            return;
        }
        if (p.equals(cmbPredio.getValue())) {
            seguirConLote();
        } else {
            regresar(() -> cmbPredio.setValue(p));
            cargarLotes(p);
        }
    }

    boolean sucio() {
        return editando.get() && (cabeceraCambiada.get() || captura.cambiadoProperty().get()
                || actual.get() == null && !captura.captura().vacia());
    }

    void antesDeCerrar(Runnable cerrar) {
        siSinCambios(cerrar, null);
    }

    /**
     * Si hay cambios sin guardar pregunta Guardar / Descartar: Guardar graba y, si se pudo, sigue; Descartar sigue sin
     * guardar. Esc (o si el guardado no pasa las reglas) se queda en la actividad y ejecuta {@code cancelar}.
     */
    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        if (!sucio()) {
            seguir.run();
            return;
        }
        Runnable quedarse = cancelar == null ? () -> { } : cancelar;
        DialogosFX.decidir(tabla, "Cambios sin guardar", "La actividad en edición tiene cambios sin guardar. "
                + "«Guardar» la graba y continúa; «Descartar» continúa sin guardarla. Esc regresa a la edición.",
                "Guardar", () -> guardar(seguir, quedarse), "Descartar", true, seguir, quedarse);
    }

    private void cambiarCombo(Runnable deshacer, Runnable seguir) {
        if (regresando) {
            return;
        }
        siSinCambios(() -> {
            terminarEdicion();
            seguir.run();
        }, deshacer);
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

    // ------------------------------------------------------------------ combos

    private void cargarLotes(PredioCampo p) {
        regresar(() -> {
            cmbLote.getItems().clear();
            cmbMelga.getItems().clear();
        });
        tabla.setDatos(List.of());
        lblLote.setText("");
        if (p == null) {
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> navegacion.lotes(p.id()), l -> {
            ocupado.set(false);
            regresar(() -> cmbLote.getItems().setAll(l));
            if (pendiente != null) {
                seguirConLote();
            } else if (l.size() == 1) {
                cmbLote.setValue(l.get(0));
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "leer los lotes", error);
        });
    }

    private void seguirConLote() {
        EventosFX.Destino d = pendiente;
        LoteCampo l = cmbLote.getItems().stream().filter(x -> x.id() == d.idLote()).findFirst().orElse(null);
        if (l == null) {
            pendiente = null;
            DialogosFX.notificar(tabla, "El lote ya no está disponible");
            return;
        }
        if (l.equals(cmbLote.getValue())) {
            seguirConMelga();
        } else {
            regresar(() -> cmbLote.setValue(l));
            cargarMelgas(l);
        }
    }

    private void cargarMelgas(LoteCampo l) {
        regresar(() -> cmbMelga.getItems().clear());
        tabla.setDatos(List.of());
        if (l == null) {
            lblLote.setText("");
            captura.programaProperty().set(CapturaCampoFX.Programa.NINGUNO);
            return;
        }
        lblLote.setText((l.cultivo().isBlank() ? "" : l.cultivo() + " · ")
                + (l.idPrograma() > 0 ? "Programa: " + l.programa() + (l.cicloPrograma().isBlank() ? ""
                        : " (" + l.cicloPrograma() + ")") : "Sin programa de nutrición")
                + (l.activo() ? "" : " · lote cerrado"));
        captura.programaProperty().set(new CapturaCampoFX.Programa(l.idPrograma(), l.programa(), l.cicloPrograma()));
        ocupado.set(true);
        TareaFX.ejecutar(() -> melgas.consultar(new PedidoMelga(l.id(), 0, Set.of(), true)).melgas(), m -> {
            ocupado.set(false);
            List<MelgaElegible> lista = l.subdivide() ? m.stream().filter(x -> !x.implicita()).toList()
                    : m.stream().filter(MelgaElegible::implicita).toList();
            regresar(() -> cmbMelga.getItems().setAll(lista));
            if (lista.isEmpty()) {
                tabla.setMensajeVacio(l.subdivide() ? "El lote no tiene melgas" : "El lote no tiene su melga «Todo el "
                        + "lote»: revise el lote");
            }
            if (pendiente != null) {
                seguirConMelga();
            } else if (lista.size() == 1) {
                cmbMelga.setValue(lista.get(0));
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "leer las melgas", error);
        });
    }

    private void seguirConMelga() {
        EventosFX.Destino d = pendiente;
        pendiente = null;
        MelgaElegible m = cmbMelga.getItems().stream().filter(x -> x.id() == d.idMelga()).findFirst()
                .orElse(cmbMelga.getItems().size() == 1 && !cmbLote.getValue().subdivide()
                        ? cmbMelga.getItems().get(0) : null);
        if (m == null) {
            DialogosFX.notificar(tabla, "La melga ya no está disponible");
            return;
        }
        regresar(() -> cmbMelga.setValue(m));
        cargarActividades(d.idActividad());
    }

    /** Lee las actividades de la melga; deja abierta {@code abrirId} (0 = ninguna). */
    private void cargarActividades(int abrirId) {
        cargarActividades(abrirId, null);
    }

    /** Como {@link #cargarActividades(int)}; luego ejecuta {@code luego} (si no es {@code null}). */
    private void cargarActividades(int abrirId, Runnable luego) {
        MelgaElegible m = cmbMelga.getValue();
        if (m == null) {
            tabla.setDatos(List.of());
            return;
        }
        tabla.setMensajeVacio("La melga no tiene actividades: use «Nueva actividad»");
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.actividades(m.id()), l -> {
            ocupado.set(false);
            regresar(() -> tabla.setDatos(l));
            if (abrirId > 0) {
                ActividadMelga a = l.stream().filter(x -> x.id() == abrirId).findFirst().orElse(null);
                if (a == null) {
                    DialogosFX.notificar(tabla, "La actividad ya no existe");
                } else {
                    regresar(() -> tabla.seleccionar(x -> x.id() == abrirId));
                    Platform.runLater(() -> tabla.scrollTo(Math.max(0, tabla.getSelectionModel().getSelectedIndex() - 3)));
                    abrir(a);
                }
            }
            if (luego != null) {
                luego.run();
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "leer las actividades", error);
        });
    }

    // ------------------------------------------------------------------ edición

    private void abrir(ActividadMelga s) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.actividad(s.id()).orElse(s), servicio.captura(s.id())}, r -> {
            ocupado.set(false);
            ActividadMelga a = (ActividadMelga) r[0];
            actual.set(a);
            fijarLugar();
            editando.set(true);
            boletaSugerida = 0;
            regresar(() -> {
                txtActividad.setText(a.concepto());
                idActividad.set(a.idActividad());
                dpFecha.setValue(a.fecha());
                txtBoleta.setText(a.boleta() > 0 ? String.valueOf(a.boleta()) : "");
                txtObs.setText(a.observaciones());
                cmbEvento.setValue(a.especial());
            });
            captura.mostrar((CapturaActividad) r[1]);
            cargado = estado();
            revisar();
            avisarEvento();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "abrir la actividad", error);
        });
    }

    private Estado estado() {
        return new Estado(dpFecha.getValue(), idActividad.get(), txtBoleta.getText() == null ? ""
                : txtBoleta.getText().trim(), txtObs.getText() == null ? "" : txtObs.getText().strip(),
                cmbEvento.getValue());
    }

    private void revisar() {
        cabeceraCambiada.set(editando.get() && actual.get() != null && !Objects.equals(estado(), cargado));
        avisarEvento();
    }

    /** Inducción floral solo si el cultivo del lote la usa. */
    private void avisarEvento() {
        LoteCampo l = cmbLote.getValue();
        if (editando.get() && cmbEvento.getValue() == EventoEspecial.INDUCCION && l != null && !l.usaInduccion()) {
            lblMensaje.setText("· El cultivo del lote no usa inducción floral");
        } else if (editando.get() && (cabeceraCambiada.get() || captura.cambiadoProperty().get())) {
            lblMensaje.setText("· cambios sin guardar");
        } else {
            lblMensaje.setText("");
        }
    }

    private void terminarEdicion() {
        actual.set(null);
        melgaEdicion = null;
        loteEdicion = null;
        editando.set(false);
        boletaSugerida = 0;
        regresar(() -> {
            txtActividad.setText("");
            idActividad.set(0);
            dpFecha.setValue(null);
            txtBoleta.setText("");
            txtObs.setText("");
            cmbEvento.setValue(EventoEspecial.NINGUNO);
        });
        captura.mostrar(CapturaActividad.VACIA);
        cargado = estado();
        revisar();
    }

    private void seleccionarEnLista(ActividadMelga a) {
        if (a == null) {
            tabla.getSelectionModel().clearSelection();
        } else {
            tabla.seleccionar(x -> x.id() == a.id());
        }
    }

    private void nueva() {
        siSinCambios(() -> elegir(0, act -> {
            regresar(() -> tabla.getSelectionModel().clearSelection());
            terminarEdicion();
            fijarLugar();
            editando.set(true);
            regresar(() -> {
                txtActividad.setText(act.nombre());
                idActividad.set(act.id());
                dpFecha.setValue(LocalDate.now());
            });
            ocupado.set(true);
            TareaFX.ejecutar(servicio::siguienteBoleta, b -> {
                ocupado.set(false);
                boletaSugerida = b;
                txtBoleta.setText(String.valueOf(b));
                Platform.runLater(dpFecha::requestFocus);
            }, error -> {
                ocupado.set(false);
                DialogosFX.fallo(tabla, "leer la siguiente boleta", error);
            });
        }), null);
    }

    @FXML
    private void elegirActividad() {
        elegir(idActividad.get(), a -> {
            txtActividad.setText(a.nombre());
            idActividad.set(a.id());
        });
    }

    private void elegir(int idActual, Consumer<Actividad> alElegir) {
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> {
            var r = SelectorActividadesFX.seleccionar(v, TemaFX.tema(), AlcanceActividades.CAPTURA, "eventos",
                    opciones.idUsuario(), idActual);
            Platform.runLater(() -> r.ifPresent(alElegir));
        }));
    }

    private void descartar() {
        ActividadMelga a = actual.get();
        if (a == null) {
            terminarEdicion();
        } else {
            abrir(a);
        }
    }

    private int leerBoleta() {
        try {
            return Integer.parseInt(txtBoleta.getText().trim());
        } catch (RuntimeException e) {
            return 0;
        }
    }

    /** Melga y lote de la actividad en edición (los combos pueden cambiar antes de que se guarde). */
    private void fijarLugar() {
        melgaEdicion = cmbMelga.getValue();
        loteEdicion = cmbLote.getValue();
    }

    private void guardar() {
        guardar(null, () -> { });
    }

    /**
     * Guarda la actividad en edición. Si se pudo: {@code despues} (o, sin él, recarga la lista con la guardada abierta);
     * si no (reglas o error): {@code siFalla}, y la actividad sigue en edición.
     */
    private void guardar(Runnable despues, Runnable siFalla) {
        if (!barra.guardarHabilitadoProperty().get() || !captura.confirmarEdicion()) {
            siFalla.run();
            return;
        }
        MelgaElegible m = melgaEdicion;
        ActividadMelga antes = actual.get();
        LoteCampo l = loteEdicion;
        if (cmbEvento.getValue() == EventoEspecial.INDUCCION && l != null && !l.usaInduccion()
                && (antes == null || antes.especial() != EventoEspecial.INDUCCION)) {
            DialogosFX.avisar(tabla, "Actividad", "El cultivo del lote no usa inducción floral: elija otro evento.");
            siFalla.run();
            return;
        }
        int boleta = leerBoleta();
        int status = CabeceraActividad.status(cmbEvento.getValue() == null ? EventoEspecial.NINGUNO
                : cmbEvento.getValue(), antes == null ? 1 : antes.status());
        CabeceraActividad cab = new CabeceraActividad(dpFecha.getValue(), idActividad.get(), boleta, txtObs.getText(),
                status);
        CapturaActividad c = captura.captura();
        boolean sugerida = antes == null && boleta == boletaSugerida && boleta > 0;
        int idMelga = m == null ? 0 : m.id();
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            var r = servicio.guardar(idMelga, antes == null ? 0 : antes.id(), cab, c, LocalDate.now(), sugerida);
            auditar(r.nueva() ? "INSERT" : "UPDATE", r.actividad().id());
            return r;
        }, r -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, (r.nueva() ? "Actividad guardada" : "Actividad actualizada") + " · $"
                    + dos.format(r.captura().total()));
            if (!r.aviso().isEmpty()) {
                DialogosFX.informar(tabla, "Boleta", r.aviso());
            }
            boolean mismaMelga = m != null && cmbMelga.getValue() != null && cmbMelga.getValue().id() == m.id();
            terminarEdicion();
            if (despues == null) {
                cargarActividades(r.actividad().id());
            } else if (mismaMelga) {
                cargarActividades(0, despues);   // la lista con la recién guardada, luego a donde iba
            } else {
                despues.run();
            }
        }, error -> {
            ocupado.set(false);
            siFalla.run();
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tabla, "Actividad", n.getMessage());
            } else {
                DialogosFX.fallo(tabla, "guardar la actividad", error);
            }
        });
    }

    private void eliminar() {
        ActividadMelga a = actual.get();
        if (a == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar actividad", "¿Eliminar «" + a.concepto() + "» del "
                + FECHA.format(a.fecha()) + (a.boleta() > 0 ? " (boleta " + a.boleta() + ")" : "")
                + "?\n\nSe borran su mano de obra, insumos y aplicaciones.", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        ActividadMelga x = servicio.eliminar(a.id());
                        auditar("DELETE", x.id());
                        return x;
                    }, x -> {
                        ocupado.set(false);
                        DialogosFX.notificar(tabla, "Actividad eliminada");
                        terminarEdicion();
                        cargarActividades(0);
                    }, error -> {
                        ocupado.set(false);
                        DialogosFX.fallo(tabla, "eliminar la actividad", error);
                    });
                });
    }

    @FXML
    private void mover() {
        ActividadMelga a = actual.get();
        if (a == null || sucio()) {
            return;
        }
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> {
            var r = SelectorMelgaFX.seleccionar(v, TemaFX.tema(), PedidoMelga.mover(a.idMelga()), "eventos-mover",
                    opciones.idUsuario());
            Platform.runLater(() -> r.ifPresent(m -> DialogosFX.confirmar(tabla, "Mover actividad", "¿Mover «"
                    + a.concepto() + "» del " + FECHA.format(a.fecha()) + " a la melga " + m.nombre() + " (lote "
                    + m.lote() + ")?", "Mover", false, () -> {
                        ocupado.set(true);
                        TareaFX.ejecutar(() -> {
                            int n = servicio.mover(List.of(a.id()), m.id());
                            auditar("UPDATE", a.id());
                            return n;
                        }, n -> {
                            ocupado.set(false);
                            DialogosFX.notificar(tabla, "Actividad movida a la melga " + m.nombre());
                            terminarEdicion();
                            cargarActividades(0);
                        }, error -> {
                            ocupado.set(false);
                            DialogosFX.fallo(tabla, "mover la actividad", error);
                        });
                    })));
        }));
    }

    /** Corrige altas duplicadas de Aplicación Múltiple: borra TODAS las actividades con esa boleta (de cualquier melga). */
    @FXML
    private void borrarPorBoleta() {
        TextField txt = new TextField(actual.get() != null && actual.get().boleta() > 0
                ? String.valueOf(actual.get().boleta()) : "");
        FormatosFX.aplicar(txt, FormatosFX.entero(9));
        Label ayuda = new Label("Borra TODAS las actividades registradas con esa boleta, de cualquier melga y lote, "
                + "con su mano de obra, insumos y aplicaciones. Sirve para deshacer una Aplicación Múltiple capturada "
                + "por error. No se puede deshacer.");
        ayuda.setWrapText(true);
        ayuda.getStyleClass().add("mensaje-error");
        VBox campos = new VBox(8, new Label("Número de boleta"), txt, ayuda);
        var valido = Bindings.createBooleanBinding(() -> !txt.getText().isBlank(), txt.textProperty());
        DialogosFX.formulario(tabla, "Borrar por boleta", campos, "Borrar", valido, () -> {
            int b = Integer.parseInt(txt.getText().trim());
            siSinCambios(() -> {
                ocupado.set(true);
                TareaFX.ejecutar(() -> {
                    int n = servicio.eliminarPorBoleta(b);
                    auditar("DELETE", "boleta " + b);
                    return n;
                }, n -> {
                    ocupado.set(false);
                    DialogosFX.notificar(tabla, n == 0 ? "No hay actividades con la boleta " + b
                            : n + (n == 1 ? " actividad eliminada" : " actividades eliminadas") + " (boleta " + b + ")");
                    terminarEdicion();
                    cargarActividades(0);
                }, error -> {
                    ocupado.set(false);
                    if (error instanceof ErrorNegocio e) {
                        DialogosFX.avisar(tabla, "Borrar por boleta", e.getMessage());
                    } else {
                        DialogosFX.fallo(tabla, "borrar por boleta", error);
                    }
                });
            }, null);
        });
        Platform.runLater(txt::requestFocus);
    }

    // ------------------------------------------------------------------ lo que abre Pineapple

    private void verAplicacion(int idAplicacion) {
        LoteCampo l = cmbLote.getValue();
        if (opciones.anfitrion() == null || l == null) {
            return;
        }
        enSwing(w -> opciones.anfitrion().verAplicacion(w, idAplicacion, l.programa(), l.cicloPrograma()));
    }

    @FXML
    private void generarReporte() {
        LoteCampo l = cmbLote.getValue();
        String r = cmbReporte.getValue();
        if (opciones.anfitrion() == null || l == null || r == null) {
            return;
        }
        int indice = REPORTES.indexOf(r) + 1;
        MelgaElegible m = cmbMelga.getValue();
        ActividadMelga a = actual.get();
        var ctx = new OpcionesEventos.ContextoReporte(l.id(), l.nombre(), m == null ? 0 : m.id(), l.idPrograma(),
                l.programa(), l.cicloPrograma(), a == null ? 0 : a.id(), a == null ? leerBoleta() : a.boleta());
        enSwing(w -> opciones.anfitrion().reporte(w, indice, ctx));
    }

    @FXML
    private void aplicacionMultiple() {
        LoteCampo l = cmbLote.getValue();
        if (opciones.anfitrion() == null || l == null) {
            return;
        }
        siSinCambios(() -> {
            int abierta = actual.get() == null ? 0 : actual.get().id();
            enSwing(w -> opciones.anfitrion().aplicacionMultiple(w, l.id(), l.idPrograma(), l.programa(),
                    l.cicloPrograma(), () -> Platform.runLater(() -> {
                        if (!sucio()) {
                            terminarEdicion();
                            cargarActividades(abierta);
                        }
                    })));
        }, null);
    }

    @FXML
    private void ordenTecnica() {
        LoteCampo l = cmbLote.getValue();
        if (opciones.anfitrion() == null || l == null) {
            return;
        }
        enSwing(w -> opciones.anfitrion().ordenTecnica(w, l.id(), l.nombre(), l.idPrograma(), l.programa(),
                l.cicloPrograma()));
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    private void auditar(String operacion, Object id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar("actividadmelgas", operacion, id);
        }
    }

    /** Melga con su estado: «se reparte en el lote», cosechada, lote cerrado. */
    private static final class CeldaMelga extends ListCell<MelgaElegible> {
        @Override
        protected void updateItem(MelgaElegible m, boolean vacio) {
            super.updateItem(m, vacio);
            if (vacio || m == null) {
                setText(null);
                return;
            }
            String extra = m.cosechada() ? " · cosechada" : "";
            setText(m.nombre() + extra);
        }
    }
}
