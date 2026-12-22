package mx.sicra.fx.insumos;

import java.awt.BasicStroke;
import java.awt.geom.Ellipse2D;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import mx.sicra.core.insumos.precios.InsumoConPrecio;
import mx.sicra.core.insumos.precios.PrecioRegistrado;
import mx.sicra.core.insumos.precios.PreciosServicio;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.GraficaFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.tema.TemaGraficas;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYStepRenderer;
import org.jfree.data.time.Day;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Precios de insumos (PLAN_MIGRACION_JAVAFX «Diseño de Precios de insumos»): lista de insumos activos con su último
 * precio | historial del insumo, gráfica del precio en el tiempo y captura. Las reglas (sin dos precios en la misma
 * fecha, en uso solo el importe, borrar solo sin uso, mezclas de solo lectura) están en {@link PreciosServicio}; aquí
 * solo se adelantan los avisos. Lo abre {@link PreciosFX}.
 */
public class PreciosControlador {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String REPETIDA = "Fecha repetida";

    @FXML private atlantafx.base.controls.CustomTextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<InsumoConPrecio> tabla;
    @FXML private SplitPane split;
    @FXML private Label lblTitulo;
    @FXML private Label lblNota;
    @FXML private TablaFX<PrecioRegistrado> historial;
    @FXML private StackPane contenedorGrafica;
    @FXML private Label lblModo;
    @FXML private DatePicker dpFecha;
    @FXML private TextField txtPrecio;
    @FXML private Label lblAviso;
    @FXML private BarraAccionesFX barra;
    @FXML private javafx.scene.control.Button btnImprimir;

    private final PreciosServicio servicio = new PreciosServicio();
    private final GraficaFX grafica = new GraficaFX();
    private final Label sinDatos = new Label("Sin precios registrados");
    private final ObjectProperty<InsumoConPrecio> insumo = new SimpleObjectProperty<>();
    /** Precio que se corrige; {@code null} = alta de un precio nuevo. */
    private final ObjectProperty<PrecioRegistrado> editando = new SimpleObjectProperty<>();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private List<PrecioRegistrado> precios = List.of();
    private List<PrecioRegistrado> mostrados = List.of();

    /** Estilo de la gráfica, a elección del usuario (se recuerda). */
    enum EstiloGrafica {
        LINEA("Línea"), BARRAS("Barras"), ESCALONES("Escalones");

        final String texto;

        EstiloGrafica(String texto) {
            this.texto = texto;
        }
    }

    private static final java.util.prefs.Preferences RECUERDO =
            java.util.prefs.Preferences.userRoot().node("mx/sicra/fx/insumos");
    private EstiloGrafica estilo = leerEstilo();
    private OpcionesPrecios opciones = OpcionesPrecios.minimas();
    private int pendiente;
    private boolean regresando;
    private boolean llenando;

    /** Llamar justo después de cargar el FXML. */
    void configurar(OpcionesPrecios op) {
        this.opciones = op;
        btnImprimir.setVisible(op.imprimir() != null);
        btnImprimir.setManaged(op.imprimir() != null);
        cargar(op.idInsumo());
    }

    /** Muestra un insumo (p. ej. «Ir a corregir» con la ventana ya abierta). */
    void irA(int idInsumo) {
        if (idInsumo <= 0) {
            return;
        }
        txtBuscar.clear();
        if (!tabla.seleccionar(f -> f.id() == idInsumo)) {
            pendiente = idInsumo;
            cargar(idInsumo);
        }
    }

    /** Al cerrar la ventana: con una captura sin guardar, pregunta. */
    void antesDeCerrar(Runnable cerrar) {
        if (sucio.get()) {
            DialogosFX.confirmar(tabla, "Precio sin guardar", "El precio capturado no se ha guardado. ¿Cerrar de todos "
                    + "modos?", "Cerrar sin guardar", true, cerrar);
        } else {
            cerrar.run();
        }
    }

