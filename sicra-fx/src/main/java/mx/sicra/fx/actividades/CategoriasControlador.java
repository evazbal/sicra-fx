package mx.sicra.fx.actividades;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.StringBinding;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.VBox;
import mx.sicra.core.actividades.Actividad;
import mx.sicra.core.actividades.Categoria;
import mx.sicra.core.actividades.CategoriasServicio;
import mx.sicra.core.actividades.DatosActividad;
import mx.sicra.core.actividades.DatosCategoria;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Controlador de Categorías de inversión y actividades (Dashboard → Catálogos): categorías a la izquierda,
 * actividades de la categoría elegida a la derecha; alta, edición, mover actividad, baja/reactivar y eliminar.
 */
public class CategoriasControlador {

    @FXML private ComboBox<CategoriasModelo.FiltroEstado> cmbEstado;
    @FXML private SplitPane split;
    @FXML private VBox colCategorias;
    @FXML private VBox colActividades;
    @FXML private TextField txtBuscarCat;
    @FXML private Label lblConteoCat;
    @FXML private TablaFX<Categoria> tablaCat;
    @FXML private Label lblTituloCat;
    @FXML private FormularioCategoriaFX formCat;
    @FXML private Label lblUsoCat;
    @FXML private BarraAccionesFX barraCat;
    @FXML private Label lblTituloActs;
    @FXML private TextField txtBuscarAct;
    @FXML private Label lblConteoAct;
    @FXML private TablaFX<Actividad> tablaAct;
    @FXML private Label lblTituloAct;
    @FXML private FormularioActividadFX formAct;
    @FXML private Label lblUsoAct;
    @FXML private BarraAccionesFX barraAct;
    private final Button btnEstadoCat = new Button();
    private final Button btnEstadoAct = new Button();

    private final CategoriasModelo modelo = new CategoriasModelo();
    private final CategoriasServicio servicio = new CategoriasServicio();
    private List<Categoria> categorias = List.of();
    private List<Actividad> actividades = List.of();

    @FXML
    private void initialize() {
        cmbEstado.getItems().setAll(CategoriasModelo.FiltroEstado.values());
        cmbEstado.valueProperty().bindBidirectional(modelo.filtroEstadoProperty());
        modelo.filtroEstadoProperty().addListener((o, a, b) -> mostrarCategorias(idCategoria(), idActividad()));
        DivisorFX.recordar(split, "categorias-inversion", 0.47);
        iniciarCategorias();
        iniciarActividades();
        tablaCat.sceneProperty().addListener((o, a, escena) -> { if (escena != null) Platform.runLater(() -> atajos(escena)); });
        cargar(0, 0);
    }

    // ================================================================== categorías

    private void iniciarCategorias() {
        tablaCat.columnaTexto("Categoría", Categoria::nombre).setPrefWidth(250);
        tablaCat.columnaTexto("Tipo", c -> c.distribuible() ? "Distribuible" : "").setPrefWidth(95);
        tablaCat.columnaEntero("Actividades", Categoria::actividadesActivas).setPrefWidth(90);
        tablaCat.columnaEntero("Usos", Categoria::usos).setPrefWidth(70);
        tablaCat.setFilaAtenuada(c -> !c.activo());
        tablaCat.filtrarCon(txtBuscarCat.textProperty(), c -> c.nombre() + " " + c.datos().descripcion());
        tablaCat.setMensajeVacio("Cargando categorías…");
        lblConteoCat.textProperty().bind(conteo(tablaCat, " categoría", " categorías"));
        tablaCat.seleccionado().addListener((o, a, c) -> {
            modelo.categoriaProperty().set(c);
            mostrarActividades(0);
        });
        tablaCat.setAlActivar(c -> formCat.campoNombre().requestFocus());
        formCat.enlazar(modelo.formCategoria());
        lblTituloCat.textProperty().bind(modelo.tituloCategoriaProperty());
        lblUsoCat.textProperty().bind(modelo.usoCategoriaProperty());

        BarraAccionesFX.ocultar(barraCat.getCerrar());
        barraCat.getBorrar().setText("Eliminar");
        barraCat.guardarHabilitadoProperty().bind(modelo.puedeGuardarCategoriaProperty());
        barraCat.borrarHabilitadoProperty().bind(modelo.puedeEliminarCategoriaProperty());
        barraCat.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barraCat.setOnNuevo(this::nuevaCategoria);
        barraCat.setOnGuardar(this::guardarCategoria);
        barraCat.setOnBorrar(this::eliminarCategoria);
        botonEstado(btnEstadoCat, barraCat, modelo.textoEstadoCategoriaProperty());
        btnEstadoCat.disableProperty().bind(modelo.puedeCambiarCategoriaProperty().not());
        btnEstadoCat.setOnAction(e -> cambiarEstadoCategoria());
    }

