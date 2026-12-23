package mx.sicra.fx.programas;

import java.text.DecimalFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.animation.PauseTransition;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.util.Duration;
import mx.sicra.core.insumos.Almacen;
import mx.sicra.core.insumos.InsumosSeleccionServicio;
import mx.sicra.core.requisicion.AplicacionCompra;
import mx.sicra.core.requisicion.CalculoCompra;
import mx.sicra.core.requisicion.PedidoCompra;
import mx.sicra.core.requisicion.RenglonCompra;
import mx.sicra.core.requisicion.Requisicion;
import mx.sicra.core.requisicion.RequisicionServicio;
import mx.sicra.core.requisicion.ResultadoCompra;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Requisiciones de compra: lista de las vigentes (Nueva, Dar de baja); la requisición en edición con su descripción,
 * las aplicaciones de la empresa (marcar y unidades) y la COMPRA calculada por el núcleo ({@link CalculoCompra}: misma
 * fuente que los reportes) según el almacén y «Sin inventario». Un solo Guardar; Imprimir requiere lo guardado.
 */
public class RequisicionesControlador {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormat DOS = new DecimalFormat("#,##0.00");

    static final class FilaAplicacion {
        final AplicacionCompra a;
        final ObjectProperty<Boolean> marcada = new SimpleObjectProperty<>(false);
        /** null = sin capturar (fila sin marcar: celda en blanco). */
        final ObjectProperty<Number> unidades = new SimpleObjectProperty<>();

        FilaAplicacion(AplicacionCompra a) {
            this.a = a;
        }

        boolean marcadaSi() {
            return Boolean.TRUE.equals(marcada.get());
        }

        double u() {
            return unidades.get() == null ? 0 : unidades.get().doubleValue();
        }
    }

    @FXML private Label lblEmpresa;
    @FXML private TextField txtBuscarReq;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Requisicion> tablaReq;
    @FXML private Button btnNueva;
    @FXML private Button btnBaja;
    @FXML private Label lblTitulo;
    @FXML private Label lblMensaje;
    @FXML private TextField txtDescripcion;
    @FXML private Label lblAplicaciones;
    @FXML private TextField txtBuscar;
    @FXML private CheckBox chkSoloMarcadas;
    @FXML private Button btnDesmarcar;
    @FXML private TablaFX<FilaAplicacion> tablaAplicaciones;
    @FXML private Label lblCompra;
    @FXML private ComboBox<Almacen> cmbAlmacen;
    @FXML private CheckBox chkSinInventario;
    @FXML private TablaFX<RenglonCompra> tablaCompra;
    @FXML private Label lblTotal;
    @FXML private MenuButton btnImprimir;
    @FXML private Button btnDescartar;
    @FXML private Button btnGuardar;

    private final RequisicionServicio servicio = new RequisicionServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final BooleanProperty cambiada = new SimpleBooleanProperty();
    private final ObjectProperty<Requisicion> actual = new SimpleObjectProperty<>();
    /** «Solo marcadas»: se vuelve a poner en cada cambio para que la lista filtrada se reevalúe. */
    private final ObjectProperty<Predicate<FilaAplicacion>> filtroMarcadas = new SimpleObjectProperty<>();
    private final PauseTransition espera = new PauseTransition(Duration.millis(450));
    private OpcionesRequisiciones opciones = OpcionesRequisiciones.minimas(0);
    /** Lo guardado de la requisición abierta (para saber si hay cambios). */
    private String descripcionGuardada = "";
    private Map<Integer, Double> pedidosGuardados = Map.of();
    private boolean regresando;
    private int calculo;

