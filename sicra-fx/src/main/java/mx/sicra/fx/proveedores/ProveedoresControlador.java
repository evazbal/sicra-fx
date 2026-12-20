package mx.sicra.fx.proveedores;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import mx.sicra.core.proveedores.DatosProveedor;
import mx.sicra.core.proveedores.FichaProveedor;
import mx.sicra.core.proveedores.ProveedoresServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Controlador del catálogo de Proveedores (Dashboard → Catálogos): alta, edición, baja / reactivar, eliminar
 * si no tiene movimientos y listado PDF (lo arma la aplicación anfitriona).
 */
public class ProveedoresControlador {

    @FXML private ComboBox<ProveedoresModelo.FiltroEstado> cmbEstado;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private Button btnListado;
    @FXML private TablaFX<FichaProveedor> tabla;
    @FXML private Label lblTitulo;
    @FXML private FormularioProveedorFX formulario;
    @FXML private Label lblUso;
    @FXML private BarraAccionesFX barra;
    private final Button btnEstado = new Button();

    private final ProveedoresModelo modelo = new ProveedoresModelo();
    private final ProveedoresServicio servicio = new ProveedoresServicio();
    private List<FichaProveedor> todos = List.of();
    private BiConsumer<java.awt.Window, List<FichaProveedor>> listadoPdf;

    /** Llamar justo después de cargar el FXML; {@code listadoPdf} {@code null} = sin botón de listado. */
    void configurar(BiConsumer<java.awt.Window, List<FichaProveedor>> listadoPdf) {
        this.listadoPdf = listadoPdf;
        btnListado.setVisible(listadoPdf != null);
        btnListado.setManaged(listadoPdf != null);
    }

