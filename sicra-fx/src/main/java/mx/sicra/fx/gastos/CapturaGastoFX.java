package mx.sicra.fx.gastos;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.gastos.GastoActividad;
import mx.sicra.core.gastos.RenglonInsumo;
import mx.sicra.core.gastos.RenglonManoObra;
import mx.sicra.core.gastos.RenglonServicio;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.insumos.InsumosSeleccionServicio;
import mx.sicra.core.personal.SeleccionPersonal;
import mx.sicra.core.personal.YaAgregados;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.personal.SelectorPersonalFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Captura del gasto de una actividad distribuible en tres bloques (mano de obra, insumos/combustibles/materiales y
 * servicios), compartida por las pantallas que generan gasto (órdenes de servicio de Maquinaria; Gastos Distribuibles
 * al migrarse). Captura EN MEMORIA: quien la usa lee {@link #gasto()} y lo guarda con el núcleo
 * ({@code GastosServicio} u {@code OrdenesServicio}), que valida y reparte a lotes. Las mismas reglas que el panel de
 * Swing {@code PanelCapturaGasto}.
 */
public class CapturaGastoFX extends VBox {

    /** Categorías de los insumos de la actividad (las mismas que Swing). */
    public static final String CATEGORIAS_INSUMOS =
            "'COMBUSTIBLES','ACEITES Y REFACCIONES','MATERIAL DE FERRETERIA','MATERIAL PARA RIEGO'";
    public static final String CATEGORIAS_SERVICIOS = "'SERVICIOS'";

    private static final DecimalFormat DOS = new DecimalFormat("#,##0.00");

    // ------------------------------------------------------------------ renglones editables

    static final class FilaMO {
        final RenglonManoObra base;
        final ObjectProperty<Number> unidades;

        FilaMO(RenglonManoObra r) {
            base = r;
            unidades = new SimpleObjectProperty<>(r.unidades());
        }

        RenglonManoObra renglon() {
            return base.conUnidades(num(unidades.get()));
        }
    }

    static final class FilaInsumo {
        final RenglonInsumo base;
        final StringProperty documento;
        final ObjectProperty<Number> cantidad;
        final ObjectProperty<Number> precio;

        FilaInsumo(RenglonInsumo r) {
            base = r;
            documento = new SimpleStringProperty(r.documento());
            cantidad = new SimpleObjectProperty<>(r.cantidad());
            precio = new SimpleObjectProperty<>(r.precio());
        }

        RenglonInsumo renglon() {
            return new RenglonInsumo(base.id(), base.idInsumo(), base.nombre(), documento.get(), num(cantidad.get()),
                    num(precio.get()));
        }
    }

    static final class FilaServicio {
        final RenglonServicio base;
        final StringProperty documento;
        final ObjectProperty<Number> cantidad;
        final ObjectProperty<Number> costo;
        final ObjectProperty<LocalDate> inicio;
        final ObjectProperty<LocalDate> fin;

        FilaServicio(RenglonServicio r) {
            base = r;
            documento = new SimpleStringProperty(r.documento());
            cantidad = new SimpleObjectProperty<>(r.cantidad());
            costo = new SimpleObjectProperty<>(r.costo());
            inicio = new SimpleObjectProperty<>(r.inicio());
            fin = new SimpleObjectProperty<>(r.fin());
        }

        RenglonServicio renglon() {
            return new RenglonServicio(base.id(), base.idServicio(), base.nombre(), documento.get(),
                    num(cantidad.get()), num(costo.get()), inicio.get(), fin.get());
        }
    }

    private static double num(Number n) {
        return n == null ? 0 : n.doubleValue();
    }

    // ------------------------------------------------------------------ estado

    private final TablaFX<FilaMO> tablaMO = new TablaFX<>();
    private final TablaFX<FilaInsumo> tablaInsumos = new TablaFX<>();
    private final TablaFX<FilaServicio> tablaServicios = new TablaFX<>();
    private final Label lblMO = new Label(), lblInsumos = new Label(), lblServicios = new Label();
    private final Label lblTotal = new Label();
    private final ReadOnlyBooleanWrapper cambiado = new ReadOnlyBooleanWrapper();
    private final ReadOnlyDoubleWrapper total = new ReadOnlyDoubleWrapper();
    private final BooleanProperty editable = new SimpleBooleanProperty(true);
    private GastoActividad original = GastoActividad.VACIO;
    private int idEmpresa;
    private int idUsuario;
    private String pantalla = "CapturaGasto";
    private Supplier<LocalDate> fechaPorOmision = LocalDate::now;

    public CapturaGastoFX() {
        setSpacing(6);
        construirManoObra();
        construirInsumos();
        construirServicios();
        SplitPane bloques = new SplitPane(
                bloque("Mano de obra", tablaMO, lblMO, this::agregarPersonal, tablaMO),
                bloque("Insumos / combustibles / materiales", tablaInsumos, lblInsumos, this::agregarInsumos,
                        tablaInsumos),
                bloque("Servicios", tablaServicios, lblServicios, this::agregarServicios, tablaServicios));
        bloques.setDividerPositions(0.29, 0.58);
        VBox.setVgrow(bloques, Priority.ALWAYS);
        lblTotal.getStyleClass().add("title-4");
        HBox pie = new HBox(lblTotal);
        pie.setAlignment(Pos.CENTER_RIGHT);
        getChildren().addAll(bloques, pie);
        mostrar(GastoActividad.VACIO);
    }

    /** Empresa (almacén de los insumos), usuario (recordar sus últimas elecciones) y clave de la pantalla. */
    public void configurar(int idEmpresa, int idUsuario, String pantalla) {
        this.idEmpresa = idEmpresa;
        this.idUsuario = idUsuario;
        this.pantalla = pantalla;
    }

    /** Fecha que toman los servicios nuevos (la de la actividad). */
    public void setFechaPorOmision(Supplier<LocalDate> fecha) {
        this.fechaPorOmision = fecha;
    }

    /** Muestra el gasto guardado (queda como punto de partida: sin cambios). */
    public void mostrar(GastoActividad g) {
        original = g == null ? GastoActividad.VACIO : g;
        tablaMO.setDatos(original.manoObra().stream().map(FilaMO::new).toList());
        tablaInsumos.setDatos(original.insumos().stream().map(FilaInsumo::new).toList());
        tablaServicios.setDatos(original.servicios().stream().map(FilaServicio::new).toList());
        revisar();
    }

    /** Lo capturado ahora (lo valida el núcleo al guardar). */
    public GastoActividad gasto() {
        return new GastoActividad(tablaMO.getDatos().stream().map(FilaMO::renglon).toList(),
                tablaInsumos.getDatos().stream().map(FilaInsumo::renglon).toList(),
                tablaServicios.getDatos().stream().map(FilaServicio::renglon).toList());
    }

    /** Confirma la celda abierta, si la hay ({@code false} si su valor no es válido). */
    public boolean confirmarEdicion() {
        return tablaMO.confirmarEdicion() && tablaInsumos.confirmarEdicion() && tablaServicios.confirmarEdicion();
    }

    public ReadOnlyBooleanProperty cambiadoProperty() {
        return cambiado.getReadOnlyProperty();
    }

    public ReadOnlyDoubleProperty totalProperty() {
        return total.getReadOnlyProperty();
    }

    /**
     * Avisa los servicios cuyo rango tuvo días sin lotes en producción (su costo se repartió solo en los demás días).
     * Mismo texto en órdenes de servicio y gastos distribuibles.
     */
    public static void avisarDias(javafx.scene.Node ref, java.util.List<mx.sicra.core.gastos.AvisoReparto> avisos) {
        if (avisos == null || avisos.isEmpty()) {
            return;
        }
        var fmt = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        StringBuilder sb = new StringBuilder("Algunos días no tenían lotes en producción y el costo del servicio se "
                + "repartió solo en los días con lotes:\n");
        for (var a : avisos) {
            sb.append("\n• ").append(a.servicio()).append(": ").append(a.diasOmitidos().size())
                    .append(a.diasOmitidos().size() == 1 ? " día omitido (" : " días omitidos (");
            var dias = a.diasOmitidos();
            for (int i = 0; i < Math.min(dias.size(), 6); i++) {
                sb.append(i == 0 ? "" : ", ").append(fmt.format(dias.get(i)));
            }
            sb.append(dias.size() > 6 ? ", …)" : ")");
        }
        mx.sicra.fx.componentes.DialogosFX.avisar(ref, "Días sin lotes en producción", sb.toString());
    }

    /** {@code false}: solo consulta (sin agregar, quitar ni editar). */
    public BooleanProperty editableProperty() {
        return editable;
    }

    // ------------------------------------------------------------------ construcción

    private void construirManoObra() {
        tablaMO.columnaTexto("Nombre", f -> f.base.nombre()).setPrefWidth(150);
        tablaMO.columnaTexto("Salario", f -> f.base.salario()).setPrefWidth(110);
        tablaMO.columnaEditableDecimal("Unidades", f -> f.unidades, 2).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(75);
        tablaMO.columnaDecimal("Tarifa", f -> f.base.tarifa(), 2).setPrefWidth(75);
        tablaMO.columnaDecimal("Importe", f -> f.renglon().importe(), 2).setPrefWidth(85);
        tablaMO.setMensajeVacio("Sin mano de obra");
    }

    private void construirInsumos() {
        tablaInsumos.columnaTexto("Insumo", f -> f.base.nombre()).setPrefWidth(160);
        tablaInsumos.columnaEditableTexto("Documento", f -> f.documento, 50, true).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(90);
        tablaInsumos.columnaEditableDecimal("Cantidad", f -> f.cantidad, 2).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(75);
        tablaInsumos.columnaEditableDecimal("Precio", f -> f.precio, 2).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(75);
        tablaInsumos.columnaDecimal("Importe", f -> f.renglon().importe(), 2).setPrefWidth(85);
        tablaInsumos.setMensajeVacio("Sin insumos");
    }

    private void construirServicios() {
        tablaServicios.columnaTexto("Servicio", f -> f.base.nombre()).setPrefWidth(140);
        tablaServicios.columnaEditableTexto("Documento", f -> f.documento, 50, true).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(85);
        tablaServicios.columnaEditableDecimal("Cantidad", f -> f.cantidad, 2).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(65);
        tablaServicios.columnaEditableDecimal("Costo", f -> f.costo, 2).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(75);
        tablaServicios.columnaEditableFecha("Inicio", f -> f.inicio).editableSi(f -> editable.get())
                .validar((f, d) -> d == null ? "Escriba la fecha de inicio" : f.fin.get() != null
                        && d.isAfter(f.fin.get()) ? "El inicio no puede ser después del fin" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(95);
        tablaServicios.columnaEditableFecha("Fin", f -> f.fin).editableSi(f -> editable.get())
                .validar((f, d) -> d == null ? "Escriba la fecha de fin" : f.inicio.get() != null
                        && d.isBefore(f.inicio.get()) ? "El fin no puede ser antes del inicio" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(95);
        tablaServicios.columnaDecimal("Importe", f -> f.renglon().importe(), 2).setPrefWidth(85);
        tablaServicios.setMensajeVacio("Sin servicios");
    }

    private <T> VBox bloque(String titulo, TablaFX<T> tabla, Label subtotal, Runnable agregar, TablaFX<T> deTabla) {
        Label t = new Label(titulo);
        t.getStyleClass().add("etiqueta-campo");
        t.setMinWidth(0);
        tabla.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Button btnAgregar = new Button("Agregar…");
        btnAgregar.setMinWidth(Region.USE_PREF_SIZE);
        btnAgregar.setOnAction(e -> agregar.run());
        btnAgregar.disableProperty().bind(editable.not());
        Button btnQuitar = new Button("Quitar");
        btnQuitar.setMinWidth(Region.USE_PREF_SIZE);
        btnQuitar.disableProperty().bind(editable.not().or(deTabla.seleccionado().isNull()));
        btnQuitar.setOnAction(e -> quitar(deTabla));
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox cabeza = new HBox(6, t, hueco, btnAgregar, btnQuitar);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        subtotal.getStyleClass().add("text-muted");
        HBox pie = new HBox(subtotal);
        pie.setAlignment(Pos.CENTER_RIGHT);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        tabla.setMinHeight(120);
        VBox v = new VBox(6, cabeza, tabla, pie);
        v.setPadding(new Insets(0, 4, 0, 4));
        return v;
    }

    private <T> void quitar(TablaFX<T> tabla) {
        T f = tabla.seleccionado().get();
        if (f != null) {
            tabla.getDatos().remove(f);
            revisar();
        }
    }

    /** Totales, conteos y si hay cambios. */
    private void revisar() {
        GastoActividad g = gasto();
        lblMO.setText(cuenta(g.manoObra().size(), "registro") + " · $" + DOS.format(g.totalManoObra()));
        lblInsumos.setText(cuenta(g.insumos().size(), "artículo") + " · $" + DOS.format(g.totalInsumos()));
        lblServicios.setText(cuenta(g.servicios().size(), "servicio") + " · $" + DOS.format(g.totalServicios()));
        lblTotal.setText("Costo total: $" + DOS.format(g.total()));
        total.set(g.total());
        cambiado.set(!g.equals(original));
        tablaMO.refresh();
        tablaInsumos.refresh();
        tablaServicios.refresh();
    }

    private static String cuenta(int n, String que) {
        return n + " " + que + (n == 1 ? "" : "s");
    }

    // ------------------------------------------------------------------ altas por selectores

    private void agregarPersonal() {
        Map<Integer, List<Integer>> ya = new HashMap<>();
        tablaMO.getDatos().forEach(f -> ya.computeIfAbsent(f.base.idEmpleado(), k -> new ArrayList<>())
                .add(f.base.idSalario()));
        YaAgregados yaAgregados = YaAgregados.conSalarios(ya);
        enSwing(w -> {
            var r = SelectorPersonalFX.seleccionar(w, TemaFX.tema(), yaAgregados, idUsuario);
            Platform.runLater(() -> r.ifPresent(this::anadirPersonal));
        });
    }

    private void anadirPersonal(SeleccionPersonal s) {
        int nuevos = 0;
        for (var e : s.empleados()) {
            boolean mismo = tablaMO.getDatos().stream().anyMatch(f -> f.base.idEmpleado() == e.id()
                    && f.base.idSalario() == s.salario().idInsumo());
            if (!mismo) {
                tablaMO.getDatos().add(new FilaMO(new RenglonManoObra(0, e.id(), e.nombre(), s.salario().idInsumo(),
                        s.salario().nombre(), s.salario().idPrecio(), s.salario().precio(), 1)));
                nuevos++;
            }
        }
        revisar();
        if (nuevos > 0) {
            DialogosFX.notificar(this, (nuevos == 1 ? "1 persona agregada" : nuevos + " personas agregadas")
                    + ": revise sus unidades");
        }
    }

    private void agregarInsumos() {
        Set<Integer> ya = new HashSet<>();
        tablaInsumos.getDatos().forEach(f -> ya.add(f.base.idInsumo()));
        var op = new OpcionesSelectorInsumos(InsumosSeleccionServicio.categorias(CATEGORIAS_INSUMOS), idEmpresa, 0,
                false, false, false, true, false, ya, pantalla + "-insumos", idUsuario);
        enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos", op);
            Platform.runLater(() -> r.ifPresent(l -> anadir(l, true)));
        });
    }

    private void agregarServicios() {
        Set<Integer> ya = new HashSet<>();
        tablaServicios.getDatos().forEach(f -> ya.add(f.base.idServicio()));
        var op = new OpcionesSelectorInsumos(InsumosSeleccionServicio.categorias(CATEGORIAS_SERVICIOS), idEmpresa, 0,
                false, false, false, true, false, ya, pantalla + "-servicios", idUsuario);
        enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar servicios", op);
            Platform.runLater(() -> r.ifPresent(l -> anadir(l, false)));
        });
    }

    private void anadir(List<InsumoElegible> elegidos, boolean insumos) {
        LocalDate f = fechaPorOmision.get() == null ? LocalDate.now() : fechaPorOmision.get();
        for (InsumoElegible i : elegidos) {
            if (insumos) {
                tablaInsumos.getDatos().add(new FilaInsumo(new RenglonInsumo(0, i.id(), i.nombre(), "", 0,
                        i.precio() == null ? 0 : i.precio())));
            } else {
                tablaServicios.getDatos().add(new FilaServicio(new RenglonServicio(0, i.id(), i.nombre(), "", 1, 0,
                        f, f)));
            }
        }
        revisar();
        if (!elegidos.isEmpty()) {
            DialogosFX.notificar(this, insumos ? "Escriba la cantidad de cada insumo" : "Escriba el costo y las fechas");
        }
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(this).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    /** Para pruebas: texto de los totales. */
    String textoTotal() {
        return lblTotal.getText();
    }

}