    @FXML
    private void initialize() {
        // ---- Lista de insumos
        var id = tabla.columnaTexto("ID", f -> String.valueOf(f.id()));
        id.setComparator(Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(60);
        tabla.columnaTexto("Nombre", InsumoConPrecio::nombre).setPrefWidth(200);
        tabla.columnaTexto("Marca", InsumoConPrecio::marca).setPrefWidth(95);
        tabla.columnaTexto("Unidad", InsumoConPrecio::unidad).setPrefWidth(70);
        var ultimo = tabla.columnaTexto("Último precio", f -> f.ultimoPrecio() == null ? "" : dinero(f.ultimoPrecio()));
        ultimo.setComparator(Comparator.comparingDouble(PreciosControlador::numero));
        ultimo.getStyleClass().add("alinear-derecha");
        ultimo.setPrefWidth(110);
        columnaFecha(tabla.columnaTexto("Fecha", f -> f.ultimaFecha() == null ? "" : FECHA.format(f.ultimaFecha())));
        marcarRepetida(tabla.columnaTexto("Estado", PreciosControlador::estado)).setPrefWidth(125);
        tabla.setFilaAtenuada(InsumoConPrecio::mezcla);
        FontIcon limpiar = new FontIcon("mdi2c-close-circle");
        limpiar.getStyleClass().add("icono-limpiar");
        javafx.scene.control.Tooltip.install(limpiar, new javafx.scene.control.Tooltip("Limpiar búsqueda"));
        limpiar.setCursor(javafx.scene.Cursor.HAND);
        limpiar.visibleProperty().bind(txtBuscar.textProperty().isNotEmpty());
        limpiar.setOnMouseClicked(e -> {
            txtBuscar.clear();
            txtBuscar.requestFocus();
        });
        txtBuscar.setRight(limpiar);
        tabla.filtrarCon(txtBuscar.textProperty(), f -> f.id() + " " + f.nombre() + " " + f.marca() + " " + estado(f));
        tabla.setMensajeVacio("Cargando insumos…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int k = tabla.filasVisibles().get();
            return k + (k == 1 ? " insumo" : " insumos");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, f) -> alCambiarInsumo(antes, f));
        tabla.setAlActivar(f -> txtPrecio.requestFocus());
        DivisorFX.recordar(split, "precios-insumos", 0.5);

        // ---- Historial del insumo
        columnaFecha(historial.columnaTexto("Fecha", p -> FECHA.format(p.fecha())));
        var precio = historial.columnaTexto("Precio", p -> dinero(p.precio()));
        precio.setComparator(Comparator.comparingDouble(PreciosControlador::numero));
        precio.getStyleClass().add("alinear-derecha");
        precio.setPrefWidth(110);
        var usos = historial.columnaTexto("En uso", p -> p.usos() == 0 ? "—" : String.valueOf(p.usos()));
        usos.getStyleClass().add("alinear-derecha");
        usos.setPrefWidth(75);
        marcarRepetida(historial.columnaTexto("Estado", p -> p.repetido() ? REPETIDA : "")).setPrefWidth(120);
        historial.setMensajeVacio("Sin precios registrados");
        historial.seleccionado().addListener((o, a, p) -> {
            if (!regresando && p != null) {
                editar(p);
            }
        });
        contenedorGrafica.getChildren().setAll(grafica, sinDatos);
        selectorEstilo();
        sinDatos.getStyleClass().add("text-muted");

        // ---- Captura
        FormatosFX.aplicar(txtPrecio, FormatosFX.decimal(4, false));
        lblNota.managedProperty().bind(lblNota.textProperty().isNotEmpty());
        lblNota.visibleProperty().bind(lblNota.managedProperty());
        lblAviso.managedProperty().bind(lblAviso.textProperty().isNotEmpty());
        lblAviso.visibleProperty().bind(lblAviso.managedProperty());
        txtPrecio.textProperty().addListener((o, a, b) -> revisar());
        dpFecha.valueProperty().addListener((o, a, b) -> revisar());

        var esMezcla = Bindings.createBooleanBinding(() -> insumo.get() != null && insumo.get().mezcla(), insumo);
        dpFecha.disableProperty().bind(insumo.isNull().or(esMezcla).or(ocupado).or(Bindings.createBooleanBinding(
                () -> editando.get() != null && editando.get().enUso(), editando)));
        txtPrecio.disableProperty().bind(insumo.isNull().or(esMezcla).or(ocupado));

        barra.getNuevo().setText("Precio nuevo");
        barra.getBorrar().setText("Borrar precio");
        barra.nuevoHabilitadoProperty().bind(insumo.isNotNull().and(esMezcla.not()).and(ocupado.not()));
        barra.borrarHabilitadoProperty().bind(Bindings.createBooleanBinding(() -> editando.get() != null
                && !editando.get().enUso() && !ocupado.get() && !esMezcla.get(), editando, ocupado, esMezcla));
        barra.guardarHabilitadoProperty().bind(sucio.and(lblAviso.textProperty().isEmpty()).and(ocupado.not()));
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);
        btnImprimir.disableProperty().bind(insumo.isNull().or(ocupado).or(Bindings.isEmpty(historial.getItems())));
        mostrarInsumo(null);
    }

    // ------------------------------------------------------------------ cargar

    private void cargar(int idSeleccionar) {
        ocupado.set(true);
        TareaFX.ejecutar(servicio::insumos, lista -> {
            ocupado.set(false);
            InsumoConPrecio antes = insumo.get();
            regresando = true;
            tabla.setDatos(lista);
            regresando = false;
            tabla.setMensajeVacio(lista.isEmpty() ? "No hay insumos activos" : "Ningún insumo coincide con la búsqueda");
            int quiero = pendiente > 0 ? pendiente : idSeleccionar > 0 ? idSeleccionar : antes == null ? 0 : antes.id();
            pendiente = 0;
            if (quiero > 0 && !tabla.seleccionar(f -> f.id() == quiero)) {
                DialogosFX.avisar(tabla, "Precios de insumos", "El insumo " + quiero + " no está activo (está dado de "
                        + "baja o no existe).");
            }
            Platform.runLater(txtBuscar::requestFocus);
        }, error -> {
            ocupado.set(false);
            tabla.setMensajeVacio("No se pudieron cargar los insumos");
            DialogosFX.fallo(tabla, "cargar los insumos", error);
        });
    }

    private void alCambiarInsumo(InsumoConPrecio antes, InsumoConPrecio f) {
        if (regresando) {
            // Recarga de la lista: mismo insumo con datos nuevos (último precio, repetidos).
            if (f != null && insumo.get() != null && f.id() == insumo.get().id()) {
                insumo.set(f);
                return;
            }
        }
        if (f != null && insumo.get() != null && f.id() == insumo.get().id()) {
            insumo.set(f);
            return;
        }
        if (sucio.get() && antes != null) {
            DialogosFX.confirmar(tabla, "Precio sin guardar", "El precio capturado de «" + antes.nombre() + "» no se "
                    + "ha guardado. ¿Descartarlo?", "Descartar", true, () -> mostrarInsumo(f), () -> {
                        regresando = true;
                        tabla.seleccionar(x -> x.id() == antes.id());
                        regresando = false;
                    });
            return;
        }
        mostrarInsumo(f);
    }

    private void mostrarInsumo(InsumoConPrecio f) {
        insumo.set(f);
        precios = List.of();
        regresando = true;
        historial.setDatos(List.of());
        regresando = false;
        lblTitulo.setText(f == null ? "Seleccione un insumo" : f.nombre() + (f.marca().isEmpty() ? "" : " · "
                + f.marca()) + (f.unidad().isEmpty() ? "" : "   (precio por " + f.unidad() + ")"));
        lblNota.setText(nota(f, List.of()));
        dibujar(List.of());
        nuevo();
        if (f != null) {
            cargarPrecios(f.id(), 0);
        }
    }

    private void cargarPrecios(int idInsumo, int idSeleccionar) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.precios(idInsumo), l -> {
            ocupado.set(false);
            if (insumo.get() == null || insumo.get().id() != idInsumo) {
                return;   // ya se eligió otro insumo
            }
            precios = l;
            regresando = true;
            historial.setDatos(l);
            regresando = false;
            lblNota.setText(nota(insumo.get(), l));
            dibujar(l);
            if (idSeleccionar > 0 && historial.seleccionar(p -> p.id() == idSeleccionar)) {
                editar(historial.seleccionado().get());
            } else {
                nuevo();
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar los precios", error);
        });
    }

    // ------------------------------------------------------------------ captura

    private void nuevo() {
        editando.set(null);
        regresando = true;
        historial.getSelectionModel().clearSelection();
        regresando = false;
        llenando = true;
        dpFecha.setValue(LocalDate.now());
        txtPrecio.clear();
        llenando = false;
        InsumoConPrecio f = insumo.get();
        lblModo.setText(f == null ? "" : f.mezcla() ? "Mezcla: su precio se calcula con el de sus componentes."
                : "Precio nuevo");
        revisar();
        sucio.set(false);
        if (f != null && !f.mezcla()) {
            Platform.runLater(txtPrecio::requestFocus);
        }
    }

    private void editar(PrecioRegistrado p) {
        editando.set(p);
        llenando = true;
        dpFecha.setValue(p.fecha());
        txtPrecio.setText(plano(p.precio()));
        llenando = false;
        lblModo.setText(insumo.get() != null && insumo.get().mezcla() ? "Mezcla: su precio se calcula con el de sus "
                + "componentes." : "Corrigiendo el precio del " + FECHA.format(p.fecha()) + (p.enUso()
                ? " — en uso en " + PreciosServicio.usos(p.usos()) + ": solo se corrige el importe" : ""));
        sucio.set(false);
        revisar();
    }

    /** Adelanta los avisos de la regla (el servicio vuelve a revisar al guardar). */
    private void revisar() {
        if (llenando) {
            return;
        }
        InsumoConPrecio f = insumo.get();
        PrecioRegistrado e = editando.get();
        LocalDate fecha = dpFecha.getValue();
        String aviso = "";
        if (f != null && !f.mezcla()) {
            if (fecha == null) {
                aviso = "Indique la fecha del precio.";
            } else if (e == null || !fecha.equals(e.fecha())) {
                Optional<PrecioRegistrado> ya = precios.stream()
                        .filter(p -> p.fecha().equals(fecha) && (e == null || p.id() != e.id())).findFirst();
                if (ya.isPresent()) {
                    aviso = "Ya hay un precio el " + FECHA.format(fecha) + " (" + dinero(ya.get().precio()) + "): no "
                            + "se registran dos precios en la misma fecha. Si ese importe está mal, selecciónelo en el "
                            + "historial y corríjalo.";
                }
            }
            BigDecimal v = FormatosFX.leerDecimal(txtPrecio.getText());
            if (aviso.isEmpty() && !txtPrecio.getText().isBlank() && (v == null || v.signum() <= 0)) {
                aviso = "El precio debe ser mayor que cero.";
            }
        }
        lblAviso.setText(aviso);
        BigDecimal v = FormatosFX.leerDecimal(txtPrecio.getText());
        boolean cambio = f != null && !f.mezcla() && v != null && v.signum() > 0 && (e == null
                || v.doubleValue() != e.precio() || !Objects.equals(fecha, e.fecha()));
        sucio.set(cambio);
    }

    private void guardar() {
        InsumoConPrecio f = insumo.get();
        PrecioRegistrado e = editando.get();
        BigDecimal v = FormatosFX.leerDecimal(txtPrecio.getText());
        LocalDate fecha = dpFecha.getValue();
        if (f == null || v == null || !lblAviso.getText().isEmpty()) {
            return;
        }
        double precio = v.doubleValue();
        if (e != null && e.enUso() && precio != e.precio()) {
            DialogosFX.confirmar(tabla, "Corregir un precio en uso", "Este precio ya se usó en "
                    + PreciosServicio.usos(e.usos()) + ". Al corregir el importe de " + dinero(e.precio()) + " a "
                    + dinero(precio) + " cambia el costo de esos registros.\n\nSi el precio cambió a partir de una "
                    + "fecha (no es un error de captura), cancele y capture un precio nuevo con su fecha.",
                    "Corregir importe", true, () -> escribir(f, e, fecha, precio));
            return;
        }
        escribir(f, e, fecha, precio);
    }

    private void escribir(InsumoConPrecio f, PrecioRegistrado e, LocalDate fecha, double precio) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            PreciosServicio.Guardado g = e == null ? servicio.alta(f.id(), fecha, precio)
                    : servicio.corregir(e.id(), fecha, precio);
            auditar(e == null ? "INSERT" : "UPDATE", g.idPrecio());
            return g;
        }, g -> {
            ocupado.set(false);
            sucio.set(false);
            DialogosFX.notificar(tabla, (e == null ? "Precio guardado" : "Precio corregido")
                    + (g.mezclasActualizadas() > 0 ? "; " + g.mezclasActualizadas() + (g.mezclasActualizadas() == 1
                    ? " mezcla recalculada" : " mezclas recalculadas") : ""));
            cargarPrecios(f.id(), 0);
            cargar(0);   // último precio y repetidos en la lista
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tabla, "Precios de insumos", n.getMessage());
            } else {
                DialogosFX.fallo(tabla, "guardar el precio", error);
            }
        });
    }

    private void borrar() {
        InsumoConPrecio f = insumo.get();
        PrecioRegistrado e = editando.get();
        if (f == null || e == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Borrar precio", "¿Borrar el precio de " + dinero(e.precio()) + " del "
                + FECHA.format(e.fecha()) + " de «" + f.nombre() + "»? No lo usa ningún registro.", "Borrar", true,
                () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        int mezclas = servicio.borrar(e.id());
                        auditar("DELETE", e.id());
                        return mezclas;
                    }, m -> {
                        ocupado.set(false);
                        sucio.set(false);
                        DialogosFX.notificar(tabla, "Precio borrado" + (m > 0 ? "; " + m + (m == 1
                                ? " mezcla recalculada" : " mezclas recalculadas") : ""));
                        cargarPrecios(f.id(), 0);
                        cargar(0);
                    }, error -> {
                        ocupado.set(false);
                        if (error instanceof ErrorNegocio n) {
                            DialogosFX.avisar(tabla, "Precios de insumos", n.getMessage());
                        } else {
                            DialogosFX.fallo(tabla, "borrar el precio", error);
                        }
                    });
                });
    }

    /** PDF del historial (insumo, gráfica en el estilo elegido —en claro— y tabla), en el visor de SiCRA. */
    @FXML
    private void imprimir() {
        InsumoConPrecio f = insumo.get();
        List<PrecioRegistrado> l = precios;
        if (f == null || l.isEmpty() || opciones.imprimir() == null) {
            return;
        }
        JFreeChart g = construirGrafica(l, false);
        mx.sicra.fx.base.VentanaFX.de(tabla).ifPresent(w -> javax.swing.SwingUtilities.invokeLater(
                () -> opciones.imprimir().imprimir(w, f, l, g)));
    }

    private void auditar(String operacion, int idPrecio) {
        if (opciones.auditar() != null) {
            try {
                opciones.auditar().accept(operacion, idPrecio);
            } catch (RuntimeException ignorada) {
                // la auditoría no debe impedir el guardado
            }
        }
    }

    // ------------------------------------------------------------------ gráfica

    private void dibujar(List<PrecioRegistrado> l) {
        mostrados = l;
        sinDatos.setVisible(l.isEmpty());
        grafica.setVisible(!l.isEmpty());
        grafica.setGrafica(construirGrafica(l, mx.sicra.fx.tema.TemaFX.esOscuro()));
    }

    /**
     * La gráfica del historial en el estilo elegido (una sola construcción para la pantalla y la impresión, que la
     * pide en tema claro); {@code null} sin precios.
     */
    JFreeChart construirGrafica(List<PrecioRegistrado> l, boolean oscuro) {
        if (l.isEmpty()) {
            return null;
        }
        // Con dos precios el mismo día (repetidos) queda el último registrado, el que toman los costos.
        java.util.TreeMap<LocalDate, Double> porFecha = new java.util.TreeMap<>();
        for (PrecioRegistrado p : l) {
            porFecha.putIfAbsent(p.fecha(), p.precio());   // l viene del más reciente (id mayor) al más antiguo
        }
        String unidad = "$ por " + (insumo.get() == null || insumo.get().unidad().isEmpty() ? "unidad"
                : insumo.get().unidad());
        NumberFormat formato = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
        formato.setMinimumFractionDigits(2);
        formato.setMaximumFractionDigits(4);
        return switch (estilo) {
            case BARRAS -> barras(porFecha, unidad, formato, oscuro);
            case LINEA, ESCALONES -> temporal(porFecha, unidad, formato, oscuro);
        };
    }

    /** Línea con puntos, o escalones con área (cada precio vale desde su fecha hasta el siguiente). */
    private JFreeChart temporal(java.util.TreeMap<LocalDate, Double> porFecha, String unidad, NumberFormat formato,
            boolean oscuro) {
        TimeSeries serie = new TimeSeries("Precio");
        porFecha.forEach((f, v) -> serie.add(new Day(java.util.Date.from(f.atStartOfDay(ZoneId.systemDefault())
                .toInstant())), v));
        DateAxis x = new DateAxis();
        x.setDateFormatOverride(new SimpleDateFormat("dd/MM/yy"));
        NumberAxis y = new NumberAxis(unidad);
        y.setAutoRangeIncludesZero(estilo == EstiloGrafica.ESCALONES);
        y.setNumberFormatOverride(formato);
        y.setUpperMargin(0.15);   // espacio para el importe del punto más alto
        x.setUpperMargin(0.04);
        x.setLowerMargin(0.04);
        TimeSeriesCollection datos = new TimeSeriesCollection(serie);
        XYPlot plot = new XYPlot(datos, x, y, null);
        java.awt.Shape punto = new Ellipse2D.Double(-4, -4, 8, 8);
        if (estilo == EstiloGrafica.LINEA) {
            org.jfree.chart.renderer.xy.XYLineAndShapeRenderer r =
                    new org.jfree.chart.renderer.xy.XYLineAndShapeRenderer(true, true);
            r.setSeriesShape(0, punto);
            r.setSeriesStroke(0, new BasicStroke(2f));
            r.setBaseToolTipGenerator(globoXY(formato));
            etiquetas(r, formato, porFecha.size(), oscuro);
            plot.setRenderer(r);
        } else {
            // Área suave en escalones + la línea y los puntos encima.
            org.jfree.chart.renderer.xy.XYStepAreaRenderer area = new org.jfree.chart.renderer.xy.XYStepAreaRenderer(
                    org.jfree.chart.renderer.xy.XYStepAreaRenderer.AREA);
            XYStepRenderer linea = new XYStepRenderer();
            linea.setSeriesStroke(0, new BasicStroke(2f));
            org.jfree.chart.renderer.xy.XYLineAndShapeRenderer puntos =
                    new org.jfree.chart.renderer.xy.XYLineAndShapeRenderer(false, true);
            puntos.setSeriesShape(0, punto);
            puntos.setBaseToolTipGenerator(globoXY(formato));
            plot.setDataset(1, datos);
            plot.setDataset(2, datos);
            plot.setRenderer(0, puntos);
            plot.setRenderer(1, linea);
            plot.setRenderer(2, area);
            etiquetas(puntos, formato, porFecha.size(), oscuro);
        }
        JFreeChart g = new JFreeChart(null, JFreeChart.DEFAULT_TITLE_FONT, plot, false);
        TemaGraficas.aplicar(g, oscuro);
        java.awt.Color color = TemaGraficas.awt(mx.sicra.core.tema.PaletaSiCRA.serie(0));
        for (int i = 0; i < plot.getRendererCount(); i++) {
            plot.getRenderer(i).setSeriesPaint(0, color);
        }
        if (estilo == EstiloGrafica.ESCALONES) {
            plot.getRenderer(2).setSeriesPaint(0, new java.awt.Color(color.getRed(), color.getGreen(), color.getBlue(),
                    50));
        }
        return g;
    }

    /** Una barra por precio registrado (las fechas a la misma distancia), con su importe encima. */
    private JFreeChart barras(java.util.TreeMap<LocalDate, Double> porFecha, String unidad, NumberFormat formato,
            boolean oscuro) {
        org.jfree.data.category.DefaultCategoryDataset datos = new org.jfree.data.category.DefaultCategoryDataset();
        porFecha.forEach((f, v) -> datos.addValue(v, "Precio", FECHA.format(f)));
        JFreeChart g = org.jfree.chart.ChartFactory.createBarChart(null, null, unidad, datos);
        g.removeLegend();
        TemaGraficas.aplicar(g, oscuro);
        var plot = g.getCategoryPlot();
        NumberAxis y = (NumberAxis) plot.getRangeAxis();
        y.setNumberFormatOverride(formato);
        y.setUpperMargin(0.15);
        y.setLabelFont(new NumberAxis().getLabelFont());   // como en línea y escalones
        var r = (org.jfree.chart.renderer.category.BarRenderer) plot.getRenderer();
        r.setMaximumBarWidth(0.12);
        r.setBaseToolTipGenerator(new org.jfree.chart.labels.StandardCategoryToolTipGenerator("{1}  ·  ${2}",
                formato));
        r.setBaseItemLabelGenerator(new org.jfree.chart.labels.StandardCategoryItemLabelGenerator("{2}", formato));
        r.setBaseItemLabelsVisible(true);
        r.setBaseItemLabelPaint(plot.getRangeAxis().getTickLabelPaint());
        if (porFecha.size() > 8) {
            plot.getDomainAxis().setCategoryLabelPositions(org.jfree.chart.axis.CategoryLabelPositions.UP_45);
        }
        return g;
    }

    /** Globo al pasar el mouse por un punto: «04/11/2026  ·  $21.80». */
    private static org.jfree.chart.labels.StandardXYToolTipGenerator globoXY(NumberFormat formato) {
        return new org.jfree.chart.labels.StandardXYToolTipGenerator("{1}  ·  ${2}",
                new SimpleDateFormat("dd/MM/yyyy"), formato);
    }

    /** Importe junto a cada punto (si no son demasiados). */
    private static void etiquetas(org.jfree.chart.renderer.xy.XYLineAndShapeRenderer r, NumberFormat formato,
            int puntos, boolean oscuro) {
        if (puntos <= 12) {
            r.setBaseItemLabelGenerator(new org.jfree.chart.labels.StandardXYItemLabelGenerator("{2}",
                    new SimpleDateFormat("dd/MM/yy"), formato));
            r.setBaseItemLabelsVisible(true);
            r.setBaseItemLabelPaint(TemaGraficas.awt(oscuro ? mx.sicra.core.tema.PaletaSiCRA.GRIS_CLARO : mx.sicra.core.tema.PaletaSiCRA.TEXTO));
        }
    }

    private static EstiloGrafica leerEstilo() {
        try {
            return EstiloGrafica.valueOf(RECUERDO.get("precios.grafica", EstiloGrafica.LINEA.name()));
        } catch (IllegalArgumentException e) {
            return EstiloGrafica.LINEA;
        }
    }

    /** Botones «Línea | Barras | Escalones» arriba de la gráfica. */
    private void selectorEstilo() {
        javafx.scene.control.ToggleGroup grupo = new javafx.scene.control.ToggleGroup();
        javafx.scene.layout.HBox caja = new javafx.scene.layout.HBox();
        caja.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        Label titulo = new Label("Precio en el tiempo");
        titulo.getStyleClass().add("text-bold");
        javafx.scene.layout.Region hueco = new javafx.scene.layout.Region();
        javafx.scene.layout.HBox.setHgrow(hueco, javafx.scene.layout.Priority.ALWAYS);
        caja.getChildren().addAll(titulo, hueco);
        EstiloGrafica[] todos = EstiloGrafica.values();
        String[] iconos = {"mdi2c-chart-line", "mdi2c-chart-bar", "mdi2c-chart-timeline-variant"};
        for (int i = 0; i < todos.length; i++) {
            EstiloGrafica e = todos[i];
            javafx.scene.control.ToggleButton b = new javafx.scene.control.ToggleButton(e.texto, new FontIcon(iconos[i]));
            b.getStyleClass().addAll("small", i == 0 ? "left-pill" : i == todos.length - 1 ? "right-pill" : "center-pill");
            b.setToggleGroup(grupo);
            b.setSelected(e == estilo);
            b.setOnAction(x -> {
                if (!b.isSelected()) {
                    b.setSelected(true);   // siempre hay uno elegido
                    return;
                }
                estilo = e;
                RECUERDO.put("precios.grafica", e.name());
                dibujar(mostrados);
            });
            caja.getChildren().add(b);
        }
        javafx.scene.layout.VBox padre = (javafx.scene.layout.VBox) contenedorGrafica.getParent();
        padre.getChildren().add(padre.getChildren().indexOf(contenedorGrafica), caja);
    }

    // ------------------------------------------------------------------ texto

    private static String estado(InsumoConPrecio f) {
        return f.fechasRepetidas() > 0 ? REPETIDA : f.mezcla() ? "Mezcla" : f.sinPrecio() ? "Sin precio" : "";
    }

    private static String nota(InsumoConPrecio f, List<PrecioRegistrado> l) {
        if (f == null) {
            return "";
        }
        if (f.mezcla()) {
            return "Insumo compuesto (mezcla): su precio se recalcula solo con el de sus componentes; aquí se consulta.";
        }
        long rep = l.stream().filter(PrecioRegistrado::repetido).map(PrecioRegistrado::fecha).distinct().count();
        if (rep > 0) {
            return "Hay " + (rep == 1 ? "una fecha" : rep + " fechas") + " con dos precios. Corrija el importe o borre "
                    + "el sobrante (si no está en uso): los costos toman el último registrado.";
        }
        return "";
    }

    private static <S> TableColumn<S, String> marcarRepetida(TableColumn<S, String> c) {
        c.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String t, boolean vacia) {
                super.updateItem(t, vacia);
                setText(vacia ? null : t);
                getStyleClass().remove("celda-riesgo");
                if (!vacia && REPETIDA.equals(t)) {
                    getStyleClass().add("celda-riesgo");
                }
            }
        });
        return c;
    }

    private static <S> void columnaFecha(TableColumn<S, String> c) {
        c.setComparator(Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5)
                + s.substring(0, 2)));
        c.setPrefWidth(95);
    }

    /** $1,234.50 o $383.737 (2 a 4 decimales). */
    static String dinero(double v) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(4);
        return "$" + f.format(v);
    }

    private static String plano(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    private static double numero(String s) {
        String t = s.replace("$", "").replace(",", "").trim();
        return t.isEmpty() ? -1 : Double.parseDouble(t);
    }
}
