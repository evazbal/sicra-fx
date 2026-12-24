package mx.sicra.fx.gastos;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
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
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import mx.sicra.core.actividades.AlcanceActividades;
import mx.sicra.core.gastos.ActividadDistribuible;
import mx.sicra.core.gastos.ActividadesServicio;
import mx.sicra.core.gastos.CabeceraGasto;
import mx.sicra.core.gastos.GastoActividad;
import mx.sicra.core.gastos.LoteConGasto;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.actividades.SelectorActividadesFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Gastos Distribuibles: cada gasto (concepto + fecha) lleva su costo (mano de obra, insumos y servicios), que se reparte
 * a los lotes en producción de esa fecha. Cabecera y costo se guardan JUNTOS con un solo «Guardar» (núcleo
 * {@link ActividadesServicio}: todo o nada). El costo de las órdenes de servicio de Maquinaria (folio M-) se ve aquí en
 * solo lectura y se cambia en Maquinaria.
 */
public class GastosDistribuiblesControlador {

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String TODOS = "Todos los conceptos";

    /** Lo capturado en la cabecera, para saber si hay cambios. */
    record Estado(LocalDate fecha, int idConcepto) {
    }

    @FXML private Label lblEmpresa;
    @FXML private DatePicker dpDesde;
    @FXML private DatePicker dpHasta;
    @FXML private ComboBox<String> cmbConcepto;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<ActividadDistribuible> tabla;
    @FXML private Label lblTitulo;
    @FXML private Button btnAbrirOrden;
    @FXML private Label lblFolio;
    @FXML private DatePicker dpFecha;
    @FXML private TextField txtConcepto;
    @FXML private Button btnConcepto;
    @FXML private Label lblMensaje;
    @FXML private Button btnRepartir;
    @FXML private Button btnReporte;
    @FXML private CapturaGastoFX captura;
    @FXML private BarraAccionesFX barra;

    private final ActividadesServicio servicio = new ActividadesServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    /** Hay un gasto en pantalla (nuevo o elegido). */
    private final BooleanProperty editando = new SimpleBooleanProperty();
    private final SimpleObjectProperty<ActividadDistribuible> actual = new SimpleObjectProperty<>();
    private final ReadOnlyBooleanWrapper cabeceraCambiada = new ReadOnlyBooleanWrapper();
    private final SimpleIntegerProperty idConcepto = new SimpleIntegerProperty();
    private final DecimalFormat dos = new DecimalFormat("#,##0.00");
    private final Button btnDescartar = new Button("Descartar");
    private Estado cargado = new Estado(null, 0);
    private OpcionesGastos opciones = OpcionesGastos.minimas(0);
    /** Al regresar la selección tras «Cancelar» no se vuelve a preguntar. */
    private boolean regresando;
    /** Gasto a mostrar cuando termine de cargar la lista (0 = ninguno). */
    private int pendiente;

