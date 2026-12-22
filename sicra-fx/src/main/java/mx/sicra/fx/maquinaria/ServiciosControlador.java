package mx.sicra.fx.maquinaria;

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
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import mx.sicra.core.maquinaria.AplicaA;
import mx.sicra.core.maquinaria.MaquinariaServicio;
import mx.sicra.core.maquinaria.ServicioMtto;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/** Pestaña Catálogo de servicios de mantenimiento (global, compartido por toda la flota). */
public class ServiciosControlador {

    @FXML private CheckBox chkInactivos;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<ServicioMtto> tabla;
    @FXML private Label lblTitulo;
    @FXML private TextField txtNombre;
    @FXML private ComboBox<AplicaA> cmbAplicaA;
    @FXML private TextArea txtDescripcion;
    @FXML private Label lblMensaje;
    @FXML private Label lblUso;
    @FXML private BarraAccionesFX barra;

    private final FormularioServicio formulario = new FormularioServicio();
    private final MaquinariaServicio servicio = new MaquinariaServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final Button btnEstado = new Button();
    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);
    private List<ServicioMtto> todos = List.of();

    @FXML
    private void initialize() {
        tabla.columnaTexto("Servicio", ServicioMtto::nombre).setPrefWidth(250);
        tabla.columnaTexto("Aplica a", s -> s.datos().aplicaA().etiqueta()).setPrefWidth(140);
        tabla.columnaEntero("Planes", ServicioMtto::planes).setPrefWidth(70);
        tabla.columnaEntero("Realizados", ServicioMtto::mantenimientos).setPrefWidth(90);
        tabla.columnaEntero("Perfiles", ServicioMtto::perfiles).setPrefWidth(70);
        tabla.columnaTexto("Estado", s -> s.activo() ? "Activo" : "Inactivo").setPrefWidth(80);
        tabla.setFilaAtenuada(s -> !s.activo());
        tabla.filtrarCon(txtBuscar.textProperty(), s -> s.nombre() + " " + s.datos().descripcion());
        tabla.setMensajeVacio("Cargando servicios…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " servicio" : " servicios");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, s) -> formulario.cargar(s));
        tabla.setAlActivar(s -> txtNombre.requestFocus());
        chkInactivos.selectedProperty().addListener((o, a, b) -> mostrar(seleccionadoId()));

        txtNombre.setTextFormatter(FormatosFX.texto(80, false));
        txtNombre.textProperty().bindBidirectional(formulario.nombreProperty());
        cmbAplicaA.getItems().setAll(AplicaA.values());
        cmbAplicaA.valueProperty().bindBidirectional(formulario.aplicaAProperty());
        txtDescripcion.setTextFormatter(FormatosFX.texto(255, false));
        txtDescripcion.textProperty().bindBidirectional(formulario.descripcionProperty());
        lblMensaje.textProperty().bind(formulario.mensajeProperty());
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());

        var sel = formulario.originalProperty();
        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> sel.get() == null ? "Servicio nuevo"
                : sel.get().nombre(), sel));
        lblUso.textProperty().bind(Bindings.createStringBinding(() -> {
            ServicioMtto s = sel.get();
            if (s == null) {
                return "«Aplica a» solo filtra qué servicios se ofrecen para cada tipo de equipo; no impide usarlo.";
            }
            return s.usos() == 0 ? "Sin uso: se puede eliminar."
                    : "Lo usan " + MaquinariaServicio.usos(s) + ". No se puede eliminar; desactívelo para que deje "
                    + "de ofrecerse.";
        }, sel));

        barra.getBorrar().setText("Eliminar");
        barra.guardarHabilitadoProperty().bind(formulario.cambiadoProperty().and(formulario.mensajeProperty()
                .isEmpty()).and(ocupado.not()));
        barra.borrarHabilitadoProperty().bind(Bindings.createBooleanBinding(() -> sel.get() != null
                && sel.get().usos() == 0, sel).and(ocupado.not()));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        btnEstado.textProperty().bind(Bindings.createStringBinding(() -> sel.get() != null && !sel.get().activo()
                ? "Reactivar" : "Desactivar", sel));
        btnEstado.graphicProperty().bind(Bindings.createObjectBinding(() -> new FontIcon(sel.get() != null
                && !sel.get().activo() ? "mdi2c-check-circle-outline" : "mdi2c-cancel"), sel));
        btnEstado.disableProperty().bind(sel.isNull().or(ocupado));
        btnEstado.setOnAction(e -> cambiarEstado());
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnEstado);
    }

    void configurar(OpcionesMaquinaria op) {
        this.opciones = op;
        cargar(0);
    }

    boolean sucio() {
        return formulario.cambiadoProperty().get();
    }

    private int seleccionadoId() {
        ServicioMtto s = formulario.originalProperty().get();
        return s == null ? 0 : s.id();
    }

    private void cargar(int idSeleccionar) {
        ocupado.set(true);
        TareaFX.ejecutar(servicio::servicios, lista -> {
            ocupado.set(false);
            todos = lista;
            formulario.existentes().setAll(lista);
            mostrar(idSeleccionar);
        }, error -> {
            ocupado.set(false);
            tabla.setMensajeVacio("No se pudo cargar el catálogo");
            DialogosFX.fallo(tabla, "cargar el catálogo de servicios", error);
        });
    }

    private void mostrar(int idSeleccionar) {
        tabla.setDatos(todos.stream().filter(s -> chkInactivos.isSelected() || s.activo()).toList());
        tabla.setMensajeVacio(todos.isEmpty() ? "Aún no hay servicios: capture uno y pulse Guardar"
                : "Ningún servicio coincide con la búsqueda");
        if (idSeleccionar == 0 || !tabla.seleccionar(s -> s.id() == idSeleccionar)) {
            nuevo();
        }
    }

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        formulario.cargar(null);
        Platform.runLater(txtNombre::requestFocus);
    }

    private void guardar() {
        if (!barra.guardarHabilitadoProperty().get()) {
            return;
        }
        var d = formulario.datos().orElseThrow();
        ServicioMtto sel = formulario.originalProperty().get();
        if (sel == null) {
            ejecutar(() -> servicio.crearServicio(d), "INSERT", "Servicio «" + d.nombre() + "» agregado");
        } else {
            ejecutar(() -> servicio.actualizarServicio(sel.id(), d), "UPDATE", "Servicio «" + d.nombre() + "» actualizado");
        }
    }

    private void cambiarEstado() {
        ServicioMtto sel = formulario.originalProperty().get();
        if (sel == null) {
            return;
        }
        if (!sel.activo()) {
            ejecutar(() -> servicio.reactivarServicio(sel.id()), "UPDATE", "«" + sel.nombre() + "» reactivado");
            return;
        }
        DialogosFX.confirmar(tabla, "Desactivar servicio", "¿Desactivar «" + sel.nombre() + "»?\n\nDeja de "
                + "ofrecerse en planes, perfiles y órdenes nuevas; lo ya registrado lo conserva.", "Desactivar", false,
                () -> ejecutar(() -> servicio.desactivarServicio(sel.id()), "UPDATE", "«" + sel.nombre() + "» desactivado"));
    }

    private void eliminar() {
        ServicioMtto sel = formulario.originalProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar servicio", "¿Eliminar «" + sel.nombre() + "» del catálogo?\n\nNo lo "
                + "usa ningún plan, orden ni perfil. Esta acción no se puede deshacer.", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        servicio.eliminarServicio(sel.id());
                        auditar("DELETE", sel.id());
                        return sel;
                    }, s -> {
                        DialogosFX.notificar(tabla, "«" + s.nombre() + "» eliminado");
                        cargar(0);
                    }, error -> {
                        ocupado.set(false);
                        DialogosFX.fallo(tabla, "eliminar el servicio", error);
                    });
                });
    }

    private void ejecutar(Callable<ServicioMtto> trabajo, String operacion, String aviso) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            ServicioMtto s = trabajo.call();
            auditar(operacion, s.id());
            return s;
        }, s -> {
            DialogosFX.notificar(tabla, aviso);
            if (!s.activo() && !chkInactivos.isSelected()) {
                chkInactivos.setSelected(true);
            }
            cargar(s.id());
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "guardar el servicio", error);
        });
    }

    private void auditar(String operacion, int id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar("catalogo_servicio_mtto", operacion, id);
        }
    }
}
