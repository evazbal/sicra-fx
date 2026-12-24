package mx.sicra.fx.maquinaria;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.value.ObservableValue;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;
import mx.sicra.core.actividades.AlcanceActividades;
import mx.sicra.core.gastos.GastoActividad;
import mx.sicra.core.maquinaria.ActividadCosto;
import mx.sicra.core.maquinaria.DatosOrden;
import mx.sicra.core.maquinaria.Equipo;
import mx.sicra.core.maquinaria.LineaOrden;
import mx.sicra.core.maquinaria.MaquinariaServicio;
import mx.sicra.core.maquinaria.OrdenServicio;
import mx.sicra.core.maquinaria.OrdenesServicio;
import mx.sicra.core.maquinaria.ServicioMtto;
import mx.sicra.core.maquinaria.TipoMtto;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.actividades.SelectorActividadesFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.gastos.CapturaGastoFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Pestaña Órdenes de servicio: una orden agrupa los servicios hechos a un equipo en una fecha y su costo (mano de obra,
 * insumos y servicios), que se reparte a los lotes en producción de esa fecha. Cabecera, servicios y costo se guardan
 * JUNTOS con un solo «Guardar» (núcleo {@link OrdenesServicio}: todo o nada).
 */
public class OrdenesControlador {

    /** Lo capturado en la cabecera y los servicios, para saber si hay cambios. */
    record Estado(LocalDate fecha, String lectura, TipoMtto tipo, String obs, List<Integer> servicios) {
    }

    @FXML private ComboBox<Equipo> cmbEquipo;
    @FXML private Label lblEquipo;
    @FXML private Label lblActividad;
    @FXML private Button btnConfigurar;
    @FXML private Button btnImprimir;
    @FXML private TablaFX<OrdenServicio> tablaOrdenes;
    @FXML private Label lblTitulo;
    @FXML private DatePicker dpFecha;
    @FXML private Label lblLectura;
    @FXML private TextField txtLectura;
    @FXML private ComboBox<TipoMtto> cmbTipo;
    @FXML private TextField txtObs;
    @FXML private ComboBox<ServicioMtto> cmbServicio;
    @FXML private Button btnAgregarServicio;
    @FXML private Button btnQuitarServicio;
    @FXML private TablaFX<LineaOrden> tablaLineas;
    @FXML private Label lblMensaje;
    @FXML private CapturaGastoFX captura;
    @FXML private BarraAccionesFX barra;

