package mx.sicra.fx.tiposplanta;

import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import mx.sicra.core.cultivos.CatalogoCultivos;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.tiposplanta.DatosTipoPlanta;
import mx.sicra.core.tiposplanta.TipoPlanta;
import mx.sicra.core.tiposplanta.TipoPlantaServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.ComboCultivoFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;

/** Controlador del catálogo de Tipos de planta / material de siembra (Dashboard → Catálogos). */
public class TiposPlantaControlador {

    @FXML private ComboCultivoFX cmbFiltro;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<TipoPlanta> tabla;
    @FXML private Label lblTitulo;
    @FXML private FormularioTipoPlantaFX formulario;
    @FXML private Label lblUsos;
    @FXML private BarraAccionesFX barra;

    private final TiposPlantaModelo modelo = new TiposPlantaModelo();
    private final TipoPlantaServicio servicio = new TipoPlantaServicio();
    private final CatalogoCultivos cultivos = new CatalogoCultivos();
    private List<TipoPlanta> todos = List.of();

    @FXML
    private void initialize() {
        tabla.columnaTexto("Material de siembra", TipoPlanta::nombre).setPrefWidth(230);
        tabla.columnaTexto("Cultivo", TipoPlanta::cultivo).setPrefWidth(100);
        tabla.columnaDecimal("Peso medio (g)", TipoPlanta::pesoMedio, 2).setPrefWidth(110);
        tabla.columnaEntero("Melgas", TipoPlanta::melgas).setPrefWidth(70);
        tabla.filtrarCon(txtBuscar.textProperty(), TipoPlanta::nombre);
        tabla.setMensajeVacio("Cargando tipos de planta…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " material" : " materiales");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, t) -> seleccionar(t));
        tabla.setAlActivar(t -> formulario.campoNombre().requestFocus());

        cmbFiltro.setIncluirTodos(true);
        cmbFiltro.valueProperty().addListener((o, antes, c) -> {
            modelo.cultivoFiltroProperty().set(cmbFiltro.cultivo());
            mostrar(0);
        });

        formulario.enlazar(modelo.formulario());
        lblTitulo.textProperty().bind(modelo.tituloProperty());
        lblUsos.textProperty().bind(Bindings.createStringBinding(modelo::textoUsos,
                modelo.seleccionadoProperty(), modelo.melgasProperty()));
        modelo.motivoCultivoFijoProperty().addListener((o, a, m) -> formulario.setMotivoCultivoFijo(m));

        barra.guardarHabilitadoProperty().bind(modelo.puedeGuardarProperty());
        barra.borrarHabilitadoProperty().bind(modelo.puedeBorrarProperty());
        barra.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);

        modelo.ocupadoProperty().set(true);
        // Solo los cultivos que se siembran con material clasificado por tipo de planta.
        TareaFX.ejecutar(() -> cultivos.activos().stream().filter(Cultivo::requiereTipoPlanta).toList(), lista -> {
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
            todos = lista;
            modelo.formulario().existentes().setAll(lista);
            mostrar(idSeleccionar);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            tabla.setMensajeVacio("No se pudieron cargar los tipos de planta");
            DialogosFX.fallo(tabla, "cargar los tipos de planta", error);
        });
    }

    /** Muestra los del cultivo del filtro y selecciona {@code idSeleccionar} (0 = ninguno: formulario nuevo). */
    private void mostrar(int idSeleccionar) {
        Integer filtro = cmbFiltro.idFiltro();
        tabla.setDatos(todos.stream().filter(t -> filtro == null || t.idCultivo() == filtro).toList());
        tabla.setMensajeVacio(todos.isEmpty() ? "Aún no hay tipos de planta: capture uno y pulse Guardar"
                : "Ningún material coincide con el filtro");
        if (idSeleccionar == 0 || !tabla.seleccionar(t -> t.id() == idSeleccionar)) {
            nuevo();
        }
    }

    private void seleccionar(TipoPlanta t) {
        modelo.seleccionadoProperty().set(t);
        if (t == null) {
            return;
        }
        TareaFX.ejecutar(() -> servicio.melgas(t.id()), n -> {
            if (modelo.seleccionadoProperty().get() == t) {
                modelo.melgasProperty().set(n);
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
        DatosTipoPlanta d = modelo.formulario().datos().orElseThrow();
        TipoPlanta sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            ejecutar("guardar el tipo de planta", () -> servicio.crear(d), d.nombre() + " registrado");
        } else {
            ejecutar("guardar el tipo de planta", () -> servicio.actualizar(sel.id(), d), d.nombre() + " actualizado");
        }
    }

    private void borrar() {
        TipoPlanta sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        Integer n = modelo.melgasProperty().get();
        if (n != null && n > 0) {
            DialogosFX.avisar(tabla, "No se puede borrar el material",
                    sel.nombre() + " no se puede borrar: lo usan " + TipoPlantaServicio.textoMelgas(n) + ".");
            return;
        }
        DialogosFX.confirmar(tabla, "Borrar material de siembra", "¿Borrar " + sel.nombre() + " (" + sel.cultivo()
                + ")?", "Borrar", true, () -> {
            modelo.ocupadoProperty().set(true);
            TareaFX.ejecutar(() -> { servicio.borrar(sel.id()); return sel; }, t -> {
                DialogosFX.notificar(tabla, t.nombre() + " borrado");
                cargar(0);
            }, error -> {
                modelo.ocupadoProperty().set(false);
                DialogosFX.fallo(tabla, "borrar el tipo de planta", error);
            });
        });
    }

    private void ejecutar(String accion, Callable<TipoPlanta> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, t -> {
            DialogosFX.notificar(tabla, aviso);
            // Si el filtro no muestra su cultivo, se cambia el filtro para que se vea.
            Integer filtro = cmbFiltro.idFiltro();
            if (filtro != null && filtro != t.idCultivo()) {
                cmbFiltro.seleccionarId(t.idCultivo());
            }
            cargar(t.id());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, accion, error);
        });
    }
}
