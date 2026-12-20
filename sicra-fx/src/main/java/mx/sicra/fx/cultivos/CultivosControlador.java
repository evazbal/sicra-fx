package mx.sicra.fx.cultivos;

import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import mx.sicra.core.cultivos.CultivosServicio;
import mx.sicra.core.cultivos.DatosCultivo;
import mx.sicra.core.cultivos.FichaCultivo;
import mx.sicra.core.cultivos.GrupoCultivo;
import mx.sicra.core.cultivos.UsoCultivo;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Controlador del Catálogo de cultivos (Dashboard → Catálogos, solo administradores): alta, edición (datos y
 * referencia de CE), baja / reactivar y eliminar si nada lo usa.
 */
public class CultivosControlador {

    @FXML private ComboBox<CultivosModelo.FiltroEstado> cmbEstado;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<FichaCultivo> tabla;
    @FXML private Label lblTitulo;
    @FXML private FormularioCultivoFX formulario;
    @FXML private Label lblUso;
    @FXML private BarraAccionesFX barra;
    private final Button btnEstado = new Button();

    private final CultivosModelo modelo = new CultivosModelo();
    private final CultivosServicio servicio = new CultivosServicio();
    private List<FichaCultivo> todos = List.of();

    @FXML
    private void initialize() {
        var id = tabla.columnaTexto("ID", f -> String.valueOf(f.id()));
        id.setComparator(java.util.Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(50);
        tabla.columnaTexto("Cultivo", FichaCultivo::nombre).setPrefWidth(150);
        tabla.columnaTexto("Nombre científico", f -> f.datos().nombreCientifico() == null ? ""
                : f.datos().nombreCientifico()).setPrefWidth(170);
        tabla.columnaTexto("Grupo", f -> f.grupo().nombre()).setPrefWidth(190);
        tabla.columnaEntero("Lotes", f -> registros(f, "lotes")).setPrefWidth(65);
        tabla.columnaTexto("Ref. CE", f -> f.datos().ce().tieneRangos() ? "Sí" : "—").setPrefWidth(70);
        tabla.columnaTexto("Estado", f -> f.activo() ? "Activo" : "De baja").setPrefWidth(75);
        tabla.setFilaAtenuada(f -> !f.activo());
        tabla.filtrarCon(txtBuscar.textProperty(), f -> f.id() + " " + f.nombre() + " "
                + (f.datos().nombreCientifico() == null ? "" : f.datos().nombreCientifico()) + " " + f.grupo().nombre());
        tabla.setMensajeVacio("Cargando cultivos…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " cultivo" : " cultivos");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, f) -> {
            modelo.seleccionadoProperty().set(f);
            if (f == null || antes == null || f.id() != antes.id()) {
                formulario.mostrarDatos();
            }
        });
        tabla.setAlActivar(f -> formulario.campoNombre().requestFocus());

        cmbEstado.getItems().setAll(CultivosModelo.FiltroEstado.values());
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
                "Reactivar".equals(modelo.textoCambiarEstadoProperty().get()) ? "mdi2c-check-circle-outline"
                        : "mdi2c-cancel"), modelo.textoCambiarEstadoProperty()));
        btnEstado.disableProperty().bind(modelo.puedeCambiarEstadoProperty().not());
        btnEstado.setOnAction(e -> cambiarEstado());
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnEstado);

        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(servicio::grupos, g -> {
            modelo.formulario().grupos().setAll(g);
            cargar(0);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "cargar los grupos de cultivo", error);
        });
    }

    private static int registros(FichaCultivo f, String tabla) {
        return f.usos().stream().filter(u -> u.tabla().equalsIgnoreCase(tabla)).mapToInt(UsoCultivo::registros).sum();
    }

    private int seleccionadoId() {
        FichaCultivo f = modelo.seleccionadoProperty().get();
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
            tabla.setMensajeVacio("No se pudieron cargar los cultivos");
            DialogosFX.fallo(tabla, "cargar los cultivos", error);
        });
    }

    private void mostrar(int idSeleccionar) {
        tabla.setDatos(todos.stream().filter(modelo::pasaFiltro).toList());
        tabla.setMensajeVacio(todos.isEmpty() ? "Aún no hay cultivos: capture uno y pulse Guardar"
                : "Ningún cultivo coincide con el filtro");
        if (idSeleccionar == 0 || !tabla.seleccionar(f -> f.id() == idSeleccionar)) {
            nuevo();
        }
    }

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        modelo.seleccionadoProperty().set(null);
        modelo.formulario().cargar(null);
        formulario.mostrarDatos();
        Platform.runLater(formulario.campoNombre()::requestFocus);
    }

    private void guardar() {
        if (!modelo.puedeGuardarProperty().get()) {
            return;
        }
        DatosCultivo d = modelo.formulario().datos().orElseThrow();
        FichaCultivo sel = modelo.seleccionadoProperty().get();
        if (sel != null) {
            ejecutar(() -> servicio.actualizar(sel.id(), d), "Datos de " + d.nombre() + " actualizados");
            return;
        }
        GrupoCultivo g = modelo.formulario().grupoProperty().get();
        DialogosFX.confirmar(tabla, "Registrar cultivo", "¿Registrar " + d.nombre() + " en el grupo " + g.nombre()
                + "?\n\n" + g.propiedades() + ".\n\nEl grupo ya no se podrá cambiar después.", "Registrar", false,
                () -> ejecutar(() -> servicio.crear(d), d.nombre() + " registrado"));
    }

    private void cambiarEstado() {
        FichaCultivo sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        if (!sel.activo()) {
            ejecutar(() -> servicio.reactivar(sel.id()), sel.nombre() + " reactivado");
            return;
        }
        DialogosFX.confirmar(tabla, "Dar de baja", "¿Dar de baja el cultivo " + sel.nombre() + "?\n\nDejará de "
                + "ofrecerse al registrar lotes; sus lotes, variedades y referencias se conservan. Puede reactivarlo "
                + "cuando vuelva a sembrarse.", "Dar de baja", false,
                () -> ejecutar(() -> servicio.darDeBaja(sel.id()), sel.nombre() + " dado de baja"));
    }

    private void eliminar() {
        FichaCultivo sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar cultivo", "¿Eliminar el cultivo " + sel.nombre() + " (ID " + sel.id()
                + ")?\n\nNada lo usa todavía; se borra también su referencia de CE. Esta acción no se puede deshacer.",
                "Eliminar", true, () -> {
                    modelo.ocupadoProperty().set(true);
                    TareaFX.ejecutar(() -> { servicio.eliminar(sel.id()); return sel; }, f -> {
                        DialogosFX.notificar(tabla, f.nombre() + " eliminado");
                        cargar(0);
                    }, error -> {
                        modelo.ocupadoProperty().set(false);
                        DialogosFX.fallo(tabla, "eliminar el cultivo", error);
                    });
                });
    }

    private void ejecutar(Callable<FichaCultivo> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, f -> {
            DialogosFX.notificar(tabla, aviso);
            if (!modelo.pasaFiltro(f)) {
                modelo.filtroEstadoProperty().set(CultivosModelo.FiltroEstado.TODOS);
            }
            cargar(f.id());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "guardar el cultivo", error);
        });
    }
}