    @FXML
    private void initialize() {
        var id = tabla.columnaTexto("ID", f -> String.valueOf(f.id()));
        id.setComparator(java.util.Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(55);
        tabla.columnaTexto("Razón social", FichaProveedor::razonSocial).setPrefWidth(250);
        tabla.columnaTexto("Teléfono", f -> ProveedoresServicio.formatoTelefono(f.datos().telOficina1())).setPrefWidth(120);
        tabla.columnaTexto("Contacto", f -> f.datos().contacto()).setPrefWidth(150);
        tabla.columnaTexto("Correo", f -> f.datos().correoEmpresa()).setPrefWidth(170);
        tabla.columnaEntero("Entradas", FichaProveedor::entradas).setPrefWidth(85);
        var ultimo = tabla.columnaTexto("Último movimiento", f -> f.ultimoMovimiento() == null ? ""
                : ProveedoresModelo.FECHA.format(f.ultimoMovimiento()));
        ultimo.setComparator(java.util.Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5) + s.substring(0, 2)));
        ultimo.setPrefWidth(135);
        tabla.columnaTexto("Estado", f -> f.activo() ? "Activo" : "De baja").setPrefWidth(75);
        tabla.setFilaAtenuada(f -> !f.activo());
        tabla.filtrarCon(txtBuscar.textProperty(), f -> f.id() + " " + f.razonSocial() + " "
                + (f.datos().rfc() == null ? "" : f.datos().rfc()) + " " + f.datos().contacto() + " "
                + f.datos().correoEmpresa() + " " + f.datos().telOficina1());
        tabla.setMensajeVacio("Cargando proveedores…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " proveedor" : " proveedores");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, f) -> modelo.seleccionadoProperty().set(f));
        tabla.setAlActivar(f -> formulario.campoRazonSocial().requestFocus());

        cmbEstado.getItems().setAll(ProveedoresModelo.FiltroEstado.values());
        cmbEstado.valueProperty().bindBidirectional(modelo.filtroEstadoProperty());
        modelo.filtroEstadoProperty().addListener((o, a, b) -> mostrar(seleccionadoId()));

        formulario.enlazar(modelo.formulario());
        lblTitulo.textProperty().bind(modelo.tituloProperty());
        lblUso.textProperty().bind(modelo.textoUsoProperty());

        barra.getBorrar().setText("Eliminar");
        barra.guardarHabilitadoProperty().bind(modelo.puedeGuardarProperty());
        barra.borrarHabilitadoProperty().bind(modelo.puedeEliminarProperty());
        barra.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        btnEstado.textProperty().bind(modelo.textoCambiarEstadoProperty());
        btnEstado.graphicProperty().bind(Bindings.createObjectBinding(() -> new FontIcon(
                "Reactivar".equals(modelo.textoCambiarEstadoProperty().get()) ? "mdi2s-store-check-outline"
                        : "mdi2s-store-off-outline"), modelo.textoCambiarEstadoProperty()));
        btnEstado.disableProperty().bind(modelo.puedeCambiarEstadoProperty().not());
        btnEstado.setOnAction(e -> cambiarEstado());
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnEstado);
        btnListado.disableProperty().bind(modelo.ocupadoProperty().or(tabla.filasVisibles().isEqualTo(0)));
        cargar(0);
    }

    private int seleccionadoId() {
        FichaProveedor f = modelo.seleccionadoProperty().get();
        return f == null ? 0 : f.id();
    }

    private void cargar(int idSeleccionar) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(servicio::listar, lista -> {
            modelo.ocupadoProperty().set(false);
            todos = lista;
            modelo.formulario().existentes().setAll(lista);
            mostrar(idSeleccionar);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            tabla.setMensajeVacio("No se pudieron cargar los proveedores");
            DialogosFX.fallo(tabla, "cargar los proveedores", error);
        });
    }

    /** Muestra los del filtro y selecciona {@code idSeleccionar} (0 o fuera del filtro: formulario nuevo). */
    private void mostrar(int idSeleccionar) {
        tabla.setDatos(todos.stream().filter(modelo::pasaFiltro).toList());
        tabla.setMensajeVacio(todos.isEmpty() ? "Aún no hay proveedores: capture uno y pulse Guardar"
                : "Ningún proveedor coincide con el filtro");
        if (idSeleccionar == 0 || !tabla.seleccionar(f -> f.id() == idSeleccionar)) {
            nuevo();
        }
    }

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        modelo.seleccionadoProperty().set(null);
        modelo.formulario().cargar(null);
        Platform.runLater(formulario.campoRazonSocial()::requestFocus);
    }

    private void guardar() {
        if (!modelo.puedeGuardarProperty().get()) {
            return;
        }
        DatosProveedor d = modelo.formulario().datos().orElseThrow();
        FichaProveedor sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            ejecutar(() -> servicio.crear(d), d.razonSocial() + " registrado");
        } else {
            ejecutar(() -> servicio.actualizar(sel.id(), d), "Datos de " + d.razonSocial() + " actualizados");
        }
    }

    private void cambiarEstado() {
        FichaProveedor sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        if (!sel.activo()) {
            ejecutar(() -> servicio.reactivar(sel.id()), sel.razonSocial() + " reactivado");
            return;
        }
        DialogosFX.confirmar(tabla, "Dar de baja", "¿Dar de baja a " + sel.razonSocial() + "?\n\nDejará de aparecer "
                + "al elegir proveedor en entradas y devoluciones; conserva sus movimientos. Puede reactivarlo cuando "
                + "vuelva a comprarle.", "Dar de baja", false,
                () -> ejecutar(() -> servicio.darDeBaja(sel.id()), sel.razonSocial() + " dado de baja"));
    }

    private void eliminar() {
        FichaProveedor sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar proveedor", "¿Eliminar a " + sel.razonSocial() + " (ID " + sel.id()
                + ")?\n\nNo tiene movimientos. Esta acción no se puede deshacer.", "Eliminar", true, () -> {
                    modelo.ocupadoProperty().set(true);
                    TareaFX.ejecutar(() -> { servicio.eliminar(sel.id()); return sel; }, f -> {
                        DialogosFX.notificar(tabla, f.razonSocial() + " eliminado");
                        cargar(0);
                    }, error -> {
                        modelo.ocupadoProperty().set(false);
                        DialogosFX.fallo(tabla, "eliminar el proveedor", error);
                    });
                });
    }

    private void ejecutar(Callable<FichaProveedor> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, f -> {
            DialogosFX.notificar(tabla, aviso);
            if (!modelo.pasaFiltro(f)) {   // p. ej. una baja con el filtro «Activos»: se muestra en «todos»
                modelo.filtroEstadoProperty().set(ProveedoresModelo.FiltroEstado.TODOS);
            }
            cargar(f.id());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "guardar los datos del proveedor", error);
        });
    }

    /** Los proveedores que se ven (filtro y búsqueda), en el orden de la tabla. */
    @FXML
    private void listado() {
        if (listadoPdf == null) {
            return;
        }
        List<FichaProveedor> visibles = List.copyOf(tabla.getItems());
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> listadoPdf.accept(v, visibles)));
    }
}
