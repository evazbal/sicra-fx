package mx.sicra.fx.ciclos;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.List;
import java.util.Locale;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.GridPane;
import mx.sicra.core.ciclos.Ciclo;
import mx.sicra.core.ciclos.CicloServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Controlador de la pantalla de Ciclos: enlaza la vista ({@code Ciclos.fxml}) con el {@link CiclosModelo} y
 * llama al {@link CicloServicio} (reglas y base de datos) en un hilo de fondo con {@link TareaFX}.
 */
public class CiclosControlador {

    private static final DecimalFormat HA =
            new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.of("es", "MX")));

    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Ciclo> tabla;
    @FXML private Label lblTitulo;
    @FXML private TextField txtNombre;
    @FXML private Label lblMensaje;
    @FXML private GridPane panelDetalle;
    @FXML private Label lblLotes;
    @FXML private Label lblSuperficie;
    @FXML private Label lblUsos;
    @FXML private BarraAccionesFX barra;

    private final CiclosModelo modelo = new CiclosModelo();
    private final CicloServicio servicio;

    public CiclosControlador() {
        this(new CicloServicio());
    }

    /** Para pruebas o para otra fuente de datos. */
    public CiclosControlador(CicloServicio servicio) {
        this.servicio = servicio;
    }

    @FXML
    private void initialize() {
        // Tabla
        tabla.columnaTexto("Ciclo", Ciclo::nombre);
        tabla.columnaEntero("Lotes", Ciclo::lotes);
        tabla.columnaEntero("Activos", Ciclo::lotesActivos);
        tabla.columnaDecimal("Superficie (ha)", Ciclo::superficie, 2);
        tabla.filtrarCon(txtBuscar.textProperty(), Ciclo::nombre);
        tabla.setMensajeVacio("Cargando ciclos…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(
                () -> tabla.filasVisibles().get() + (tabla.filasVisibles().get() == 1 ? " ciclo" : " ciclos"),
                tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, c) -> seleccionar(c));
        tabla.setAlActivar(c -> txtNombre.requestFocus());

        // Formulario
        txtNombre.setTextFormatter(FormatosFX.mascara(CiclosModelo.MASCARA));
        txtNombre.textProperty().bindBidirectional(modelo.nombreProperty());
        txtNombre.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && modelo.puedeGuardarProperty().get()) {
                guardar();
                e.consume();
            }
        });
        lblTitulo.textProperty().bind(modelo.tituloProperty());
        lblMensaje.textProperty().bind(modelo.mensajeProperty());
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());

        // Detalle del ciclo seleccionado
        panelDetalle.visibleProperty().bind(modelo.seleccionadoProperty().isNotNull());
        panelDetalle.managedProperty().bind(panelDetalle.visibleProperty());
        lblUsos.textProperty().bind(Bindings.createStringBinding(modelo::textoUsos,
                modelo.seleccionadoProperty(), modelo.usosProperty()));

        // Acciones
        barra.guardarHabilitadoProperty().bind(modelo.puedeGuardarProperty());
        barra.borrarHabilitadoProperty().bind(modelo.puedeBorrarProperty());
        barra.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);

        cargar(0);
    }

    // ------------------------------------------------------------------ datos

    /** Recarga la lista y selecciona el ciclo {@code idSeleccionar} (0 = ninguno). */
    private void cargar(int idSeleccionar) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(servicio::listar, lista -> {
            modelo.ocupadoProperty().set(false);
            mostrarLista(lista, idSeleccionar);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            tabla.setMensajeVacio("No se pudieron cargar los ciclos");
            DialogosFX.fallo(tabla, "cargar los ciclos", error);
        });
    }

    private void mostrarLista(List<Ciclo> lista, int idSeleccionar) {
        modelo.ciclos().setAll(lista);
        tabla.setDatos(lista);
        tabla.setMensajeVacio(lista.isEmpty() ? "Aún no hay ciclos: escriba uno y pulse Guardar"
                : "Ningún ciclo coincide con la búsqueda");
        if (idSeleccionar == 0 || !tabla.seleccionar(c -> c.id() == idSeleccionar)) {
            nuevo();
        }
    }

    private void seleccionar(Ciclo c) {
        modelo.seleccionadoProperty().set(c);
        if (c == null) {
            return;
        }
        lblLotes.setText(c.lotes() + (c.lotes() == 1 ? " lote" : " lotes") + " (" + c.lotesActivos()
                + (c.lotesActivos() == 1 ? " activo)" : " activos)"));
        lblSuperficie.setText(HA.format(c.superficie()) + " ha");
        TareaFX.ejecutar(() -> servicio.usos(c.id()), u -> {
            if (modelo.seleccionadoProperty().get() == c) {   // ignorar si ya se eligió otro
                modelo.usosProperty().set(u);
            }
        }, error -> { /* el detalle de usos es informativo; al borrar, el servicio vuelve a verificar */ });
    }

    // ------------------------------------------------------------------ acciones

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        modelo.seleccionadoProperty().set(null);
        Platform.runLater(txtNombre::requestFocus);
    }

    private void guardar() {
        if (!modelo.puedeGuardarProperty().get()) {
            return;
        }
        Ciclo sel = modelo.seleccionadoProperty().get();
        String nombre = modelo.nombreProperty().get();
        if (sel == null) {
            ejecutar("guardar el ciclo", () -> servicio.crear(nombre), "Ciclo " + nombre + " creado");
        } else if (modelo.renombraCicloConLotes()) {
            DialogosFX.confirmar(tabla, "Corregir el nombre del ciclo",
                    "El ciclo " + sel.nombre() + " pasará a llamarse " + nombre + ". El cambio se aplica también en "
                    + "sus " + sel.lotes() + (sel.lotes() == 1 ? " lote" : " lotes")
                    + " y en los programas nutricionales que lo usan.", "Cambiar nombre", false,
                    () -> ejecutar("cambiar el nombre del ciclo", () -> servicio.renombrar(sel.id(), nombre),
                            "Ciclo " + sel.nombre() + " → " + nombre));
        } else {
            ejecutar("cambiar el nombre del ciclo", () -> servicio.renombrar(sel.id(), nombre),
                    "Ciclo " + sel.nombre() + " → " + nombre);
        }
    }

    private void borrar() {
        Ciclo sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        var u = modelo.usosProperty().get();
        if (u != null && u.enUso()) {
            DialogosFX.avisar(tabla, "No se puede borrar el ciclo",
                    "El ciclo " + sel.nombre() + " no se puede borrar: lo usan " + u.descripcion() + ".");
            return;
        }
        DialogosFX.confirmar(tabla, "Borrar ciclo", "¿Borrar el ciclo " + sel.nombre() + "?", "Borrar", true, () -> {
            modelo.ocupadoProperty().set(true);
            TareaFX.ejecutar(() -> { servicio.borrar(sel.id()); return sel; }, c -> {
                DialogosFX.notificar(tabla, "Ciclo " + c.nombre() + " borrado");
                cargar(0);
            }, error -> {
                modelo.ocupadoProperty().set(false);
                DialogosFX.fallo(tabla, "borrar el ciclo", error);
            });
        });
    }

    /** Crea o renombra en segundo plano; al terminar avisa y recarga dejando seleccionado el ciclo. */
    private void ejecutar(String accion, java.util.concurrent.Callable<Ciclo> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, c -> {
            DialogosFX.notificar(tabla, aviso);
            cargar(c.id());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, accion, error);
        });
    }
}
