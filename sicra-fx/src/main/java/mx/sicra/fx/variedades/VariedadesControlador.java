package mx.sicra.fx.variedades;

import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import mx.sicra.core.cultivos.CatalogoCultivos;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.variedades.DatosVariedad;
import mx.sicra.core.variedades.UsosVariedad;
import mx.sicra.core.variedades.Variedad;
import mx.sicra.core.variedades.VariedadServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.ComboCultivoFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/** Controlador del catálogo de Variedades (Dashboard → Catálogos). */
public class VariedadesControlador {

    @FXML private ComboCultivoFX cmbFiltro;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<Variedad> tabla;
    @FXML private Label lblTitulo;
    @FXML private FormularioVariedadFX formulario;
    @FXML private Label lblUsos;
    @FXML private BarraAccionesFX barra;

    private final VariedadesModelo modelo = new VariedadesModelo();
    private final VariedadServicio servicio = new VariedadServicio();
    private final CatalogoCultivos cultivos = new CatalogoCultivos();
    private List<Variedad> todas = List.of();

    @FXML
    private void initialize() {
        tabla.columnaTexto("Variedad", Variedad::nombre).setPrefWidth(200);
        tabla.columnaTexto("Cultivo", Variedad::cultivo).setPrefWidth(85);
        tabla.columnaTexto("Tipo", v -> v.tipo().etiqueta()).setPrefWidth(80);
        tabla.columnaTexto("Obtentor", v -> v.obtentor() == null ? "" : v.obtentor()).setPrefWidth(110);
        tabla.columnaEntero("Días", Variedad::diasAMadurez).setPrefWidth(55);
        tabla.columnaEntero("Melgas", Variedad::melgas).setPrefWidth(65);
        tabla.filtrarCon(txtBuscar.textProperty(), v -> v.nombre() + " " + (v.obtentor() == null ? "" : v.obtentor()));
        tabla.setMensajeVacio("Cargando variedades…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " variedad" : " variedades");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, v) -> seleccionar(v));
        tabla.setAlActivar(v -> formulario.campoNombre().requestFocus());

        cmbFiltro.setIncluirTodos(true);
        cmbFiltro.valueProperty().addListener((o, antes, c) -> {
            modelo.cultivoFiltroProperty().set(cmbFiltro.cultivo());
            mostrar(0);
        });

        formulario.enlazar(modelo.formulario());
        lblTitulo.textProperty().bind(modelo.tituloProperty());
        lblUsos.textProperty().bind(Bindings.createStringBinding(modelo::textoUsos,
                modelo.seleccionadoProperty(), modelo.usosProperty()));
        modelo.motivoCultivoFijoProperty().addListener((o, a, m) -> formulario.setMotivoCultivoFijo(m));

        barra.guardarHabilitadoProperty().bind(modelo.puedeGuardarProperty());
        barra.borrarHabilitadoProperty().bind(modelo.puedeBorrarProperty());
        barra.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);

        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(cultivos::activos, lista -> {
            modelo.formulario().catalogo().setAll(lista);
            formulario.comboCultivo().setCultivos(lista);
            cmbFiltro.setCultivos(lista);
            cargar(0);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "cargar los cultivos", error);
        });
    }

    // ------------------------------------------------------------------ datos

    private void cargar(int idSeleccionar) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(() -> servicio.listar(null), lista -> {
            modelo.ocupadoProperty().set(false);
            todas = lista;
            modelo.formulario().existentes().setAll(lista);
            mostrar(idSeleccionar);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            tabla.setMensajeVacio("No se pudieron cargar las variedades");
            DialogosFX.fallo(tabla, "cargar las variedades", error);
        });
    }

    /** Muestra las del cultivo del filtro y selecciona {@code idSeleccionar} (0 = ninguna: formulario nuevo). */
    private void mostrar(int idSeleccionar) {
        Integer filtro = cmbFiltro.idFiltro();
        tabla.setDatos(todas.stream().filter(v -> filtro == null || v.idCultivo() == filtro).toList());
        tabla.setMensajeVacio(todas.isEmpty() ? "Aún no hay variedades: capture una y pulse Guardar"
                : "Ninguna variedad coincide con el filtro");
        if (idSeleccionar == 0 || !tabla.seleccionar(v -> v.id() == idSeleccionar)) {
            nuevo();
        }
    }

    private void seleccionar(Variedad v) {
        modelo.seleccionadoProperty().set(v);
        if (v == null) {
            return;
        }
        TareaFX.ejecutar(() -> servicio.usos(v.id()), u -> {
            if (modelo.seleccionadoProperty().get() == v) {
                modelo.usosProperty().set(u);
            }
        }, error -> { /* informativo; el servicio vuelve a verificar al guardar o borrar */ });
    }

    // ------------------------------------------------------------------ acciones

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        modelo.seleccionadoProperty().set(null);
        modelo.formulario().cargar(null, cmbFiltro.cultivo());
        Platform.runLater(formulario.campoNombre()::requestFocus);
    }

    private void guardar() {
        if (!modelo.puedeGuardarProperty().get()) {
            return;
        }
        DatosVariedad d = modelo.formulario().datos().orElseThrow();
        Variedad sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            ejecutar("guardar la variedad", () -> servicio.crear(d), "Variedad " + d.nombre() + " registrada");
            return;
        }
        int programas = modelo.programasARenombrar();
        Runnable actualizar = () -> ejecutar("guardar la variedad", () -> servicio.actualizar(sel.id(), d),
                "Variedad " + d.nombre() + " actualizada");
        if (programas > 0) {
            DialogosFX.confirmar(tabla, "Corregir el nombre de la variedad",
                    "La variedad " + sel.nombre() + " pasará a llamarse " + d.nombre() + ". También se corrige en "
                    + programas + (programas == 1 ? " programa nutricional" : " programas nutricionales")
                    + " que la tienen escrita igual; los que la mencionan junto con otras no se tocan.",
                    "Cambiar nombre", false, actualizar);
        } else {
            actualizar.run();
        }
    }

    private void borrar() {
        Variedad sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        UsosVariedad u = modelo.usosProperty().get();
        if (u != null && u.enUso()) {
            DialogosFX.avisar(tabla, "No se puede borrar la variedad",
                    "La variedad " + sel.nombre() + " no se puede borrar: la usan " + u.descripcion() + ".");
            return;
        }
        DialogosFX.confirmar(tabla, "Borrar variedad", "¿Borrar la variedad " + sel.nombre() + " (" + sel.cultivo()
                + ")?", "Borrar", true, () -> {
            modelo.ocupadoProperty().set(true);
            TareaFX.ejecutar(() -> { servicio.borrar(sel.id()); return sel; }, v -> {
                DialogosFX.notificar(tabla, "Variedad " + v.nombre() + " borrada");
                cargar(0);
            }, error -> {
                modelo.ocupadoProperty().set(false);
                DialogosFX.fallo(tabla, "borrar la variedad", error);
            });
        });
    }

    private void ejecutar(String accion, Callable<Variedad> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, v -> {
            DialogosFX.notificar(tabla, aviso);
            // Si el filtro no muestra su cultivo, se cambia el filtro para que la vea.
            Integer filtro = cmbFiltro.idFiltro();
            if (filtro != null && filtro != v.idCultivo()) {
                cmbFiltro.seleccionarId(v.idCultivo());
            }
            cargar(v.id());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, accion, error);
        });
    }

    /** Para pruebas: el cultivo elegido en el filtro. */
    Cultivo cultivoFiltro() {
        return cmbFiltro.cultivo();
    }
}