    @FXML
    private void initialize() {
        int anio = LocalDate.now().getYear();
        dpDesde.setValue(LocalDate.of(anio, 1, 1));
        FormatosFX.hastaHoy(dpHasta);
        dpHasta.setValue(LocalDate.now());
        dpDesde.setPromptText("sin límite");
        dpHasta.setPromptText("sin límite");
        dpDesde.valueProperty().addListener((o, a, b) -> recargarSiPuede(() -> dpDesde.setValue(a)));
        dpHasta.valueProperty().addListener((o, a, b) -> recargarSiPuede(() -> dpHasta.setValue(a)));

        cmbConcepto.getItems().setAll(TODOS);
        cmbConcepto.setValue(TODOS);
        tabla.filtrarCon(txtBuscar.textProperty(), a -> a.folio() + " " + a.concepto() + " " + a.equipo());
        tabla.filtrarTambien(Bindings.createObjectBinding(() -> {
            String c = cmbConcepto.getValue();
            return c == null || TODOS.equals(c) ? (Predicate<ActividadDistribuible>) x -> true
                    : (Predicate<ActividadDistribuible>) x -> c.equals(x.concepto());
        }, cmbConcepto.valueProperty()));

        // Folio, Fecha, Total y Estado con tope: el ancho que sobra (lista más ancha o divisor movido) va a Concepto.
        var folio = tabla.columnaTexto("Folio", ActividadDistribuible::folio);
        folio.getStyleClass().add("alinear-centro");
        fija(folio, 70, 90);
        fija(tabla.columnaTexto("Fecha", a -> a.fecha() == null ? "" : FECHA.format(a.fecha())), 95, 105);
        tabla.columnaTexto("Concepto", ActividadDistribuible::concepto).setPrefWidth(320);
        fija(tabla.columnaDecimal("Total", ActividadDistribuible::total, 2), 100, 130);
        fija(pildora(tabla.columnaTexto("Estado", GastosDistribuiblesControlador::estado)), 115, 140);
        tabla.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tabla.setMensajeVacio("No hay gastos en el periodo");
        tabla.seleccionado().addListener((o, a, s) -> {
            if (regresando || s == null || (actual.get() != null && s.id() == actual.get().id())) {
                return;
            }
            if (sucio()) {
                DialogosFX.confirmar(tabla, "Cambios sin guardar", "El gasto en edición no se ha guardado. "
                        + "¿Descartar los cambios?", "Descartar", true, () -> abrir(s),
                        () -> regresar(() -> seleccionarEnLista(actual.get())));
            } else {
                abrir(s);
            }
        });
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            long sin = tabla.getDatos().stream().filter(ActividadDistribuible::sinRepartir).count();
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " gasto" : " gastos") + (sin == 0 ? "" : " · " + sin + " sin repartir");
        }, tabla.filasVisibles(), tabla.getDatos()));

        FormatosFX.hastaHoy(dpFecha);
        captura.setFechaPorOmision(dpFecha::getValue);
        dpFecha.valueProperty().addListener((o, a, b) -> revisar());
        idConcepto.addListener((o, a, b) -> revisar());

        var deMaquinaria = Bindings.createBooleanBinding(() -> actual.get() != null && actual.get().deMaquinaria(),
                actual);
        var puedeEditar = editando.and(deMaquinaria.not()).and(ocupado.not());
        dpFecha.disableProperty().bind(puedeEditar.not());
        btnConcepto.disableProperty().bind(puedeEditar.not());
        txtConcepto.disableProperty().bind(editando.not());
        captura.editableProperty().bind(puedeEditar);
        captura.disableProperty().bind(editando.not());
        btnAbrirOrden.visibleProperty().bind(deMaquinaria);
        btnAbrirOrden.managedProperty().bind(btnAbrirOrden.visibleProperty());
        btnAbrirOrden.disableProperty().bind(ocupado);
        var cambios = cabeceraCambiada.or(captura.cambiadoProperty());
        btnRepartir.disableProperty().bind(Bindings.createBooleanBinding(() -> actual.get() == null
                || !actual.get().sinRepartir() || actual.get().deMaquinaria() || actual.get().total() <= 0, actual).or(ocupado).or(cambios));
        btnRepartir.setTooltip(new javafx.scene.control.Tooltip(
                "Vuelve a repartir a los lotes de su fecha un gasto marcado «Sin repartir»"));
        btnReporte.disableProperty().bind(ocupado);

        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> !editando.get() ? "Sin gasto en edición"
                : actual.get() == null ? "Gasto nuevo (sin guardar)"
                : (actual.get().deMaquinaria() ? "Orden de servicio " : "Gasto ") + nombre(actual.get()),
                editando, actual));
        lblMensaje.textProperty().bind(Bindings.createStringBinding(() -> {
            ActividadDistribuible a = actual.get();
            if (a != null && a.deMaquinaria()) {
                return ActividadesServicio.avisoOrden(a);
            }
            if (a != null && a.sinRepartir()) {
                return a.total() > 0 ? "Sin repartir: sus $" + dos.format(a.total()) + " no llegan a ningún lote. "
                        + "Use «Repartir de nuevo» (o corrija y guarde)."
                        : "Sin repartir: tiene renglones con importe en cero. Capture la cantidad o el costo real y "
                        + "guarde, o elimine el gasto.";
            }
            return "Un solo «Guardar» graba el concepto, la fecha y el costo, y reparte el costo a los lotes en "
                    + "producción de esa fecha (por superficie).";
        }, actual));

        barra.getNuevo().setText("Nuevo gasto");
        barra.getBorrar().setText("Eliminar");
        btnDescartar.getStyleClass().add("button-outlined");
        btnDescartar.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        btnDescartar.setOnAction(e -> descartar());
        btnDescartar.disableProperty().bind(editando.not().or(ocupado)
                .or(cambios.not().and(actual.isNotNull())));
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnDescartar);
        barra.guardarHabilitadoProperty().bind(puedeEditar.and(cambios.or(actual.isNull())));
        barra.borrarHabilitadoProperty().bind(actual.isNotNull().and(deMaquinaria.not()).and(ocupado.not()));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
    }

    void configurar(OpcionesGastos op, int idGasto) {
        this.opciones = op;
        lblEmpresa.setText(op.razonSocial() == null || op.razonSocial().isBlank() ? ""
                : "Empresa: " + op.razonSocial());
        captura.configurar(op.idEmpresa(), op.idUsuario(), "gastos-distribuibles");
        btnReporte.setVisible(op.reporteLote() != null);
        btnReporte.setManaged(op.reporteLote() != null);
        if (idGasto > 0) {
            irA(idGasto);
        } else {
            cargar(0);
        }
    }

    /** Muestra el gasto indicado (p. ej. «Ir a corregir» de Salud de datos): abre el periodo si hace falta. */
    void irA(int idGasto) {
        Runnable ir = () -> {
            terminarEdicion();
            regresar(() -> {
                cmbConcepto.setValue(TODOS);
                txtBuscar.setText("");
            });
            cargar(idGasto);
        };
        if (sucio()) {
            DialogosFX.confirmar(tabla, "Cambios sin guardar", "El gasto en edición no se ha guardado. "
                    + "¿Descartar los cambios?", "Descartar", true, ir);
        } else {
            ir.run();
        }
    }

    boolean sucio() {
        return editando.get() && (cabeceraCambiada.get() || captura.cambiadoProperty().get()
                || actual.get() == null && !captura.gasto().vacio());
    }

    /** Al cerrar: si hay captura sin guardar, se confirma. */
    void antesDeCerrar(Runnable cerrar) {
        if (!sucio()) {
            cerrar.run();
            return;
        }
        DialogosFX.confirmar(tabla, "Cambios sin guardar", "El gasto no se ha guardado. ¿Cerrar de todos modos?",
                "Cerrar sin guardar", true, cerrar);
    }

    // ------------------------------------------------------------------ lista

    static String estado(ActividadDistribuible a) {
        if (a.deMaquinaria()) {
            return a.equipo().isEmpty() ? "Orden" : "Orden " + a.equipo();
        }
        return a.sinRepartir() ? "Sin repartir" : "";
    }

    static String nombre(ActividadDistribuible a) {
        return a.folio().isEmpty() ? "sin folio (" + (a.fecha() == null ? "" : FECHA.format(a.fecha())) + ")"
                : a.folio();
    }

    private static void fija(TableColumn<?, ?> col, double ancho, double maximo) {
        col.setPrefWidth(ancho);
        col.setMinWidth(ancho - 10);
        col.setMaxWidth(maximo);
    }

    /** Estado como píldora: «Sin repartir» en ámbar; «Orden …» neutra. */
    private static TableColumn<ActividadDistribuible, String> pildora(TableColumn<ActividadDistribuible, String> col) {
        col.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.getStyleClass().add("pildora-mtto");
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            }

            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                if (vacio || s == null || s.isEmpty()) {
                    setGraphic(null);
                    return;
                }
                lbl.setText(s);
                lbl.getStyleClass().removeAll("amarillo", "sin-datos");
                lbl.getStyleClass().add(s.startsWith("Sin") ? "amarillo" : "sin-datos");
                setGraphic(lbl);
            }
        });
        return col;
    }

    private void recargarSiPuede(Runnable deshacer) {
        if (regresando) {
            return;
        }
        if (sucio()) {
            DialogosFX.confirmar(tabla, "Cambios sin guardar", "El gasto en edición no se ha guardado. "
                    + "¿Descartar los cambios?", "Descartar", true, () -> cargar(0), () -> regresar(deshacer));
        } else {
            cargar(0);
        }
    }

    /** Lee los gastos del periodo; deja abierto {@code buscar} (0 = ninguno). */
    private void cargar(int buscar) {
        terminarEdicion();
        pendiente = buscar;
        LocalDate desde = dpDesde.getValue();
        LocalDate hasta = dpHasta.getValue();
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.actividades(opciones.idEmpresa(), desde, hasta), l -> {
            ocupado.set(false);
            String antes = cmbConcepto.getValue();
            regresar(() -> {
                cmbConcepto.getItems().setAll(TODOS);
                cmbConcepto.getItems().addAll(l.stream().map(ActividadDistribuible::concepto).distinct().sorted()
                        .toList());
                cmbConcepto.setValue(cmbConcepto.getItems().contains(antes) ? antes : TODOS);
            });
            tabla.setDatos(l);
            int p = pendiente;
            pendiente = 0;
            if (p != 0 && !tabla.seleccionar(a -> a.id() == p)) {
                if (desde != null || hasta != null) {
                    regresar(() -> {             // quedó fuera del periodo: se abre el periodo y se busca de nuevo
                        dpDesde.setValue(null);
                        dpHasta.setValue(null);
                    });
                    cargar(p);
                } else {
                    DialogosFX.notificar(tabla, "El gasto ya no existe");
                }
            }
        }, error -> {
            ocupado.set(false);
            pendiente = 0;
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tabla, "Periodo", n.getMessage());
            } else {
                DialogosFX.fallo(tabla, "cargar los gastos", error);
            }
        });
    }

    /** Muestra un gasto guardado: cabecera y costo (releído, por si cambió). */
    private void abrir(ActividadDistribuible s) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.actividad(s.id()).orElse(s), a -> {
            ocupado.set(false);
            actual.set(a);
            editando.set(true);
            lblFolio.setText(a.folio().isEmpty() ? "sin folio" : a.folio());
            dpFecha.setValue(a.fecha());
            txtConcepto.setText(a.concepto());
            idConcepto.set(a.idActividad());
            captura.mostrar(a.gasto());
            cargado = estado();
            revisar();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "abrir el gasto", error);
        });
    }

    private Estado estado() {
        return new Estado(dpFecha.getValue(), idConcepto.get());
    }

    private void revisar() {
        cabeceraCambiada.set(editando.get() && actual.get() != null && !Objects.equals(estado(), cargado));
    }

    private void terminarEdicion() {
        actual.set(null);
        editando.set(false);
        lblFolio.setText("");
        dpFecha.setValue(null);
        txtConcepto.setText("");
        idConcepto.set(0);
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

    private void seleccionarEnLista(ActividadDistribuible a) {
        if (a == null) {
            tabla.getSelectionModel().clearSelection();
        } else {
            tabla.seleccionar(x -> x.id() == a.id());
        }
    }

    // ------------------------------------------------------------------ acciones

    /** «Nuevo gasto»: primero el concepto (selector de actividades distribuibles), luego fecha y costo. */
    private void nuevo() {
        Runnable abrirNuevo = () -> elegir(0, a -> {
            regresar(() -> tabla.getSelectionModel().clearSelection());
            terminarEdicion();
            editando.set(true);
            lblFolio.setText("se asigna al guardar");
            dpFecha.setValue(LocalDate.now());
            txtConcepto.setText(a.nombre());
            idConcepto.set(a.id());
            cargado = estado();
            revisar();
            Platform.runLater(dpFecha::requestFocus);
        });
        if (sucio()) {
            DialogosFX.confirmar(tabla, "Cambios sin guardar", "El gasto en edición no se ha guardado. "
                    + "¿Descartar los cambios?", "Descartar", true, abrirNuevo);
        } else {
            abrirNuevo.run();
        }
    }

    @FXML
    private void elegirConcepto() {
        elegir(idConcepto.get(), a -> {
            txtConcepto.setText(a.nombre());
            idConcepto.set(a.id());
        });
    }

    /** Selector de actividades distribuibles (ventana JavaFX modal, se abre desde el hilo de Swing). */
    private void elegir(int idActual, java.util.function.Consumer<mx.sicra.core.actividades.Actividad> alElegir) {
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> {
            var r = SelectorActividadesFX.seleccionar(v, TemaFX.tema(), AlcanceActividades.DISTRIBUIBLES,
                    "gastos-distribuibles", opciones.idUsuario(), idActual);
            Platform.runLater(() -> r.ifPresent(alElegir));
        }));
    }

    private void descartar() {
        ActividadDistribuible a = actual.get();
        if (a == null) {
            terminarEdicion();
        } else {
            abrir(a);
        }
    }

    private void guardar() {
        if (!barra.guardarHabilitadoProperty().get() || !captura.confirmarEdicion()) {
            return;
        }
        ActividadDistribuible antes = actual.get();
        CabeceraGasto c = new CabeceraGasto(dpFecha.getValue(), idConcepto.get());
        GastoActividad g = captura.gasto();
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            var r = servicio.guardar(opciones.idEmpresa(), antes == null ? 0 : antes.id(), c, g, LocalDate.now());
            auditar(r.nueva() ? "INSERT" : "UPDATE", r.actividad().id());
            return r;
        }, r -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, (r.nueva() ? "Gasto guardado: " : "Gasto actualizado: ")
                    + nombre(r.actividad()) + " · $" + dos.format(r.actividad().total()) + " repartido a los lotes");
            CapturaGastoFX.avisarDias(tabla, r.avisos());
            alGuardado(r.actividad());
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tabla, "Gasto distribuible", n.getMessage());
            } else {
                DialogosFX.fallo(tabla, "guardar el gasto", error);
            }
        });
    }

    /** Tras guardar o repartir: si la fecha quedó fuera del periodo, se abre el periodo para seguir viéndolo. */
    private void alGuardado(ActividadDistribuible a) {
        regresar(() -> {
            if (dpDesde.getValue() != null && a.fecha() != null && a.fecha().isBefore(dpDesde.getValue())) {
                dpDesde.setValue(a.fecha());
            }
            if (dpHasta.getValue() != null && a.fecha() != null && a.fecha().isAfter(dpHasta.getValue())) {
                dpHasta.setValue(a.fecha());
            }
            cmbConcepto.setValue(TODOS);
        });
        cargar(a.id());
    }

    @FXML
    private void repartirDeNuevo() {
        ActividadDistribuible a = actual.get();
        if (a == null || sucio()) {
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            var r = servicio.repartirDeNuevo(opciones.idEmpresa(), a.id());
            auditar("UPDATE", a.id());
            return r;
        }, r -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, "Gasto " + nombre(r.actividad()) + " repartido a los lotes");
            CapturaGastoFX.avisarDias(tabla, r.avisos());
            alGuardado(r.actividad());
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tabla, "Repartir de nuevo", n.getMessage()
                        + "\n\nCorrija la captura y pulse «Guardar».");
            } else {
                DialogosFX.fallo(tabla, "repartir el gasto", error);
            }
        });
    }

    private void eliminar() {
        ActividadDistribuible a = actual.get();
        if (a == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar gasto", "¿Eliminar el gasto " + nombre(a) + " (" + a.concepto()
                + ") con su costo ($" + dos.format(a.total()) + ")?\n\nSe borran su mano de obra, insumos y servicios, "
                + "y el costo se quita de los lotes.", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        ActividadDistribuible x = servicio.eliminar(a.id());
                        auditar("DELETE", x.id());
                        return x;
                    }, x -> {
                        ocupado.set(false);
                        DialogosFX.notificar(tabla, "Gasto eliminado: " + nombre(x));
                        cargar(0);
                    }, error -> {
                        ocupado.set(false);
                        if (error instanceof ErrorNegocio n) {
                            DialogosFX.avisar(tabla, "Eliminar gasto", n.getMessage());
                        } else {
                            DialogosFX.fallo(tabla, "eliminar el gasto", error);
                        }
                    });
                });
    }

    /** El costo de una orden de servicio se cambia en Maquinaria (Pineapple abre la pantalla en la orden). */
    @FXML
    private void abrirOrden() {
        ActividadDistribuible a = actual.get();
        if (a == null || !a.deMaquinaria()) {
            return;
        }
        if (opciones.abrirOrden() == null || a.idMaquinaria() == null) {
            DialogosFX.informar(tabla, "Orden de servicio", ActividadesServicio.avisoOrden(a));
            return;
        }
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(
                () -> opciones.abrirOrden().abrir(v, a.idMaquinaria(), a.id())));
    }

    /** Elegir un lote con gastos y pedir a Pineapple su reporte de detalle por fecha. */
    @FXML
    private void reportePorLote() {
        if (opciones.reporteLote() == null) {
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.lotesConGastos(opciones.idEmpresa()), lotes -> {
            ocupado.set(false);
            if (lotes.isEmpty()) {
                DialogosFX.informar(tabla, "Reporte por lote", "Todavía no hay gastos repartidos a ningún lote.");
                return;
            }
            ComboBox<LoteConGasto> cmb = new ComboBox<>();
            cmb.getItems().setAll(lotes);
            cmb.setMaxWidth(Double.MAX_VALUE);
            cmb.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(LoteConGasto l) { return l == null ? "" : l.nombre(); }
                @Override public LoteConGasto fromString(String s) { return null; }
            });
            Label ayuda = new Label("Detalle por fecha de los gastos distribuibles que recibió el lote.");
            ayuda.getStyleClass().add("text-muted");
            ayuda.setWrapText(true);
            VBox campos = new VBox(8, new Label("Lote"), cmb, ayuda);
            DialogosFX.formulario(tabla, "Reporte por lote", campos, "Generar", cmb.valueProperty().isNotNull(),
                    () -> {
                        LoteConGasto l = cmb.getValue();
                        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(
                                () -> opciones.reporteLote().mostrar(v, l.idLote(), l.nombre())));
                    });
            Platform.runLater(cmb::requestFocus);
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "leer los lotes con gastos", error);
        });
    }

    private void auditar(String operacion, int id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar("actividades_distribuibles", operacion, id);
        }
    }

    /** Para las pruebas: lo que se ve en la lista. */
    List<ActividadDistribuible> visibles() {
        return List.copyOf(tabla.getItems());
    }
}