    private void nuevaCategoria() {
        tablaCat.getSelectionModel().clearSelection();
        modelo.categoriaProperty().set(null);
        modelo.formCategoria().cargar(null);
        mostrarActividades(0);
        Platform.runLater(formCat.campoNombre()::requestFocus);
    }

    private void guardarCategoria() {
        if (!modelo.puedeGuardarCategoriaProperty().get()) {
            return;
        }
        DatosCategoria d = modelo.formCategoria().datos().orElseThrow();
        Categoria sel = modelo.categoriaProperty().get();
        if (sel == null) {
            ejecutarCategoria(() -> servicio.crearCategoria(d), "Categoría " + d.nombre() + " registrada");
            return;
        }
        Runnable guardar = () -> ejecutarCategoria(() -> servicio.actualizarCategoria(sel.id(), d),
                "Categoría " + d.nombre() + " guardada");
        if (!sel.nombre().equals(d.nombre()) && sel.usos() > 0) {
            DialogosFX.confirmar(tablaCat, "Renombrar categoría", "¿Renombrar " + sel.nombre() + " a " + d.nombre()
                    + "?\n\nLos " + sel.usos() + " registros de sus actividades (eventos, gastos y reportes de campo) "
                    + "aparecerán con el nombre nuevo en los reportes, también los ya impresos al volver a generarlos.",
                    "Renombrar", false, guardar);
        } else {
            guardar.run();
        }
    }

    private void cambiarEstadoCategoria() {
        Categoria sel = modelo.categoriaProperty().get();
        if (sel == null) {
            return;
        }
        if (!sel.activo()) {
            ejecutarCategoria(() -> servicio.reactivarCategoria(sel.id()), sel.nombre() + " reactivada. "
                    + "Reactive las actividades que necesite.");
            return;
        }
        String acts = sel.actividadesActivas() == 0 ? "" : " y sus " + sel.actividadesActivas()
                + (sel.actividadesActivas() == 1 ? " actividad activa" : " actividades activas");
        DialogosFX.confirmar(tablaCat, "Dar de baja", "¿Dar de baja la categoría " + sel.nombre() + acts + "?\n\n"
                + "Dejarán de ofrecerse al capturar (también en la app móvil); sus registros se conservan. Al "
                + "reactivarla, las actividades se reactivan una por una.", "Dar de baja", false,
                () -> ejecutarCategoria(() -> servicio.darDeBajaCategoria(sel.id()), sel.nombre() + " dada de baja"));
    }

