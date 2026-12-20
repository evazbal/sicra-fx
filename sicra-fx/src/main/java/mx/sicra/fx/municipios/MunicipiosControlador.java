package mx.sicra.fx.municipios;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import mx.sicra.core.municipios.DatosMunicipio;
import mx.sicra.core.municipios.Estado;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.municipios.MunicipioServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/** Controlador del catálogo de Municipios (Dashboard → Catálogos). */
public class MunicipiosControlador {

    @FXML private ComboBox<Estado> cmbFiltro;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Municipio> tabla;
    @FXML private Label lblTitulo;
    @FXML private FormularioMunicipioFX formulario;
    @FXML private Label lblUsos;
    @FXML private BarraAccionesFX barra;

    private final MunicipiosModelo modelo = new MunicipiosModelo();
    private final MunicipioServicio servicio = new MunicipioServicio();
    private List<Municipio> todos = List.of();

    @FXML
    private void initialize() {
        tabla.columnaTexto("Municipio", Municipio::nombre).setPrefWidth(210);
        tabla.columnaTexto("Estado", m -> m.estado() == null ? "— sin estado —" : m.estado()).setPrefWidth(120);
        tabla.columnaEntero("Predios", m -> m.usos().predios()).setPrefWidth(65);
        tabla.columnaEntero("Personal", m -> m.usos().personal()).setPrefWidth(70);
        tabla.columnaEntero("Contratos", m -> m.usos().contratos()).setPrefWidth(75);
        tabla.columnaEntero("Estaciones", m -> m.usos().estaciones()).setPrefWidth(75);
        tabla.filtrarCon(txtBuscar.textProperty(), m -> m.nombre() + " " + (m.estado() == null ? "" : m.estado()));
        tabla.setMensajeVacio("Cargando municipios…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " municipio" : " municipios");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, m) -> modelo.seleccionadoProperty().set(m));
        tabla.setAlActivar(m -> formulario.campoNombre().requestFocus());

        cmbFiltro.valueProperty().bindBidirectional(modelo.estadoFiltroProperty());
        cmbFiltro.setVisibleRowCount(14);
        modelo.estadoFiltroProperty().addListener((o, antes, e) -> mostrar(0));

        lblTitulo.textProperty().bind(modelo.tituloProperty());
        lblUsos.textProperty().bind(modelo.textoUsosProperty());

        barra.guardarHabilitadoProperty().bind(modelo.puedeGuardarProperty());
        barra.borrarHabilitadoProperty().bind(modelo.puedeBorrarProperty());
        barra.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);

        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(servicio::estados, estados -> {
            modelo.formulario().estados().setAll(estados);
            formulario.setEstados(estados);
            formulario.enlazar(modelo.formulario());
            List<Estado> filtro = new ArrayList<>();
            filtro.add(MunicipiosModelo.TODOS);
            filtro.add(MunicipiosModelo.SIN_ESTADO);
            filtro.addAll(estados);
            cmbFiltro.getItems().setAll(filtro);
            cmbFiltro.setValue(MunicipiosModelo.TODOS);
            cargar(0);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "cargar los estados", error);
        });
    }

    // ------------------------------------------------------------------ datos

    private void cargar(int idSeleccionar) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(servicio::listar, lista -> {
            modelo.ocupadoProperty().set(false);
            todos = lista;
            modelo.formulario().existentes().setAll(lista);
            mostrar(idSeleccionar);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            tabla.setMensajeVacio("No se pudieron cargar los municipios");
            DialogosFX.fallo(tabla, "cargar los municipios", error);
        });
    }

    /** Muestra los del filtro y selecciona {@code idSeleccionar} (0 = ninguno: formulario nuevo). */
    private void mostrar(int idSeleccionar) {
        tabla.setDatos(todos.stream().filter(modelo::pasaFiltro).toList());
        tabla.setMensajeVacio(todos.isEmpty() ? "Aún no hay municipios: capture uno y pulse Guardar"
                : "Ningún municipio coincide con el filtro");
        if (idSeleccionar == 0 || !tabla.seleccionar(m -> m.id() == idSeleccionar)) {
            nuevo();
        }
    }

    // ------------------------------------------------------------------ acciones

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        modelo.seleccionadoProperty().set(null);
        modelo.formulario().cargar(null, modelo.estadoParaNuevo());
        Platform.runLater(formulario.campoNombre()::requestFocus);
    }

    private void guardar() {
        if (!modelo.puedeGuardarProperty().get()) {
            return;
        }
        DatosMunicipio d = modelo.formulario().datos().orElseThrow();
        Municipio sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            ejecutar("guardar el municipio", () -> servicio.crear(d), "Municipio " + d.nombre() + " registrado");
        } else {
            ejecutar("guardar el municipio", () -> servicio.actualizar(sel.id(), d),
                    "Municipio " + d.nombre() + " actualizado");
        }
    }

    private void borrar() {
        Municipio sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        if (sel.usos().enUso()) {
            DialogosFX.avisar(tabla, "No se puede borrar el municipio",
                    sel.nombreCompleto() + " no se puede borrar: lo usan " + sel.usos().descripcion() + ".");
            return;
        }
        DialogosFX.confirmar(tabla, "Borrar municipio", "¿Borrar el municipio " + sel.nombreCompleto() + "?",
                "Borrar", true, () -> {
                    modelo.ocupadoProperty().set(true);
                    TareaFX.ejecutar(() -> { servicio.borrar(sel.id()); return sel; }, m -> {
                        DialogosFX.notificar(tabla, "Municipio " + m.nombreCompleto() + " borrado");
                        cargar(0);
                    }, error -> {
                        modelo.ocupadoProperty().set(false);
                        DialogosFX.fallo(tabla, "borrar el municipio", error);
                    });
                });
    }

    private void ejecutar(String accion, Callable<Municipio> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, m -> {
            DialogosFX.notificar(tabla, aviso);
            // Si el filtro no lo muestra (p. ej. "Sin estado" tras completarlo), se pasa a "Todos".
            if (!modelo.pasaFiltro(m)) {
                modelo.estadoFiltroProperty().set(MunicipiosModelo.TODOS);
            }
            cargar(m.id());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, accion, error);
        });
    }
}
