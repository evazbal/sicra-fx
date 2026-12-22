package mx.sicra.fx.maquinaria;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import mx.sicra.core.maquinaria.Equipo;
import mx.sicra.core.maquinaria.EstatusEquipo;
import mx.sicra.core.maquinaria.MaquinariaServicio;
import mx.sicra.core.maquinaria.TipoEquipo;
import mx.sicra.core.maquinaria.UnidadUso;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/** Pestaña Inventario de flota: alta, edición, baja / reactivar, eliminar sin usos y ficha del equipo. */
public class InventarioControlador {

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private CheckBox chkBajas;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Equipo> tabla;
    @FXML private Label lblTitulo;
    @FXML private GridPane form;
    @FXML private Label lblMensaje;
    @FXML private Label lblUso;
    @FXML private Button btnFicha;
    @FXML private BarraAccionesFX barra;

    private final FormularioEquipo formulario = new FormularioEquipo();
    private final MaquinariaServicio servicio = new MaquinariaServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final Button btnEstado = new Button();
    private final TextField txtNoEconomico = new TextField();
    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);
    private List<Equipo> todos = List.of();

    @FXML
    private void initialize() {
        tabla.columnaTexto("No. econ.", Equipo::noEconomico).setComparator(
                mx.sicra.core.melgas.MelgasSeleccionServicio::natural);
        tabla.getColumns().get(0).setPrefWidth(85);
        tabla.columnaTexto("Marca y modelo", e -> (e.datos().marca() + " " + e.datos().modelo()).trim())
                .setPrefWidth(190);
        tabla.columnaTexto("Tipo", e -> e.datos().tipo().etiqueta()).setPrefWidth(95);
        tabla.columnaTexto("Medidor", e -> e.datos().unidad().llevaLecturas() ? e.datos().unidad().abreviatura()
                : "—").setPrefWidth(70);
        var anio = tabla.columnaTexto("Año", e -> e.datos().anio() == null ? "" : String.valueOf(e.datos().anio()));
        anio.getStyleClass().add("alinear-derecha");
        anio.setPrefWidth(60);
        var lectura = tabla.columnaTexto("Última lectura", InventarioControlador::ultimaLectura);
        lectura.getStyleClass().add("alinear-derecha");
        lectura.setComparator(Comparator.comparingDouble(InventarioControlador::numero));
        lectura.setPrefWidth(150);
        tabla.columnaTexto("Estatus", e -> e.datos().estatus().etiqueta()).setPrefWidth(85);
        tabla.setFilaAtenuada(Equipo::deBaja);
        tabla.filtrarCon(txtBuscar.textProperty(), e -> e.noEconomico() + " " + e.datos().marca() + " "
                + e.datos().modelo() + " " + e.datos().tipo().etiqueta() + " " + e.datos().observaciones());
        tabla.setMensajeVacio("Cargando la flota…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " equipo" : " equipos");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, e) -> formulario.cargar(e));
        tabla.setAlActivar(e -> txtNoEconomico.requestFocus());
        chkBajas.selectedProperty().addListener((o, a, b) -> mostrar(seleccionadoId()));

        construirFormulario();
        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> formulario.originalProperty().get() == null
                ? "Equipo nuevo" : "Equipo " + formulario.originalProperty().get().etiqueta(),
                formulario.originalProperty()));
        lblMensaje.textProperty().bind(formulario.mensajeProperty());
        ocultarSiVacio(lblMensaje);
        lblUso.textProperty().bind(Bindings.createStringBinding(this::textoUso, formulario.originalProperty()));

        var sel = formulario.originalProperty();
        barra.getBorrar().setText("Eliminar");
        barra.guardarHabilitadoProperty().bind(formulario.cambiadoProperty().and(formulario.mensajeProperty()
                .isEmpty()).and(ocupado.not()));
        barra.borrarHabilitadoProperty().bind(Bindings.createBooleanBinding(() -> sel.get() != null
                && sel.get().usos() == 0, sel).and(ocupado.not()));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        btnEstado.textProperty().bind(Bindings.createStringBinding(() -> sel.get() != null && sel.get().deBaja()
                ? "Reactivar" : "Dar de baja", sel));
        btnEstado.graphicProperty().bind(Bindings.createObjectBinding(() -> new FontIcon(sel.get() != null
                && sel.get().deBaja() ? "mdi2c-check-circle-outline" : "mdi2a-archive-arrow-down-outline"), sel));
        btnEstado.disableProperty().bind(sel.isNull().or(ocupado));
        btnEstado.setOnAction(e -> cambiarEstado());
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnEstado);
        btnFicha.disableProperty().bind(sel.isNull().or(ocupado));
    }

    /** Llamar al construir la ventana. */
    void configurar(OpcionesMaquinaria op) {
        this.opciones = op;
        btnFicha.setVisible(op.ficha() != null);
        btnFicha.setManaged(op.ficha() != null);
        cargar(0);
    }

    private void construirFormulario() {
        txtNoEconomico.setTextFormatter(FormatosFX.texto(20, true));
        txtNoEconomico.setPromptText("p. ej. 4 o T-04");
        txtNoEconomico.textProperty().bindBidirectional(formulario.noEconomicoProperty());
        ComboBox<TipoEquipo> cmbTipo = new ComboBox<>();
        cmbTipo.getItems().setAll(TipoEquipo.values());
        cmbTipo.valueProperty().bindBidirectional(formulario.tipoProperty());
        ComboBox<UnidadUso> cmbUnidad = new ComboBox<>();
        cmbUnidad.getItems().setAll(UnidadUso.values());
        cmbUnidad.valueProperty().bindBidirectional(formulario.unidadProperty());
        cmbUnidad.disableProperty().bind(formulario.unidadFijaProperty());
        ComboBox<EstatusEquipo> cmbEstatus = new ComboBox<>();
        // «De baja» solo se muestra (se cambia con Dar de baja / Reactivar): en la lista aparece deshabilitado.
        // No se cambian los elementos del combo: eso borra el valor y el equipo «se reactivaría» al guardar.
        cmbEstatus.getItems().setAll(EstatusEquipo.values());
        cmbEstatus.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(EstatusEquipo e, boolean vacio) {
                super.updateItem(e, vacio);
                setText(vacio || e == null ? null : e.toString());
                setDisable(e == EstatusEquipo.BAJA);
            }
        });
        cmbEstatus.valueProperty().bindBidirectional(formulario.estatusProperty());
        cmbEstatus.disableProperty().bind(formulario.estatusProperty().isEqualTo(EstatusEquipo.BAJA));
        TextField txtMarca = campo(formulario.marcaProperty(), FormatosFX.texto(50, true), "p. ej. JOHN DEERE");
        TextField txtModelo = campo(formulario.modeloProperty(), FormatosFX.texto(50, true), "p. ej. 6403");
        TextField txtAnio = campo(formulario.anioProperty(), FormatosFX.entero(4), "Opcional");
        DatePicker dpAdq = new DatePicker();
        dpAdq.setPromptText("Opcional");
        dpAdq.valueProperty().bindBidirectional(formulario.adquisicionProperty());
        TextField txtValor = campo(formulario.valorProperty(), FormatosFX.decimal(2, false), "Opcional");
        txtValor.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        TextField txtVida = campo(formulario.vidaUtilProperty(), FormatosFX.entero(2), "Vacía = la del tipo");
        TextField txtObs = campo(formulario.observacionesProperty(), FormatosFX.texto(255, false), "Opcional");
        Label lblUnidadFija = new Label("Fija: el equipo ya tiene lecturas o planes por uso en esta unidad.");
        lblUnidadFija.getStyleClass().add("text-muted");
        lblUnidadFija.setWrapText(true);
        lblUnidadFija.setMinHeight(Region.USE_PREF_SIZE);
        lblUnidadFija.visibleProperty().bind(formulario.unidadFijaProperty());
        lblUnidadFija.managedProperty().bind(formulario.unidadFijaProperty());

        int r = 0;
        fila(r++, "No. económico *", txtNoEconomico);
        fila(r++, "Tipo *", cmbTipo);
        fila(r++, "Medidor *", cmbUnidad);
        form.add(lblUnidadFija, 1, r++);
        fila(r++, "Estatus", cmbEstatus);
        fila(r++, "Marca", txtMarca);
        fila(r++, "Modelo", txtModelo);
        fila(r++, "Año del modelo", txtAnio);
        fila(r++, "Adquisición", dpAdq);
        fila(r++, "Valor ($)", txtValor);
        fila(r++, "Vida útil (años)", txtVida);
        fila(r, "Observaciones", txtObs);
    }

    private static TextField campo(javafx.beans.property.StringProperty p, javafx.scene.control.TextFormatter<?> f,
            String ayuda) {
        TextField t = new TextField();
        t.setTextFormatter(f);
        t.setPromptText(ayuda);
        t.textProperty().bindBidirectional(p);
        return t;
    }

    private void fila(int r, String etiqueta, Region campo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        form.add(l, 0, r);
        form.add(campo, 1, r);
    }

    private static void ocultarSiVacio(Label l) {
        l.managedProperty().bind(l.textProperty().isNotEmpty());
        l.visibleProperty().bind(l.managedProperty());
    }

    static String ultimaLectura(Equipo e) {
        if (!e.datos().unidad().llevaLecturas()) {
            return "sin medidor";
        }
        if (e.ultimaLectura() == null) {
            return "sin lecturas";
        }
        java.text.NumberFormat f = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("es-MX"));
        f.setMaximumFractionDigits(1);
        return f.format(e.ultimaLectura()) + " " + e.datos().unidad().abreviatura() + "  ("
                + FECHA.format(e.fechaUltimaLectura()) + ")";
    }

    private static double numero(String s) {
        int i = s.indexOf(' ');
        try {
            return i <= 0 ? -1 : Double.parseDouble(s.substring(0, i).replace(",", ""));
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private String textoUso() {
        Equipo e = formulario.originalProperty().get();
        if (e == null) {
            return "* Obligatorio. Los implementos sin motor (rastras, subsoladores…) van «Sin medidor»: no llevan "
                    + "lecturas y sus planes son por calendario.";
        }
        return (e.usos() == 0 ? "Sin registros: se puede eliminar." : "Tiene " + MaquinariaServicio.usos(e)
                + ". No se puede eliminar; si ya no se usa, dele de baja y conserva su historial.");
    }

    // ------------------------------------------------------------------ datos

    private int seleccionadoId() {
        Equipo e = formulario.originalProperty().get();
        return e == null ? 0 : e.id();
    }

    private void cargar(int idSeleccionar) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.equipos(opciones.idEmpresa()), lista -> {
            ocupado.set(false);
            todos = lista;
            formulario.existentes().setAll(lista);
            mostrar(idSeleccionar);
        }, error -> {
            ocupado.set(false);
            tabla.setMensajeVacio("No se pudo cargar la flota");
            DialogosFX.fallo(tabla, "cargar la flota", error);
        });
    }

    private void mostrar(int idSeleccionar) {
        tabla.setDatos(todos.stream().filter(e -> chkBajas.isSelected() || !e.deBaja()).toList());
        tabla.setMensajeVacio(todos.isEmpty() ? "Aún no hay equipos: capture uno y pulse Guardar"
                : "Ningún equipo coincide con la búsqueda");
        if (idSeleccionar == 0 || !tabla.seleccionar(e -> e.id() == idSeleccionar)) {
            nuevo();
        }
    }

    /** Recarga la flota conservando el equipo elegido (al volver a la pestaña); no si hay cambios sin guardar. */
    void refrescar() {
        if (!sucio() && !ocupado.get()) {
            cargar(seleccionadoId());
        }
    }

    /** {@code true} si hay captura sin guardar. */
    boolean sucio() {
        return formulario.cambiadoProperty().get();
    }

    // ------------------------------------------------------------------ acciones

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        formulario.cargar(null);
        Platform.runLater(txtNoEconomico::requestFocus);
    }

    private void guardar() {
        if (!barra.guardarHabilitadoProperty().get()) {
            return;
        }
        var d = formulario.datos().orElseThrow();
        Equipo sel = formulario.originalProperty().get();
        if (sel == null) {
            ejecutar(() -> servicio.crear(opciones.idEmpresa(), d), "INSERT", "Equipo " + d.noEconomico() + " registrado");
        } else {
            ejecutar(() -> servicio.actualizar(sel.id(), d), "UPDATE", "Equipo " + d.noEconomico() + " actualizado");
        }
    }

    private void cambiarEstado() {
        Equipo sel = formulario.originalProperty().get();
        if (sel == null) {
            return;
        }
        if (sel.deBaja()) {
            ejecutar(() -> servicio.reactivar(sel.id()), "UPDATE", "Equipo " + sel.etiqueta() + " reactivado");
            return;
        }
        DialogosFX.confirmar(tabla, "Dar de baja", "¿Dar de baja el equipo " + sel.etiqueta() + "?\n\nDeja de "
                + "aparecer en lecturas, planes, órdenes y alertas; conserva su historial y sus costos. Puede "
                + "reactivarlo después.", "Dar de baja", false,
                () -> ejecutar(() -> servicio.darDeBaja(sel.id()), "UPDATE", "Equipo " + sel.etiqueta() + " dado de baja"));
    }

    private void eliminar() {
        Equipo sel = formulario.originalProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar equipo", "¿Eliminar el equipo " + sel.etiqueta() + "?\n\nNo tiene "
                + "registros. Esta acción no se puede deshacer.", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        servicio.eliminar(sel.id());
                        auditar("DELETE", sel.id());
                        return sel;
                    }, e -> {
                        DialogosFX.notificar(tabla, "Equipo " + e.etiqueta() + " eliminado");
                        cargar(0);
                    }, error -> {
                        ocupado.set(false);
                        DialogosFX.fallo(tabla, "eliminar el equipo", error);
                    });
                });
    }

    private void ejecutar(Callable<Equipo> trabajo, String operacion, String aviso) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            Equipo e = trabajo.call();
            auditar(operacion, e.id());
            return e;
        }, e -> {
            DialogosFX.notificar(tabla, aviso);
            if (e.deBaja() && !chkBajas.isSelected()) {
                chkBajas.setSelected(true);   // que se vea el que se acaba de dar de baja
            }
            cargar(e.id());
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "guardar el equipo", error);
        });
    }

    private void auditar(String operacion, int id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar("maquinaria", operacion, id);
        }
    }

    @FXML
    private void ficha() {
        Equipo sel = formulario.originalProperty().get();
        if (sel == null || opciones.ficha() == null) {
            return;
        }
        VentanaFX.de(tabla).ifPresent(w -> javax.swing.SwingUtilities.invokeLater(
                () -> opciones.ficha().mostrar(w, sel.id())));
    }
}
