package mx.sicra.fx.eventos;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyDoubleProperty;
import javafx.beans.property.ReadOnlyDoubleWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.aplicaciones.AplicacionElegible;
import mx.sicra.core.aplicaciones.PedidoAplicacion;
import mx.sicra.core.eventos.CapturaActividad;
import mx.sicra.core.eventos.EventosServicio;
import mx.sicra.core.eventos.RenglonAplicacion;
import mx.sicra.core.eventos.RenglonInsumoCampo;
import mx.sicra.core.eventos.RenglonPersona;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.personal.CambioSalario;
import mx.sicra.core.personal.Salario;
import mx.sicra.core.personal.SeleccionPersonal;
import mx.sicra.core.personal.YaAgregados;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.aplicaciones.SelectorAplicacionFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.personal.SelectorPersonalFX;
import mx.sicra.fx.personal.SelectorSalarioFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Captura de una actividad de campo en tres bloques (mano de obra, insumos y aplicaciones), EN MEMORIA: quien la usa
 * lee {@link #captura()} y la guarda con {@link EventosServicio} (un solo «Guardar», que valida). Todo visible, con
 * divisores (decisión del usuario).
 */
public class CapturaCampoFX extends VBox {

    private static final DecimalFormat DOS = new DecimalFormat("#,##0.00");

    // ------------------------------------------------------------------ renglones editables

    static final class FilaPersona {
        final RenglonPersona base;
        final ObjectProperty<Number> unidades;
        final ObjectProperty<Boolean> porTarea;

        FilaPersona(RenglonPersona r) {
            base = r;
            unidades = new SimpleObjectProperty<>(r.unidades());
            porTarea = new SimpleObjectProperty<>(r.porTarea());
        }

        RenglonPersona renglon() {
            double u = num(unidades.get());
            boolean t = Boolean.TRUE.equals(porTarea.get());
            return u == base.unidades() && t == base.porTarea() ? base : base.conUnidades(u, t);
        }
    }

    static final class FilaInsumo {
        final RenglonInsumoCampo base;
        final ObjectProperty<Number> cantidad;

        FilaInsumo(RenglonInsumoCampo r) {
            base = r;
            cantidad = new SimpleObjectProperty<>(r.cantidad());
        }

        RenglonInsumoCampo renglon() {
            double c = num(cantidad.get());
            return c == base.cantidad() ? base : base.conCantidad(c);
        }
    }

    static final class FilaAplicacion {
        final RenglonAplicacion base;
        final ObjectProperty<Number> unidades;

        FilaAplicacion(RenglonAplicacion r) {
            base = r;
            unidades = new SimpleObjectProperty<>(r.unidades());
        }

        RenglonAplicacion renglon() {
            double u = num(unidades.get());
            return u == base.unidades() ? base : base.conUnidades(u);
        }
    }

    private static double num(Number n) {
        return n == null ? 0 : n.doubleValue();
    }

    /** El programa de nutrición del lote (de donde salen las aplicaciones). */
    public record Programa(int id, String nombre, String ciclo) {
        public static final Programa NINGUNO = new Programa(0, "", "");
    }

    // ------------------------------------------------------------------ estado

    private final TablaFX<FilaPersona> tablaMO = new TablaFX<>();
    private final TablaFX<FilaInsumo> tablaInsumos = new TablaFX<>();
    private final TablaFX<FilaAplicacion> tablaAplicaciones = new TablaFX<>();
    private final Label lblMO = new Label(), lblInsumos = new Label(), lblAplicaciones = new Label();
    private final Label lblTotal = new Label();
    private final ReadOnlyBooleanWrapper cambiado = new ReadOnlyBooleanWrapper();
    private final ReadOnlyDoubleWrapper total = new ReadOnlyDoubleWrapper();
    private final BooleanProperty editable = new SimpleBooleanProperty(true);
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final ObjectProperty<Programa> programa = new SimpleObjectProperty<>(Programa.NINGUNO);
    private final EventosServicio servicio = new EventosServicio();
    private CapturaActividad original = CapturaActividad.VACIA;
    private int idEmpresa;
    private int idUsuario;
    private IntConsumer verAplicacion;
    /** Aplicación Múltiple: se captura lo TOTAL de la boleta, que el núcleo reparte entre las melgas. */
    private boolean multiple;

    public CapturaCampoFX() {
        setSpacing(6);
        construirManoObra();
        construirInsumos();
        construirAplicaciones();
        Button cambiarSalario = boton("Cambiar salario…", this::cambiarSalario);
        cambiarSalario.disableProperty().bind(editable.not().or(Bindings.isEmpty(
                tablaMO.getSelectionModel().getSelectedItems())));
        cambiarSalario.setTooltip(new Tooltip("Cambia el salario de las personas seleccionadas (Ctrl/Mayús+clic "
                + "para varias)"));
        Button ver = boton("Ver aplicación", () -> {
            FilaAplicacion f = tablaAplicaciones.seleccionado().get();
            if (f != null && verAplicacion != null) {
                verAplicacion.accept(f.base.idAplicacion());
            }
        });
        ver.disableProperty().bind(tablaAplicaciones.seleccionado().isNull());
        SplitPane bloques = new SplitPane(
                bloque("Mano de obra", tablaMO, lblMO, this::agregarPersonal, cambiarSalario),
                bloque("Insumos", tablaInsumos, lblInsumos, this::agregarInsumos, null),
                bloque("Aplicaciones del programa", tablaAplicaciones, lblAplicaciones, this::agregarAplicacion,
                        ver));
        bloques.setOrientation(Orientation.VERTICAL);
        bloques.setDividerPositions(0.42, 0.71);
        VBox.setVgrow(bloques, Priority.ALWAYS);
        lblTotal.getStyleClass().add("title-4");
        HBox pie = new HBox(lblTotal);
        pie.setAlignment(Pos.CENTER_RIGHT);
        getChildren().addAll(bloques, pie);
        mostrar(CapturaActividad.VACIA);
    }

    /** Empresa (almacén de los insumos) y usuario (recordar sus últimas elecciones). */
    public void configurar(int idEmpresa, int idUsuario, IntConsumer verAplicacion) {
        this.idEmpresa = idEmpresa;
        this.idUsuario = idUsuario;
        this.verAplicacion = verAplicacion;
    }

    /**
     * Modo Aplicación Múltiple: las unidades y cantidades son las TOTALES de todas las melgas (el núcleo las reparte
     * por plantas); cambian los textos de ayuda.
     */
    public void setMultiple(boolean multiple) {
        this.multiple = multiple;
        tablaInsumos.setMensajeVacio(multiple ? "Sin insumos a repartir: use «Agregar…»" : "Sin insumos capturados a mano");
        tablaMO.setMensajeVacio(multiple ? "Sin mano de obra: use «Agregar…» (unidades TOTALES de la boleta)"
                : "Sin mano de obra: use «Agregar…»");
        // al capturar una AM la cantidad es la TOTAL: lo de cada melga se ve después, en cada actividad
        tablaInsumos.getColumns().stream()
                .filter(c -> "Origen".equals(c.getText()) || "Aplicado a la melga".equals(c.getText()))
                .forEach(c -> c.setVisible(!multiple));
        // en la AM «por tarea» siempre es 1 (lo pone el núcleo al repartir): no se captura
        tablaMO.getColumns().stream().filter(c -> "Por tarea".equals(c.getText()))
                .forEach(c -> c.setVisible(!multiple));
    }

    public ObjectProperty<Programa> programaProperty() {
        return programa;
    }

    /** Muestra lo guardado (queda como punto de partida: sin cambios). */
    public void mostrar(CapturaActividad c) {
        original = c == null ? CapturaActividad.VACIA : c;
        tablaMO.setDatos(original.personas().stream().map(FilaPersona::new).toList());
        tablaInsumos.setDatos(original.insumos().stream().map(FilaInsumo::new).toList());
        tablaAplicaciones.setDatos(original.aplicaciones().stream().map(FilaAplicacion::new).toList());
        revisar();
    }

    /** Lo capturado ahora (lo valida el núcleo al guardar). */
    public CapturaActividad captura() {
        return new CapturaActividad(tablaMO.getDatos().stream().map(FilaPersona::renglon).toList(),
                tablaInsumos.getDatos().stream().map(FilaInsumo::renglon).toList(),
                tablaAplicaciones.getDatos().stream().map(FilaAplicacion::renglon).toList());
    }

    public boolean confirmarEdicion() {
        return tablaMO.confirmarEdicion() && tablaInsumos.confirmarEdicion() && tablaAplicaciones.confirmarEdicion();
    }

    public ReadOnlyBooleanProperty cambiadoProperty() {
        return cambiado.getReadOnlyProperty();
    }

    public ReadOnlyDoubleProperty totalProperty() {
        return total.getReadOnlyProperty();
    }

    public BooleanProperty editableProperty() {
        return editable;
    }

    // ------------------------------------------------------------------ construcción

    private void construirManoObra() {
        tablaMO.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tablaInsumos.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tablaAplicaciones.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        tablaMO.columnaTexto("Nombre", f -> f.base.nombre()).setPrefWidth(220);
        tablaMO.columnaTexto("Salario", f -> f.base.salario()).setPrefWidth(170);
        tablaMO.columnaDecimal("Tarifa", f -> f.base.tarifa(), 2).setPrefWidth(80);
        tablaMO.columnaEditableDecimal("Unidades", f -> f.unidades, 4).editableSi(f -> editable.get())
                .validar((f, v) -> v == null || v.doubleValue() <= 0 ? "Las unidades deben ser mayores a cero" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(85);
        tablaMO.columnaCasilla("Por tarea", f -> f.porTarea).editableSi(f -> editable.get())
                .alCambiar(f -> revisar()).columna().setPrefWidth(75);
        tablaMO.columnaDecimal("Importe", f -> f.renglon().importe(), 2).setPrefWidth(95);
        tablaMO.setMensajeVacio("Sin mano de obra: use «Agregar…»");
    }

    private void construirInsumos() {
        tablaInsumos.columnaTexto("Insumo", f -> f.base.nombre()).setPrefWidth(260);
        tablaInsumos.columnaTexto("Unidad", f -> f.base.unidad()).setPrefWidth(60);
        tablaInsumos.columnaDecimal("Precio", f -> f.base.precio(), 2).setPrefWidth(80);
        tablaInsumos.columnaEditableDecimal("Cantidad", f -> f.cantidad, 4)
                .editableSi(f -> editable.get() && !f.base.deAplicacionMultiple())
                .validar((f, v) -> v == null || v.doubleValue() <= 0 ? "La cantidad debe ser mayor a cero" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(85);
        tablaInsumos.columnaTexto("Origen", f -> f.base.deAplicacionMultiple()
                ? "Aplicación Múltiple (" + DOS.format(f.base.fraccion() * 100) + " %)" : "").setPrefWidth(150);
        // lo que realmente recibió ESTA melga (cantidad × su parte); el importe sale de aquí
        tablaInsumos.columnaDecimal("Aplicado a la melga", f -> f.renglon().consumo(), 4).setPrefWidth(120);
        tablaInsumos.columnaDecimal("Importe", f -> f.renglon().importe(), 2).setPrefWidth(95);
        tablaInsumos.setFilaAtenuada(f -> f.base.deAplicacionMultiple());
        tablaInsumos.setMensajeVacio("Sin insumos capturados a mano");
    }

    private void construirAplicaciones() {
        tablaAplicaciones.columnaTexto("Aplicación", f -> "(" + f.base.idAplicacion() + ") " + f.base.descripcion())
                .setPrefWidth(300);
        tablaAplicaciones.columnaEntero("Insumos", f -> f.base.insumos().size()).setPrefWidth(70);
        tablaAplicaciones.columnaDecimal("Costo unitario", f -> f.base.costo(), 2).setPrefWidth(105);
        tablaAplicaciones.columnaEditableDecimal("Unidades", f -> f.unidades, 4).editableSi(f -> editable.get())
                .validar((f, v) -> v == null || v.doubleValue() <= 0 ? "Las unidades deben ser mayores a cero" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(85);
        tablaAplicaciones.columnaDecimal("Importe", f -> f.renglon().importe(), 2).setPrefWidth(95);
        tablaAplicaciones.setMensajeVacio("Sin aplicaciones del programa");
    }

    private <T> VBox bloque(String titulo, TablaFX<T> tabla, Label subtotal, Runnable agregar, Button extra) {
        Label t = new Label(titulo);
        t.getStyleClass().add("etiqueta-campo");
        t.setMinWidth(Region.USE_PREF_SIZE);
        tabla.setColumnResizePolicy(javafx.scene.control.TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        Button btnAgregar = boton("Agregar…", agregar);
        btnAgregar.disableProperty().bind(editable.not().or(ocupado));
        Button btnQuitar = boton("Quitar", () -> quitar(tabla));
        btnQuitar.disableProperty().bind(editable.not().or(Bindings.isEmpty(
                tabla.getSelectionModel().getSelectedItems())));
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        subtotal.getStyleClass().add("text-muted");
        subtotal.setMinWidth(0);
        HBox cabeza = new HBox(10, t, subtotal, hueco, btnAgregar);
        if (extra != null) {
            cabeza.getChildren().add(extra);
        }
        cabeza.getChildren().add(btnQuitar);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        tabla.setMinHeight(80);
        VBox v = new VBox(6, cabeza, tabla);
        v.setPadding(new Insets(4, 0, 4, 0));
        return v;
    }

    private static Button boton(String texto, Runnable accion) {
        Button b = new Button(texto);
        b.setMinWidth(Region.USE_PREF_SIZE);
        b.setOnAction(e -> accion.run());
        return b;
    }

    private <T> void quitar(TablaFX<T> tabla) {
        List<T> sel = tabla.getSelectionModel().getSelectedItems().stream().distinct().toList();
        if (sel.isEmpty()) {
            return;
        }
        String que = tabla == tablaAplicaciones ? "Se quita la aplicación con sus insumos." : null;
        Runnable hacer = () -> {
            tabla.getDatos().removeAll(sel);
            revisar();
        };
        if (que != null) {
            String msg = (sel.size() == 1 ? que : "Se quitan " + sel.size() + " aplicaciones con sus insumos.")
                    + " Se aplica al guardar.";
            DialogosFX.confirmar(this, sel.size() == 1 ? "Quitar aplicación" : "Quitar aplicaciones", msg, "Quitar",
                    true, hacer);
        } else {
            hacer.run();
        }
    }

    /** Totales, conteos y si hay cambios. */
    private void revisar() {
        CapturaActividad c = captura();
        double insAplicaciones = c.aplicaciones().stream().mapToInt(a -> a.insumos().size()).sum();
        lblMO.setText(cuenta(c.personas().size(), "persona") + " · $" + DOS.format(c.totalManoObra()));
        lblInsumos.setText(cuenta(c.insumos().size(), "insumo") + " · $" + DOS.format(c.totalInsumos()));
        lblAplicaciones.setText(cuenta(c.aplicaciones().size(), "aplicación", "aplicaciones") + " ("
                + (int) insAplicaciones + " insumos) · $" + DOS.format(c.totalAplicaciones()));
        lblTotal.setText("Costo de la actividad: $" + DOS.format(c.total()));
        total.set(c.total());
        cambiado.set(!c.equals(original));
        tablaMO.refresh();
        tablaInsumos.refresh();
        tablaAplicaciones.refresh();
    }

    private static String cuenta(int n, String que) {
        return cuenta(n, que, que + "s");
    }

    private static String cuenta(int n, String uno, String varios) {
        return n + " " + (n == 1 ? uno : varios);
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
        List<String> repetidos = new ArrayList<>();
        Salario sal = s.salario();
        for (var e : s.empleados()) {
            boolean mismo = tablaMO.getDatos().stream().anyMatch(f -> f.base.idEmpleado() == e.id()
                    && f.base.idSalario() == sal.idInsumo());
            if (mismo) {      // la misma persona solo se repite con OTRO salario (decisión del usuario)
                repetidos.add(e.nombre());
                continue;
            }
            tablaMO.getDatos().add(new FilaPersona(new RenglonPersona(0, e.id(), e.nombre(), sal.idInsumo(),
                    sal.nombre(), sal.idPrecio(), sal.precio(), 1, false)));
            nuevos++;
        }
        revisar();
        if (!repetidos.isEmpty()) {
            DialogosFX.avisar(this, "Persona repetida", String.join(", ", repetidos) + (repetidos.size() == 1
                    ? " ya está" : " ya están") + " en la actividad con el salario «" + sal.nombre() + "». Para un "
                    + "segundo turno use otro salario; si fue más trabajo, aumente sus unidades.");
        } else if (nuevos > 0) {
            DialogosFX.notificar(this, (nuevos == 1 ? "1 persona agregada" : nuevos + " personas agregadas")
                    + " con 1 unidad: revise sus unidades" + (multiple ? " TOTALES" : ""));
        }
    }

    private void cambiarSalario() {
        List<FilaPersona> sel = tablaMO.getSelectionModel().getSelectedItems().stream().distinct().toList();
        if (sel.isEmpty()) {
            return;
        }
        List<CambioSalario.Actual> actuales = sel.stream()
                .map(f -> new CambioSalario.Actual(f.base.idSalario(), f.base.tarifa())).toList();
        enSwing(w -> {
            var r = SelectorSalarioFX.seleccionar(w, TemaFX.tema(), actuales);
            Platform.runLater(() -> r.ifPresent(s -> {
                for (FilaPersona f : sel) {
                    int i = tablaMO.getDatos().indexOf(f);
                    if (i >= 0) {
                        RenglonPersona n = f.renglon().conSalario(s.idInsumo(), s.nombre(), s.idPrecio(), s.precio());
                        tablaMO.getDatos().set(i, new FilaPersona(n));
                    }
                }
                revisar();
            }));
        });
    }

    private void agregarInsumos() {
        Set<Integer> ya = new HashSet<>();
        tablaInsumos.getDatos().forEach(f -> ya.add(f.base.idInsumo()));
        var op = new OpcionesSelectorInsumos(List.of(), idEmpresa, 0, true, false, false, true, true, ya,
                multiple ? "AplicacionMultiple" : "EventosUI", idUsuario);
        enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos", op);
            Platform.runLater(() -> r.ifPresent(this::anadirInsumos));
        });
    }

    private void anadirInsumos(List<InsumoElegible> elegidos) {
        for (InsumoElegible i : elegidos) {
            if (!i.tienePrecio()) {
                continue;
            }
            tablaInsumos.getDatos().add(new FilaInsumo(new RenglonInsumoCampo(0, i.id(), i.nombre(), i.unidad(),
                    i.idPrecio(), i.precio(), 0, 1, 0)));
        }
        revisar();
        if (!elegidos.isEmpty()) {
            DialogosFX.notificar(this, multiple ? "Escriba la cantidad TOTAL de cada insumo (se reparte por plantas)"
                    : "Escriba la cantidad de cada insumo");
        }
    }

    private void agregarAplicacion() {
        Programa p = programa.get();
        if (p == null || p.id() <= 0) {
            DialogosFX.avisar(this, "Aplicaciones", "El lote no tiene programa de nutrición asignado.");
            return;
        }
        Set<Integer> ya = new HashSet<>();
        tablaAplicaciones.getDatos().forEach(f -> ya.add(f.base.idAplicacion()));
        PedidoAplicacion pedido = new PedidoAplicacion(p.id(), ya);
        enSwing(w -> {
            var r = SelectorAplicacionFX.seleccionar(w, TemaFX.tema(), pedido, p.nombre());
            Platform.runLater(() -> r.ifPresent(this::pedirUnidades));
        });
    }

    /** Unidades aplicadas de la aplicación elegida; luego sus insumos (núcleo: último precio, uno por insumo). */
    private void pedirUnidades(AplicacionElegible a) {
        TextField txt = new TextField();
        FormatosFX.aplicar(txt, FormatosFX.decimal(4, false));
        txt.setPromptText("p. ej. 1.5");
        Label ayuda = new Label((multiple ? "Unidades TOTALES de la aplicación en todas las melgas marcadas (se "
                + "reparten por plantas" : "Unidades de la aplicación hechas en esta melga (cada unidad lleva la dosis "
                + "del programa") + "; costo por unidad $" + DOS.format(a.costo()) + ").");
        ayuda.setWrapText(true);
        ayuda.getStyleClass().add("text-muted");
        VBox campos = new VBox(8, new Label("(" + a.id() + ") " + a.descripcion()), new Label("Unidades aplicadas"),
                txt, ayuda);
        var valido = Bindings.createBooleanBinding(() -> {
            var v = FormatosFX.leerDecimal(txt.getText());
            return v != null && v.signum() > 0;
        }, txt.textProperty());
        DialogosFX.formulario(this, "Agregar aplicación", campos, "Agregar", valido, () -> {
            double u = FormatosFX.leerDecimal(txt.getText()).doubleValue();
            ocupado.set(true);
            TareaFX.ejecutar(() -> servicio.aplicacion(a.id(), a.descripcion(), a.costo(), u), r -> {
                ocupado.set(false);
                tablaAplicaciones.getDatos().add(new FilaAplicacion(r));
                revisar();
            }, error -> {
                ocupado.set(false);
                if (error instanceof ErrorNegocio n) {
                    DialogosFX.avisar(this, "Agregar aplicación", n.getMessage());
                } else {
                    DialogosFX.fallo(this, "leer los insumos de la aplicación", error);
                }
            });
        });
        Platform.runLater(txt::requestFocus);
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(this).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }
}