    private final OrdenesServicio servicio = new OrdenesServicio();
    private final MaquinariaServicio maquinaria = new MaquinariaServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    /** Hay una orden en edición (nueva o elegida). */
    private final BooleanProperty editando = new SimpleBooleanProperty();
    private final ReadOnlyBooleanWrapper cabeceraCambiada = new ReadOnlyBooleanWrapper();
    private final SimpleObjectProperty<OrdenServicio> actual = new SimpleObjectProperty<>();
    private final DecimalFormat dos = new DecimalFormat("#,##0.00");
    private List<ServicioMtto> catalogo = List.of();
    private Optional<ActividadCosto> actividad = Optional.empty();
    private Estado cargado;
    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);
    private Runnable alCambiar = () -> { };
    /** Al regresar la selección tras «Cancelar» no se vuelve a preguntar. */
    private boolean regresando;
    /** Orden pedida desde fuera (equipo, orden) que se abre en cuanto terminan de cargar los equipos. */
    private int[] pendiente;

    @FXML
    private void initialize() {
        cmbEquipo.setPromptText("Elija un equipo");
        cmbEquipo.valueProperty().addListener((o, a, e) -> {
            if (regresando) {
                return;
            }
            if (sucio()) {
                DialogosFX.confirmar(tablaOrdenes, "Cambios sin guardar", "La orden en edición no se ha guardado. "
                        + "¿Descartar los cambios?", "Descartar", true, () -> cargarOrdenes(0),
                        () -> regresar(() -> cmbEquipo.setValue(a)));
            } else {
                cargarOrdenes(0);
            }
        });
        lblEquipo.textProperty().bind(Bindings.createStringBinding(() -> {
            Equipo e = cmbEquipo.getValue();
            if (e == null) {
                return "";
            }
            if (!e.datos().unidad().llevaLecturas()) {
                return "Sin medidor: la orden no lleva lectura";
            }
            return e.ultimaLectura() == null ? e.datos().unidad().etiqueta() + " · sin lecturas todavía"
                    : e.datos().unidad().etiqueta() + " · última lectura " + InventarioControlador.ultimaLectura(e);
        }, cmbEquipo.valueProperty()));

        // Anchos mínimos para que no se corten; lo que sobre (divisor movido) se reparte entre todas.
        var folio = tablaOrdenes.columnaTexto("Folio", OrdenServicio::folio);
        folio.getStyleClass().add("alinear-centro");
        ancho(folio, 65);
        ancho(tablaOrdenes.columnaTexto("Fecha", o -> InventarioControlador.FECHA.format(o.fecha())), 90);
        ancho(tablaOrdenes.columnaTexto("Tipo", o -> o.tipo().etiqueta()), 100);
        ancho(tablaOrdenes.columnaEntero("Serv.", OrdenServicio::servicios), 55);
        ancho(tablaOrdenes.columnaDecimal("Costo", OrdenServicio::total, 2), 95);
        tablaOrdenes.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaOrdenes.setMensajeVacio("Elija un equipo");
        tablaOrdenes.seleccionado().addListener((o, a, s) -> {
            if (regresando || s == null || s.equals(actual.get())) {
                return;
            }
            if (sucio()) {
                DialogosFX.confirmar(tablaOrdenes, "Cambios sin guardar", "La orden en edición no se ha guardado. "
                        + "¿Descartar los cambios?", "Descartar", true, () -> abrir(s),
                        () -> regresar(() -> seleccionarEnLista(actual.get())));
            } else {
                abrir(s);
            }
        });

        tablaLineas.columnaTexto("Servicio", LineaOrden::servicio).setPrefWidth(260);
        tablaLineas.setMensajeVacio("Agregue los servicios que se hicieron");

        FormatosFX.hastaHoy(dpFecha);
        txtLectura.setTextFormatter(FormatosFX.decimal(2, false));
        txtObs.setTextFormatter(FormatosFX.texto(255, false));
        cmbTipo.getItems().setAll(TipoMtto.values());
        cmbTipo.setConverter(new StringConverter<>() {
            @Override public String toString(TipoMtto t) { return t == null ? "" : t.etiqueta(); }
            @Override public TipoMtto fromString(String s) { return null; }
        });
        cmbServicio.setPromptText("Servicio del catálogo");
        captura.setFechaPorOmision(dpFecha::getValue);

        var sinMedidor = Bindings.createBooleanBinding(() -> cmbEquipo.getValue() == null
                || !cmbEquipo.getValue().datos().unidad().llevaLecturas(), cmbEquipo.valueProperty());
        var noEdita = editando.not().or(ocupado);
        for (var n : List.of(dpFecha, cmbTipo, txtObs, cmbServicio)) {
            n.disableProperty().bind(noEdita);
        }
        txtLectura.disableProperty().bind(noEdita.or(sinMedidor));
        lblLectura.textProperty().bind(Bindings.createStringBinding(() -> cmbEquipo.getValue() == null
                || !cmbEquipo.getValue().datos().unidad().llevaLecturas() ? "Lectura"
                : "Lectura (" + cmbEquipo.getValue().datos().unidad().abreviatura() + ") *", cmbEquipo.valueProperty()));
        btnAgregarServicio.disableProperty().bind(noEdita.or(cmbServicio.valueProperty().isNull()));
        btnQuitarServicio.disableProperty().bind(noEdita.or(tablaLineas.seleccionado().isNull()));
        captura.editableProperty().bind(editando.and(ocupado.not()));
        captura.disableProperty().bind(editando.not());
        btnConfigurar.disableProperty().bind(ocupado);
        // Se imprime lo guardado: con cambios pendientes primero hay que guardar.
        btnImprimir.disableProperty().bind(actual.isNull().or(ocupado).or(cabeceraCambiada)
                .or(captura.cambiadoProperty()));

        // Cualquier cambio en la cabecera o en los servicios recalcula si hay cambios.
        for (ObservableValue<?> v : List.of(dpFecha.valueProperty(), txtLectura.textProperty(),
                cmbTipo.valueProperty(), txtObs.textProperty())) {
            v.addListener((o, a, b) -> revisar());
        }
        tablaLineas.getDatos().addListener((javafx.collections.ListChangeListener<LineaOrden>) c -> revisar());

        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> !editando.get() ? "Sin orden en edición"
                : actual.get() == null ? "Orden nueva (sin guardar)" : "Orden " + actual.get().folio(),
                editando, actual));
        var hayEquipo = cmbEquipo.valueProperty().isNotNull();
        var cambios = cabeceraCambiada.or(captura.cambiadoProperty());
        barra.getBorrar().setText("Eliminar");
        barra.getGuardar().setText("Guardar orden");
        barra.guardarHabilitadoProperty().bind(editando.and(ocupado.not()).and(cambios.or(actual.isNull())));
        barra.borrarHabilitadoProperty().bind(actual.isNotNull().and(ocupado.not()));
        barra.nuevoHabilitadoProperty().bind(hayEquipo.and(ocupado.not()));
        barra.setOnNuevo(this::nueva);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        lblMensaje.setText("Un solo «Guardar orden» graba la cabecera, los servicios y el costo, y reparte el costo a "
                + "los lotes en producción de la fecha de la orden. La lectura queda también en Lecturas.");
    }

    void configurar(OpcionesMaquinaria op, Runnable alCambiar) {
        this.opciones = op;
        this.alCambiar = alCambiar;
        captura.configurar(op.idEmpresa(), op.idUsuario(), "maquinaria-orden");
        cargarEquipos();
    }

    /** Al entrar a la pestaña: equipos, catálogo y la actividad de costo pudieron cambiar. */
    void refrescar() {
        if (!sucio() && !ocupado.get()) {
            cargarEquipos();
        }
    }

    /**
     * Abre la orden {@code idOrden} del equipo {@code idMaquinaria} (p. ej. desde Gastos Distribuibles). Si hay una
     * orden en edición con cambios, avisa y no la cambia.
     */
    void mostrarOrden(int idMaquinaria, int idOrden) {
        if (sucio()) {
            DialogosFX.avisar(tablaOrdenes, "Orden de servicio", "Hay una orden en edición sin guardar: guárdela o "
                    + "descártela antes de abrir otra.");
            return;
        }
        pendiente = new int[]{idMaquinaria, idOrden};
        if (!ocupado.get()) {
            cargarEquipos();   // si ya está cargando, al terminar abre la pendiente
        }
    }

    boolean sucio() {
        return editando.get() && (cabeceraCambiada.get() || captura.cambiadoProperty().get()
                || actual.get() == null && !tablaLineas.getDatos().isEmpty());
    }

    // ------------------------------------------------------------------ datos

    private void cargarEquipos() {
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{maquinaria.equipos(opciones.idEmpresa()), maquinaria.servicios(),
                servicio.actividadCosto(opciones.idEmpresa())}, r -> {
                    ocupado.set(false);
                    @SuppressWarnings("unchecked") List<Equipo> eq = (List<Equipo>) r[0];
                    @SuppressWarnings("unchecked") List<ServicioMtto> sv = (List<ServicioMtto>) r[1];
                    @SuppressWarnings("unchecked") Optional<ActividadCosto> act = (Optional<ActividadCosto>) r[2];
                    catalogo = sv;
                    mostrarActividad(act);
                    Equipo antes = pendiente == null ? cmbEquipo.getValue()
                            : eq.stream().filter(x -> x.id() == pendiente[0]).findFirst().orElse(cmbEquipo.getValue());
                    int buscar = pendiente != null ? pendiente[1] : actual.get() == null ? 0 : actual.get().id();
                    pendiente = null;
                    regresando = true;
                    cmbEquipo.getItems().setAll(eq);   // los de baja también: sus órdenes se consultan
                    Equipo nuevo = antes == null ? null : eq.stream().filter(e -> e.id() == antes.id()).findFirst()
                            .orElse(null);
                    if (nuevo == null) {
                        nuevo = eq.stream().filter(e -> !e.deBaja()).findFirst().orElse(eq.isEmpty() ? null : eq.get(0));
                    }
                    cmbEquipo.setValue(nuevo);
                    regresando = false;
                    cargarOrdenes(buscar);
                }, error -> {
                    ocupado.set(false);
                    pendiente = null;
                    DialogosFX.fallo(tablaOrdenes, "cargar los equipos", error);
                });
    }

    private void mostrarActividad(Optional<ActividadCosto> act) {
        actividad = act;
        lblActividad.getStyleClass().removeAll("texto-ok", "texto-riesgo");
        if (act.isEmpty()) {
            lblActividad.setText("sin configurar");
        } else {
            lblActividad.setText(act.get().nombre() + (act.get().activa() ? "" : " (dada de baja: reconfigure)"));
        }
        lblActividad.getStyleClass().add(act.isPresent() && act.get().activa() ? "texto-ok" : "texto-riesgo");
    }

    /** Órdenes del equipo; deja abierta la {@code buscar} (0 = ninguna). */
    private void cargarOrdenes(int buscar) {
        Equipo e = cmbEquipo.getValue();
        terminarEdicion();
        tablaOrdenes.setDatos(List.of());
        if (e == null) {
            tablaOrdenes.setMensajeVacio("Elija un equipo");
            return;
        }
        cmbServicio.getItems().setAll(catalogo.stream().filter(s -> s.activo()
                && s.datos().aplicaA().aplicaA(e.datos().tipo())).toList());
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.ordenes(e.id()), l -> {
            ocupado.set(false);
            if (!e.equals(cmbEquipo.getValue())) {
                return;   // llegó tarde: ya se eligió otro equipo
            }
            tablaOrdenes.setDatos(l);
            tablaOrdenes.setMensajeVacio(e.deBaja() ? "El equipo está dado de baja y no tiene órdenes"
                    : "Aún no hay órdenes: use «Nuevo»");
            if (buscar != 0) {
                tablaOrdenes.seleccionar(o -> o.id() == buscar);
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tablaOrdenes, "cargar las órdenes", error);
        });
    }

    /** Abre una orden guardada: cabecera, servicios y costo. */
    private void abrir(OrdenServicio o) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.lineas(o.id()), servicio.gasto(o.id())}, r -> {
            ocupado.set(false);
            @SuppressWarnings("unchecked") List<LineaOrden> lineas = (List<LineaOrden>) r[0];
            actual.set(o);
            editando.set(true);
            dpFecha.setValue(o.fecha());
            txtLectura.setText(o.lectura() == null ? "" : FormularioEquipo.texto(o.lectura()));
            cmbTipo.setValue(o.tipo());
            txtObs.setText(o.observaciones());
            tablaLineas.setDatos(lineas);
            captura.mostrar((GastoActividad) r[1]);
            cargado = estado();
            revisar();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tablaOrdenes, "abrir la orden", error);
        });
    }

    private Estado estado() {
        return new Estado(dpFecha.getValue(), txtLectura.getText() == null ? "" : txtLectura.getText().trim(),
                cmbTipo.getValue(), txtObs.getText() == null ? "" : txtObs.getText().trim(),
                tablaLineas.getDatos().stream().map(LineaOrden::idServicio).toList());
    }

    private void revisar() {
        cabeceraCambiada.set(editando.get() && cargado != null && !Objects.equals(estado(), cargado));
    }

    private void terminarEdicion() {
        actual.set(null);
        editando.set(false);
        dpFecha.setValue(null);
        txtLectura.setText("");
        cmbTipo.setValue(null);
        txtObs.setText("");
        tablaLineas.setDatos(List.of());
        captura.mostrar(GastoActividad.VACIO);
        cargado = estado();
        revisar();
    }

    private void regresar(Runnable r) {
        regresando = true;
        try {
            r.run();
        } finally {
            regresando = false;
        }
    }

    private void seleccionarEnLista(OrdenServicio o) {
        if (o == null) {
            tablaOrdenes.getSelectionModel().clearSelection();
        } else {
            tablaOrdenes.seleccionar(x -> x.id() == o.id());
        }
    }

    // ------------------------------------------------------------------ acciones

    private void nueva() {
        Equipo e = cmbEquipo.getValue();
        if (e == null) {
            return;
        }
        if (e.deBaja()) {
            DialogosFX.avisar(tablaOrdenes, "Orden de servicio", "El equipo " + e.etiqueta() + " está dado de baja: "
                    + "no se le abren órdenes nuevas.");
            return;
        }
        Runnable abrirNueva = () -> {
            regresar(() -> tablaOrdenes.getSelectionModel().clearSelection());
            terminarEdicion();
            editando.set(true);
            dpFecha.setValue(LocalDate.now());
            cmbTipo.setValue(TipoMtto.PREVENTIVO);
            cargado = estado();
            revisar();
            Platform.runLater(dpFecha::requestFocus);
            if (actividad.isEmpty() || !actividad.get().activa()) {
                DialogosFX.avisar(tablaOrdenes, "Actividad de costo", "Antes de guardar, configure la actividad de "
                        + "costo (botón «Configurar…»): es la actividad distribuible en la que se registra el costo "
                        + "de las órdenes.");
            }
        };
        if (sucio()) {
            DialogosFX.confirmar(tablaOrdenes, "Cambios sin guardar", "La orden en edición no se ha guardado. "
                    + "¿Descartar los cambios?", "Descartar", true, abrirNueva);
        } else {
            abrirNueva.run();
        }
    }

    @FXML
    private void agregarServicio() {
        ServicioMtto s = cmbServicio.getValue();
        if (s == null) {
            return;
        }
        if (tablaLineas.getDatos().stream().anyMatch(l -> l.idServicio() == s.id())) {
            DialogosFX.notificar(tablaLineas, "Ese servicio ya está en la orden");
            return;
        }
        tablaLineas.getDatos().add(new LineaOrden(0, s.id(), s.nombre()));
        cmbServicio.setValue(null);
    }

    @FXML
    private void quitarServicio() {
        LineaOrden l = tablaLineas.seleccionado().get();
        if (l != null) {
            tablaLineas.getDatos().remove(l);
        }
    }

    private void guardar() {
        if (!barra.guardarHabilitadoProperty().get() || !captura.confirmarEdicion()) {
            return;
        }
        Equipo e = cmbEquipo.getValue();
        OrdenServicio antes = actual.get();
        String lectura = txtLectura.getText() == null ? "" : txtLectura.getText().trim();
        Double valor = lectura.isEmpty() || !e.datos().unidad().llevaLecturas() ? null
                : Double.valueOf(lectura.replace(",", ""));
        DatosOrden d = new DatosOrden(dpFecha.getValue(), valor, cmbTipo.getValue(), txtObs.getText(),
                tablaLineas.getDatos().stream().map(LineaOrden::idServicio).toList());
        GastoActividad g = captura.gasto();
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            var r = servicio.guardar(opciones.idEmpresa(), antes == null ? 0 : antes.id(), e.id(), d, g,
                    LocalDate.now());
            String op = r.nueva() ? "INSERT" : "UPDATE";
            auditar("actividades_distribuibles", op, r.orden().id());
            auditar("maquinaria_mantenimiento", op, r.orden().id());
            return r;
        }, r -> {
            ocupado.set(false);
            DialogosFX.notificar(tablaOrdenes, (r.nueva() ? "Orden guardada: " : "Orden actualizada: ")
                    + r.orden().folio() + " · costo $" + dos.format(r.orden().total()));
            CapturaGastoFX.avisarDias(tablaOrdenes, r.avisos());
            terminarEdicion();
            cargarOrdenes(r.orden().id());
            alCambiar.run();
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tablaOrdenes, "Orden de servicio", n.getMessage());
            } else {
                DialogosFX.fallo(tablaOrdenes, "guardar la orden", error);
            }
        });
    }

    private void eliminar() {
        OrdenServicio o = actual.get();
        if (o == null) {
            return;
        }
        DialogosFX.confirmar(tablaOrdenes, "Eliminar orden", "¿Eliminar la orden " + o.folio() + " con sus servicios "
                + "y su costo ($" + dos.format(o.total()) + ")?\n\nEl costo se quita de los lotes. Las lecturas "
                + "registradas se conservan en Lecturas.", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        OrdenServicio x = servicio.eliminar(o.id());
                        auditar("actividades_distribuibles", "DELETE", x.id());
                        auditar("maquinaria_mantenimiento", "DELETE", x.id());
                        return x;
                    }, x -> {
                        ocupado.set(false);
                        DialogosFX.notificar(tablaOrdenes, "Orden eliminada: " + x.folio());
                        cargarOrdenes(0);
                        alCambiar.run();
                    }, error -> {
                        ocupado.set(false);
                        if (error instanceof ErrorNegocio n) {
                            DialogosFX.avisar(tablaOrdenes, "Eliminar orden", n.getMessage());
                        } else {
                            DialogosFX.fallo(tablaOrdenes, "eliminar la orden", error);
                        }
                    });
                });
    }

    /** Boleta de la orden guardada (RP-124, la genera Pineapple). */
    @FXML
    private void imprimir() {
        OrdenServicio o = actual.get();
        if (o == null || opciones.reportes() == null) {
            if (o != null) {
                DialogosFX.informar(tablaOrdenes, "Imprimir orden", "La boleta se imprime desde SiCRA.");
            }
            return;
        }
        VentanaFX.de(tablaOrdenes).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(
                () -> opciones.reportes().orden(v, o.id())));
    }

    /** Elegir la actividad distribuible en la que se registra el costo de las órdenes (por empresa). */
    @FXML
    private void configurarActividad() {
        int idActual = actividad.map(ActividadCosto::id).orElse(0);
        VentanaFX.de(tablaOrdenes).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> {
            var r = SelectorActividadesFX.seleccionar(v, TemaFX.tema(), AlcanceActividades.DISTRIBUIBLES,
                    "maquinaria", opciones.idUsuario(), idActual);
            Platform.runLater(() -> r.ifPresent(a -> {
                ocupado.set(true);
                TareaFX.ejecutar(() -> {
                    servicio.configurarActividadCosto(opciones.idEmpresa(), a.id());
                    return servicio.actividadCosto(opciones.idEmpresa());
                }, act -> {
                    ocupado.set(false);
                    mostrarActividad(act);
                    DialogosFX.notificar(tablaOrdenes, "Actividad de costo: " + a.datos().nombre());
                }, error -> {
                    ocupado.set(false);
                    DialogosFX.fallo(tablaOrdenes, "configurar la actividad de costo", error);
                });
            }));
        }));
    }

    private void auditar(String tabla, String operacion, int id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar(tabla, operacion, id);
        }
    }

    private static void ancho(javafx.scene.control.TableColumn<?, ?> col, double minimo) {
        col.setMinWidth(minimo);
        col.setPrefWidth(minimo);
    }

}