    @FXML
    private void initialize() {
        FormatosFX.aplicar(txtDescripcion, FormatosFX.texto(RequisicionServicio.MAX_DESCRIPCION, true));

        fija(tablaReq.columnaEntero("Folio", Requisicion::id), 56);
        fija(tablaReq.columnaTexto("Fecha", r -> r.fecha() == null ? "" : FECHA.format(r.fecha())), 82);
        tablaReq.columnaTexto("Descripción", Requisicion::descripcion).setPrefWidth(180);
        fija(tablaReq.columnaDecimal("Importe", Requisicion::importe, 2), 96);
        tablaReq.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaReq.filtrarCon(txtBuscarReq.textProperty(), r -> r.id() + " " + r.descripcion());
        tablaReq.setMensajeVacio("Sin requisiciones guardadas");
        tablaReq.seleccionado().addListener((o, a, s) -> {
            if (regresando || s == null || (actual.get() != null && s.id() == actual.get().id())) {
                return;
            }
            siSinCambios(() -> abrir(s), () -> regresar(() -> seleccionarEnLista(actual.get())));
        });
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tablaReq.filasVisibles().get();
            return n + (n == 1 ? " requisición" : " requisiciones");
        }, tablaReq.filasVisibles()));

        tablaAplicaciones.columnaCasilla("", f -> f.marcada).editableSi(f -> !ocupado.get()).alCambiar(f -> {
            if (f.marcadaSi() && f.u() <= 0) {
                f.unidades.set(1);
            } else if (!f.marcadaSi()) {
                f.unidades.set(null);
            }
            cambio();
        }).columna().setPrefWidth(36);
        tablaAplicaciones.columnaEditableDecimal("Unidades", f -> f.unidades, 2)
                .editableSi(f -> !ocupado.get() && f.marcadaSi())
                .validar((f, v) -> f.marcadaSi() && (v == null || v.doubleValue() <= 0)
                        ? "Las unidades deben ser mayores a cero" : null)
                .alCambiar(f -> cambio()).columna().setPrefWidth(80);
        tablaAplicaciones.columnaTexto("Programa", f -> f.a.programa()).setPrefWidth(190);
        tablaAplicaciones.columnaTexto("Aplicación", f -> "(" + f.a.id() + ") " + f.a.descripcion()).setPrefWidth(240);
        fija(tablaAplicaciones.columnaTexto("Fecha", f -> f.a.fecha() == null ? "" : FECHA.format(f.a.fecha())), 82);
        tablaAplicaciones.columnaDecimal("Costo unitario", f -> f.a.costo(), 2).setPrefWidth(100);
        tablaAplicaciones.columnaDecimal("Importe", f -> f.marcadaSi() ? (Number) (f.u() * f.a.costo()) : null, 2)
                .setPrefWidth(95);
        tablaAplicaciones.columnaTexto("Nota", f -> f.a.insumos() == 0 ? "sin insumos" : f.a.sinPrecio() > 0
                ? f.a.sinPrecio() + (f.a.sinPrecio() == 1 ? " insumo sin precio" : " insumos sin precio") : "")
                .setPrefWidth(130);
        tablaAplicaciones.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tablaAplicaciones.setFilaAtenuada(f -> f.a.insumos() == 0);
        tablaAplicaciones.filtrarCon(txtBuscar.textProperty(), f -> f.a.id() + " " + f.a.descripcion() + " "
                + f.a.programa());
        tablaAplicaciones.filtrarTambien(filtroMarcadas);
        chkSoloMarcadas.selectedProperty().addListener((o, a, b) -> refiltrar());
        tablaAplicaciones.setMensajeVacio("Sin aplicaciones en los programas de la empresa");
        tablaAplicaciones.setAlActivar(f -> {      // doble clic / Enter: ver la aplicación
            if (opciones.verAplicacion() != null) {
                enSwing(w -> opciones.verAplicacion().ver(w, f.a.id(), f.a.programa()));
            }
        });

        tablaCompra.columnaTexto("Insumo", r -> (r.nivel() == CalculoCompra.COMPONENTE ? "      ↳ " : "")
                + r.insumo()).setPrefWidth(230);
        tablaCompra.columnaTexto("Fabricante", RenglonCompra::fabricante).setPrefWidth(130);
        tablaCompra.columnaDecimal("Requerido", r -> r.requerido(), 2).setPrefWidth(90);
        tablaCompra.columnaDecimal("Existencia", r -> r.existencia(), 2).setPrefWidth(90);
        tablaCompra.columnaDecimal("Compra", r -> r.compra(), 2).setPrefWidth(90);
        tablaCompra.columnaDecimal("Precio", r -> r.precio(), 2).setPrefWidth(80);
        tablaCompra.columnaDecimal("Importe", r -> r.importe(), 2).setPrefWidth(95);
        tablaCompra.columnaTexto("Nota", r -> r.nota() == null ? "" : r.nota()).setPrefWidth(220);
        tablaCompra.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tablaCompra.setFilaAtenuada(r -> r.nivel() == CalculoCompra.COMPONENTE);
        tablaCompra.setMensajeVacio("Marque aplicaciones para calcular la compra");

        cmbAlmacen.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Almacen a) { return a == null ? "" : a.nombre(); }
            @Override public Almacen fromString(String s) { return null; }
        });
        cmbAlmacen.valueProperty().addListener((o, a, b) -> recalcular());
        chkSinInventario.selectedProperty().addListener((o, a, b) -> recalcular());
        cmbAlmacen.disableProperty().bind(chkSinInventario.selectedProperty().or(ocupado));
        txtDescripcion.textProperty().addListener((o, a, b) -> revisarCambios());
        lblTotal.visibleProperty().bind(lblTotal.textProperty().isNotEmpty());
        espera.setOnFinished(e -> calcular());

        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> actual.get() == null
                ? "Requisición nueva" : "Requisición " + actual.get().id(), actual));
        for (var n : List.of(txtDescripcion, txtBuscar, chkSoloMarcadas, btnDesmarcar, chkSinInventario)) {
            n.disableProperty().bind(ocupado);
        }
        btnNueva.disableProperty().bind(ocupado);
        btnBaja.disableProperty().bind(actual.isNull().or(ocupado));
        btnGuardar.disableProperty().bind(ocupado.or(cambiada.not()));
        btnDescartar.disableProperty().bind(ocupado.or(cambiada.not()));
        btnImprimir.disableProperty().bind(ocupado.or(actual.isNull()).or(cambiada));
    }

    private static void fija(javafx.scene.control.TableColumn<?, ?> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    void configurar(OpcionesRequisiciones op) {
        this.opciones = op;
        lblEmpresa.setText(op.razonSocial() == null || op.razonSocial().isBlank() ? ""
                : "Empresa: " + op.razonSocial());
        btnImprimir.setVisible(op.impresion() != null);
        btnImprimir.setManaged(op.impresion() != null);
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.requisiciones(op.idEmpresa()), servicio.aplicaciones(op.idEmpresa()),
            new InsumosSeleccionServicio().almacenes(op.idEmpresa())}, r -> {
            ocupado.set(false);
            tablaReq.setDatos(cast(r[0]));
            List<AplicacionCompra> apls = cast(r[1]);
            tablaAplicaciones.setDatos(apls.stream().map(FilaAplicacion::new).toList());
            List<Almacen> alm = cast(r[2]);
            cmbAlmacen.getItems().setAll(alm);
            if (alm.isEmpty()) {
                chkSinInventario.setSelected(true);
            } else {
                cmbAlmacen.setValue(alm.get(0));
            }
            mostrarNueva();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tablaReq, "leer las requisiciones", error);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object o) {
        return (T) o;
    }

    // ------------------------------------------------------------------ estado

    private List<PedidoCompra> pedidos() {
        List<PedidoCompra> l = new ArrayList<>();
        for (FilaAplicacion f : tablaAplicaciones.getDatos()) {
            if (f.marcadaSi()) {
                l.add(new PedidoCompra(f.a.id(), f.u()));
            }
        }
        return l;
    }

    private static Map<Integer, Double> comoMapa(List<PedidoCompra> l) {
        Map<Integer, Double> m = new HashMap<>();
        l.forEach(p -> m.merge(p.idAplicacion(), p.unidades(), Double::sum));
        return m;
    }

    private void revisarCambios() {
        String d = txtDescripcion.getText() == null ? "" : txtDescripcion.getText().strip();
        cambiada.set(!d.equals(descripcionGuardada) || !comoMapa(pedidos()).equals(pedidosGuardados));
    }

    private void refiltrar() {
        // una lambda sin capturas es siempre la MISMA instancia: se pasa por null para que la lista se reevalúe
        filtroMarcadas.set(null);
        if (chkSoloMarcadas.isSelected()) {
            filtroMarcadas.set(FilaAplicacion::marcadaSi);
        }
    }

    private void cambio() {
        refiltrar();
        tablaAplicaciones.refresh();
        List<PedidoCompra> p = pedidos();
        double importe = 0;
        for (FilaAplicacion f : tablaAplicaciones.getDatos()) {
            if (f.marcadaSi()) {
                importe += f.u() * f.a.costo();
            }
        }
        lblAplicaciones.setText(p.size() + (p.size() == 1 ? " marcada" : " marcadas") + " · requerido $"
                + DOS.format(importe));
        revisarCambios();
        recalcular();
    }

    private void recalcular() {
        espera.playFromStart();
    }

    /** Compra con el núcleo (en un hilo); se descarta un resultado viejo si mientras tanto cambió algo. */
    private void calcular() {
        List<PedidoCompra> p = pedidos().stream().filter(x -> x.unidades() > 0).toList();
        if (p.isEmpty()) {
            tablaCompra.setDatos(List.of());
            lblCompra.setText("");
            lblTotal.setText("");
            return;
        }
        boolean sin = chkSinInventario.isSelected();
        int idAlmacen = cmbAlmacen.getValue() == null ? 0 : cmbAlmacen.getValue().id();
        int n = ++calculo;
        lblCompra.setText("calculando…");
        TareaFX.ejecutar(() -> servicio.calcular(p, idAlmacen, sin), r -> {
            if (n == calculo) {
                mostrarCompra(r);
            }
        }, error -> {
            if (n != calculo) {
                return;
            }
            tablaCompra.setDatos(List.of());
            lblTotal.setText("");
            lblCompra.setText(error instanceof ErrorNegocio e ? e.getMessage() : "no se pudo calcular");
            if (!(error instanceof ErrorNegocio)) {
                DialogosFX.fallo(tablaCompra, "calcular la compra", error);
            }
        });
    }

    private void mostrarCompra(ResultadoCompra r) {
        tablaCompra.setDatos(r.renglones());
        long comprar = r.renglones().stream().filter(x -> x.nivel() == CalculoCompra.INSUMO && x.compra() != null
                && x.compra() > 0).count();
        lblCompra.setText(comprar + (comprar == 1 ? " insumo por comprar" : " insumos por comprar"));
        lblTotal.setText("Importe de la compra: $" + DOS.format(r.importeTotal()));
    }

    private void mostrarNueva() {
        actual.set(null);
        regresar(() -> tablaReq.getSelectionModel().clearSelection());
        cargarEnPantalla("", List.of());
        lblMensaje.setText("Marque las aplicaciones y sus unidades (contenedores)");
    }

    private void cargarEnPantalla(String descripcion, List<PedidoCompra> pedidos) {
        Map<Integer, Double> m = comoMapa(pedidos);
        for (FilaAplicacion f : tablaAplicaciones.getDatos()) {
            Double u = m.get(f.a.id());
            f.marcada.set(u != null);
            f.unidades.set(u);
        }
        descripcionGuardada = descripcion;
        pedidosGuardados = m;
        txtDescripcion.setText(descripcion);
        long faltan = m.keySet().stream().filter(id -> tablaAplicaciones.getDatos().stream()
                .noneMatch(f -> f.a.id() == id)).count();
        lblMensaje.setText(faltan > 0 ? faltan + " aplicación(es) de la requisición ya no existen en los programas" : "");
        cambio();
    }

    private void abrir(Requisicion r) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.detalle(r.id()), det -> {
            ocupado.set(false);
            actual.set(r);
            chkSoloMarcadas.setSelected(true);
            cargarEnPantalla(r.descripcion(), det);
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tablaReq, "leer la requisición", error);
        });
    }

    private void seleccionarEnLista(Requisicion r) {
        if (r == null) {
            tablaReq.getSelectionModel().clearSelection();
        } else {
            tablaReq.seleccionar(x -> x.id() == r.id());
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

    private void siSinCambios(Runnable seguir, Runnable cancelar) {
        if (!cambiada.get()) {
            seguir.run();
            return;
        }
        Runnable quedarse = cancelar == null ? () -> { } : cancelar;
        DialogosFX.decidir(tablaReq, "Cambios sin guardar", "La requisición tiene cambios sin guardar. «Guardar» la "
                + "graba y continúa; «Descartar» continúa sin guardarla. Esc regresa a la edición.", "Guardar",
                () -> guardar(seguir, quedarse), "Descartar", true, seguir, quedarse);
    }

    void antesDeCerrar(Runnable cerrar) {
        siSinCambios(cerrar, null);
    }

    // ------------------------------------------------------------------ acciones

    @FXML
    private void nueva() {
        siSinCambios(this::mostrarNueva, null);
    }

    @FXML
    private void desmarcar() {
        tablaAplicaciones.getDatos().forEach(f -> {
            f.marcada.set(false);
            f.unidades.set(null);
        });
        chkSoloMarcadas.setSelected(false);
        cambio();
    }

    @FXML
    private void descartar() {
        Requisicion r = actual.get();
        if (r == null) {
            mostrarNueva();
        } else {
            abrir(r);
        }
    }

    @FXML
    private void guardar() {
        guardar(null, () -> { });
    }

    private void guardar(Runnable despues, Runnable siFalla) {
        if (!tablaAplicaciones.confirmarEdicion()) {
            siFalla.run();
            return;
        }
        Requisicion antes = actual.get();
        int id = antes == null ? 0 : antes.id();
        String d = txtDescripcion.getText();
        List<PedidoCompra> p = pedidos();
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            Requisicion r = servicio.guardar(opciones.idEmpresa(), id, d, p);
            if (opciones.auditar() != null) {
                opciones.auditar().registrar("requisicioninsumos", id == 0 ? "INSERT" : "UPDATE", r.id());
            }
            return new Object[]{r, servicio.requisiciones(opciones.idEmpresa()), servicio.detalle(r.id())};
        }, res -> {
            ocupado.set(false);
            Requisicion r = (Requisicion) res[0];
            regresar(() -> {
                tablaReq.setDatos(cast(res[1]));
                actual.set(r);
                seleccionarEnLista(r);
            });
            cargarEnPantalla(r.descripcion(), cast(res[2]));
            DialogosFX.notificar(tablaReq, (id == 0 ? "Requisición " + r.id() + " guardada"
                    : "Requisición actualizada") + " · $" + DOS.format(r.importe()));
            if (despues != null) {
                despues.run();
            }
        }, error -> {
            ocupado.set(false);
            siFalla.run();
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tablaReq, "Requisición", n.getMessage());
            } else {
                DialogosFX.fallo(tablaReq, "guardar la requisición", error);
            }
        });
    }

    @FXML
    private void darDeBaja() {
        Requisicion r = actual.get();
        if (r == null) {
            return;
        }
        DialogosFX.confirmar(tablaReq, "Dar de baja", "La requisición " + r.id() + " («" + r.descripcion()
                + "») dejará de aparecer en la lista. Su detalle se conserva.", "Dar de baja", true, () -> {
            ocupado.set(true);
            TareaFX.ejecutar(() -> {
                servicio.darDeBaja(r.id(), opciones.idEmpresa());
                if (opciones.auditar() != null) {
                    opciones.auditar().registrar("requisicioninsumos", "UPDATE", r.id());
                }
                return servicio.requisiciones(opciones.idEmpresa());
            }, l -> {
                ocupado.set(false);
                regresar(() -> tablaReq.setDatos(l));
                mostrarNueva();
                DialogosFX.notificar(tablaReq, "Requisición " + r.id() + " dada de baja");
            }, error -> {
                ocupado.set(false);
                if (error instanceof ErrorNegocio n) {
                    DialogosFX.avisar(tablaReq, "Dar de baja", n.getMessage());
                } else {
                    DialogosFX.fallo(tablaReq, "dar de baja la requisición", error);
                }
            });
        });
    }

    @FXML
    private void imprimirDetalle() {
        imprimir(true);
    }

    @FXML
    private void imprimirResumen() {
        imprimir(false);
    }

    private void imprimir(boolean detalle) {
        Requisicion r = actual.get();
        if (r == null || opciones.impresion() == null) {
            return;
        }
        Almacen a = cmbAlmacen.getValue();
        boolean sin = chkSinInventario.isSelected() || a == null;
        var pedido = new OpcionesRequisiciones.Pedido(r.id(), pedidos(), sin ? 0 : a.id(), sin ? "" : a.nombre(), sin,
                detalle);
        enSwing(w -> opciones.impresion().imprimir(w, pedido));
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(tablaReq).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }
}