    private void eliminarCategoria() {
        Categoria sel = modelo.categoriaProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tablaCat, "Eliminar categoría", "¿Eliminar la categoría " + sel.nombre()
                + "?\n\nNo tiene actividades. Esta acción no se puede deshacer.", "Eliminar", true, () -> {
                    modelo.ocupadoProperty().set(true);
                    TareaFX.ejecutar(() -> { servicio.eliminarCategoria(sel.id()); return sel; }, c -> {
                        DialogosFX.notificar(tablaCat, "Categoría " + c.nombre() + " eliminada");
                        cargar(0, 0);
                    }, error -> {
                        modelo.ocupadoProperty().set(false);
                        DialogosFX.fallo(tablaCat, "eliminar la categoría", error);
                    });
                });
    }

    private void ejecutarCategoria(Callable<Categoria> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, c -> {
            DialogosFX.notificar(tablaCat, aviso);
            if (!modelo.pasaFiltro(c.activo())) {
                modelo.filtroEstadoProperty().set(CategoriasModelo.FiltroEstado.TODAS);
            }
            cargar(c.id(), idActividad());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tablaCat, "guardar la categoría", error);
        });
    }

    // ================================================================== actividades

    private void iniciarActividades() {
        tablaAct.columnaTexto("Actividad", Actividad::nombre).setPrefWidth(250);
        tablaAct.columnaEntero("Usos", Actividad::usos).setPrefWidth(70);
        var ult = tablaAct.columnaTexto("Último uso", a -> a.ultimoUso() == null ? "" : CategoriasModelo.FECHA.format(a.ultimoUso()));
        ult.setComparator(java.util.Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5) + s.substring(0, 2)));
        ult.setPrefWidth(105);
        tablaAct.columnaTexto("Estado", a -> a.activo() ? "Activa" : "De baja").setPrefWidth(75);
        tablaAct.setFilaAtenuada(a -> !a.activo());
        tablaAct.filtrarCon(txtBuscarAct.textProperty(), a -> a.id() + " " + a.nombre() + " " + a.datos().descripcion());
        tablaAct.setMensajeVacio("Elija una categoría");
        lblConteoAct.textProperty().bind(conteo(tablaAct, " actividad", " actividades"));
        tablaAct.seleccionado().addListener((o, a, x) -> elegirActividad(x));
        tablaAct.setAlActivar(a -> formAct.campoNombre().requestFocus());
        formAct.enlazar(modelo.formActividad());
        lblTituloActs.textProperty().bind(modelo.tituloActividadesProperty());
        lblTituloAct.textProperty().bind(modelo.tituloActividadProperty());
        lblUsoAct.textProperty().bind(modelo.usoActividadProperty());
        formAct.disableProperty().bind(modelo.categoriaProperty().isNull());

        barraAct.getBorrar().setText("Eliminar");
        barraAct.guardarHabilitadoProperty().bind(modelo.puedeGuardarActividadProperty());
        barraAct.borrarHabilitadoProperty().bind(modelo.puedeEliminarActividadProperty());
        barraAct.nuevoHabilitadoProperty().bind(modelo.puedeNuevaActividadProperty());
        barraAct.setOnNuevo(this::nuevaActividad);
        barraAct.setOnGuardar(this::guardarActividad);
        barraAct.setOnBorrar(this::eliminarActividad);
        botonEstado(btnEstadoAct, barraAct, modelo.textoEstadoActividadProperty());
        btnEstadoAct.disableProperty().bind(modelo.puedeCambiarActividadProperty().not());
        btnEstadoAct.setOnAction(e -> cambiarEstadoActividad());
    }

    /** Pone las categorías a las que puede ir la actividad (activas y la propia) y la carga en el formulario. */
    private void elegirActividad(Actividad a) {
        List<Categoria> destino = new ArrayList<>(categorias.stream().filter(Categoria::activo).toList());
        if (a != null) {
            categorias.stream().filter(c -> c.id() == a.idCategoria() && !c.activo()).findFirst().ifPresent(destino::add);
        }
        modelo.formActividad().categorias().setAll(destino);
        modelo.actividadProperty().set(a);
        if (a == null) {
            modelo.formActividad().cargar(null, modelo.categoriaProperty().get());
        }
    }

    private void nuevaActividad() {
        tablaAct.getSelectionModel().clearSelection();
        elegirActividad(null);
        Platform.runLater(formAct.campoNombre()::requestFocus);
    }

    private void guardarActividad() {
        if (!modelo.puedeGuardarActividadProperty().get()) {
            return;
        }
        DatosActividad d = modelo.formActividad().datos().orElseThrow();
        Actividad sel = modelo.actividadProperty().get();
        if (sel == null) {
            ejecutarActividad(() -> servicio.crearActividad(d), d.nombre() + " registrada");
            return;
        }
        Runnable guardar = () -> ejecutarActividad(() -> servicio.actualizarActividad(sel.id(), d),
                sel.idCategoria() != d.idCategoria() ? d.nombre() + " movida a " + modelo.formActividad().categoriaProperty().get().nombre()
                        : "Datos de " + d.nombre() + " guardados");
        if (sel.usos() > 0 && sel.idCategoria() != d.idCategoria()) {
            Categoria destino = modelo.formActividad().categoriaProperty().get();
            DialogosFX.confirmar(tablaAct, "Mover actividad", "¿Mover " + sel.nombre() + " de " + sel.categoria()
                    + " a " + destino.nombre() + "?\n\nSus " + CategoriasServicio.usos(sel) + " se reagrupan bajo "
                    + destino.nombre() + " en los reportes de inversión y costos, también los de fechas pasadas.",
                    "Mover", false, guardar);
        } else if (sel.usos() > 0 && !sel.nombre().equals(d.nombre())) {
            DialogosFX.confirmar(tablaAct, "Renombrar actividad", "¿Renombrar " + sel.nombre() + " a " + d.nombre()
                    + "?\n\nSus " + CategoriasServicio.usos(sel) + " aparecerán con el nombre nuevo en los reportes.",
                    "Renombrar", false, guardar);
        } else {
            guardar.run();
        }
    }

    private void cambiarEstadoActividad() {
        Actividad sel = modelo.actividadProperty().get();
        if (sel == null) {
            return;
        }
        if (!sel.activo()) {
            ejecutarActividad(() -> servicio.reactivarActividad(sel.id()), sel.nombre() + " reactivada");
            return;
        }
        DialogosFX.confirmar(tablaAct, "Dar de baja", "¿Dar de baja la actividad " + sel.nombre() + "?\n\nDejará de "
                + "ofrecerse al capturar (también en la app móvil) y conserva sus registros.", "Dar de baja", false,
                () -> ejecutarActividad(() -> servicio.darDeBajaActividad(sel.id()), sel.nombre() + " dada de baja"));
    }

    private void eliminarActividad() {
        Actividad sel = modelo.actividadProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tablaAct, "Eliminar actividad", "¿Eliminar la actividad " + sel.nombre() + " (ID "
                + sel.id() + ")?\n\nNunca se ha usado. Esta acción no se puede deshacer.", "Eliminar", true, () -> {
                    modelo.ocupadoProperty().set(true);
                    TareaFX.ejecutar(() -> { servicio.eliminarActividad(sel.id()); return sel; }, a -> {
                        DialogosFX.notificar(tablaAct, a.nombre() + " eliminada");
                        cargar(a.idCategoria(), 0);
                    }, error -> {
                        modelo.ocupadoProperty().set(false);
                        DialogosFX.fallo(tablaAct, "eliminar la actividad", error);
                    });
                });
    }

    private void ejecutarActividad(Callable<Actividad> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, a -> {
            DialogosFX.notificar(tablaAct, aviso);
            if (!modelo.pasaFiltro(a.activo())) {
                modelo.filtroEstadoProperty().set(CategoriasModelo.FiltroEstado.TODAS);
            }
            cargar(a.idCategoria(), a.id());   // si se movió, se sigue a la categoría destino
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tablaAct, "guardar la actividad", error);
        });
    }

    // ================================================================== carga y apoyo

    private int idCategoria() {
        Categoria c = modelo.categoriaProperty().get();
        return c == null ? 0 : c.id();
    }

    private int idActividad() {
        Actividad a = modelo.actividadProperty().get();
        return a == null ? 0 : a.id();
    }

    private void cargar(int idCat, int idAct) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.categorias(), servicio.actividades()}, r -> {
            modelo.ocupadoProperty().set(false);
            @SuppressWarnings("unchecked") List<Categoria> c = (List<Categoria>) r[0];
            @SuppressWarnings("unchecked") List<Actividad> a = (List<Actividad>) r[1];
            categorias = c;
            actividades = a;
            modelo.formCategoria().existentes().setAll(c);
            modelo.formActividad().existentes().setAll(a);
            mostrarCategorias(idCat, idAct);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            tablaCat.setMensajeVacio("No se pudieron cargar las categorías");
            DialogosFX.fallo(tablaCat, "cargar las categorías de inversión", error);
        });
    }

    /** Muestra las categorías del filtro y elige {@code idCat} (0: la primera); luego sus actividades. */
    private void mostrarCategorias(int idCat, int idAct) {
        tablaCat.setDatos(categorias.stream().filter(c -> modelo.pasaFiltro(c.activo())).toList());
        tablaCat.setMensajeVacio(categorias.isEmpty() ? "Aún no hay categorías: capture una y pulse Guardar"
                : "Ninguna categoría coincide con el filtro");
        boolean elegida = idCat != 0 && tablaCat.seleccionar(c -> c.id() == idCat);
        if (!elegida && !tablaCat.getItems().isEmpty()) {
            tablaCat.getSelectionModel().selectFirst();
        } else if (!elegida) {
            nuevaCategoria();
        }
        if (idAct != 0) {
            mostrarActividades(idAct);
        }
    }

    private void mostrarActividades(int idAct) {
        Categoria c = modelo.categoriaProperty().get();
        tablaAct.setDatos(actividades.stream().filter(modelo::pasaFiltro).toList());
        tablaAct.setMensajeVacio(c == null ? "Elija o registre una categoría"
                : actividades.stream().noneMatch(a -> a.idCategoria() == c.id())
                ? "Sin actividades: capture una y pulse Guardar" : "Ninguna actividad coincide con el filtro");
        if (idAct == 0 || !tablaAct.seleccionar(a -> a.id() == idAct)) {
            tablaAct.getSelectionModel().clearSelection();
            elegirActividad(null);
        }
    }

    private static StringBinding conteo(TablaFX<?> t, String uno, String varios) {
        return Bindings.createStringBinding(() -> {
            int n = t.filasVisibles().get();
            return n + (n == 1 ? uno : varios);
        }, t.filasVisibles());
    }

    private static void botonEstado(Button b, BarraAccionesFX barra, StringBinding texto) {
        b.textProperty().bind(texto);
        b.graphicProperty().bind(Bindings.createObjectBinding(() -> new FontIcon("Reactivar".equals(texto.get())
                ? "mdi2c-check-circle-outline" : "mdi2c-cancel"), texto));
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), b);
    }

    /** Con dos barras, Ctrl+N y Ctrl+S actúan sobre la columna donde está el foco. */
    private void atajos(Scene escena) {
        escena.getAccelerators().put(new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN),
                () -> disparar(enActividades(escena) ? barraAct.getNuevo() : barraCat.getNuevo()));
        escena.getAccelerators().put(new KeyCodeCombination(KeyCode.S, KeyCombination.SHORTCUT_DOWN),
                () -> disparar(enActividades(escena) ? barraAct.getGuardar() : barraCat.getGuardar()));
    }

    private boolean enActividades(Scene escena) {
        for (Node n = escena.getFocusOwner(); n != null; n = n.getParent()) {
            if (n == colActividades) {
                return true;
            }
        }
        return false;
    }

    private static void disparar(Button b) {
        if (!b.isDisabled()) {
            b.fire();
        }
    }
}
