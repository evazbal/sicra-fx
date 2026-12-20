package mx.sicra.fx.personal;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import mx.sicra.core.municipios.Estado;
import mx.sicra.core.municipios.Municipio;
import mx.sicra.core.municipios.MunicipioServicio;
import mx.sicra.core.personal.CatalogoPersonalServicio;
import mx.sicra.core.personal.DatosEmpleado;
import mx.sicra.core.personal.FichaEmpleado;
import mx.sicra.core.personal.ResumenGrupo;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.municipios.FormularioMunicipio;
import mx.sicra.fx.municipios.FormularioMunicipioFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Controlador del catálogo Personal de Campo (Dashboard → Catálogos): pestaña Personal (alta, edición, baja /
 * reactivar, eliminar si nunca participó) y pestaña Grupos de trabajo (alta, renombrar, eliminar si está vacío).
 */
public class PersonalCampoControlador {

    // ---- Personal
    @FXML private ComboBox<PersonalCampoModelo.FiltroEstado> cmbEstado;
    @FXML private ComboBox<ResumenGrupo> cmbFiltroGrupo;
    @FXML private TextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<FichaEmpleado> tabla;
    @FXML private Label lblTitulo;
    @FXML private FormularioEmpleadoFX formulario;
    @FXML private Label lblHistorial;
    @FXML private BarraAccionesFX barra;
    private final Button btnEstado = new Button();

    // ---- Grupos
    @FXML private TablaFX<ResumenGrupo> tablaGrupos;
    @FXML private Label lblTituloGrupo;
    @FXML private TextField txtGrupo;
    @FXML private Label lblMensajeGrupo;
    @FXML private Label lblUsoGrupo;
    @FXML private BarraAccionesFX barraGrupos;

    private final PersonalCampoModelo modelo = new PersonalCampoModelo();
    private final CatalogoPersonalServicio servicio = new CatalogoPersonalServicio();
    private final MunicipioServicio municipios = new MunicipioServicio();
    private List<FichaEmpleado> todos = List.of();
    private List<Municipio> listaMunicipios = List.of();
    private List<Estado> estados = List.of();
    private final SimpleObjectProperty<ResumenGrupo> grupoSel = new SimpleObjectProperty<>();

    @FXML
    private void initialize() {
        iniciarPersonal();
        iniciarGrupos();
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(() -> new Object[]{municipios.estados(), municipios.listar(), servicio.grupos()}, r -> {
            @SuppressWarnings("unchecked") List<Estado> e = (List<Estado>) r[0];
            @SuppressWarnings("unchecked") List<Municipio> m = (List<Municipio>) r[1];
            @SuppressWarnings("unchecked") List<ResumenGrupo> g = (List<ResumenGrupo>) r[2];
            estados = e;
            ponerMunicipios(m);
            ponerGrupos(g, 0);
            cargar(0);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "cargar los catálogos de municipios y grupos", error);
        });
    }

    // ================================================================== Personal

    private void iniciarPersonal() {
        var id = tabla.columnaTexto("ID", f -> String.valueOf(f.id()));
        id.setComparator(java.util.Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(55);
        tabla.columnaTexto("Nombre", FichaEmpleado::nombre).setPrefWidth(240);
        tabla.columnaTexto("Grupo", f -> f.grupo().isEmpty() ? "— sin grupo —" : f.grupo()).setPrefWidth(150);
        tabla.columnaTexto("Municipio", FichaEmpleado::municipio).setPrefWidth(190);
        var ultima = tabla.columnaTexto("Última participación", f -> f.ultimaParticipacion() == null ? ""
                : PersonalCampoModelo.FECHA.format(f.ultimaParticipacion()));
        ultima.setComparator(java.util.Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5) + s.substring(0, 2)));
        ultima.setPrefWidth(150);
        tabla.columnaTexto("Estado", f -> f.activo() ? "Activo" : "De baja").setPrefWidth(75);
        tabla.setFilaAtenuada(f -> !f.activo());
        tabla.filtrarCon(txtBuscar.textProperty(), f -> f.id() + " " + f.nombre() + " " + f.grupo() + " " + f.municipio());
        tabla.setMensajeVacio("Cargando personal…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = tabla.filasVisibles().get();
            return n + (n == 1 ? " persona" : " personas");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, f) -> modelo.seleccionadoProperty().set(f));
        tabla.setAlActivar(f -> formulario.campoNombre().requestFocus());

        cmbEstado.getItems().setAll(PersonalCampoModelo.FiltroEstado.values());
        cmbEstado.valueProperty().bindBidirectional(modelo.filtroEstadoProperty());
        cmbFiltroGrupo.valueProperty().bindBidirectional(modelo.filtroGrupoProperty());
        cmbFiltroGrupo.setVisibleRowCount(14);
        modelo.filtroEstadoProperty().addListener((o, a, b) -> mostrar(seleccionadoId()));
        modelo.filtroGrupoProperty().addListener((o, a, b) -> mostrar(seleccionadoId()));

        formulario.enlazar(modelo.formulario());
        formulario.botonNuevoMunicipio().setOnAction(e -> nuevoMunicipio());
        formulario.botonNuevoGrupo().setOnAction(e -> nuevoGrupo(g -> modelo.formulario().grupoProperty().set(g)));
        lblTitulo.textProperty().bind(modelo.tituloProperty());
        lblHistorial.textProperty().bind(modelo.textoHistorialProperty());

        barra.getBorrar().setText("Eliminar");
        barra.guardarHabilitadoProperty().bind(modelo.puedeGuardarProperty());
        barra.borrarHabilitadoProperty().bind(modelo.puedeEliminarProperty());
        barra.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        btnEstado.textProperty().bind(modelo.textoCambiarEstadoProperty());
        btnEstado.graphicProperty().bind(Bindings.createObjectBinding(() -> new FontIcon(
                "Reactivar".equals(modelo.textoCambiarEstadoProperty().get()) ? "mdi2a-account-check-outline"
                        : "mdi2a-account-off-outline"), modelo.textoCambiarEstadoProperty()));
        btnEstado.disableProperty().bind(modelo.puedeCambiarEstadoProperty().not());
        btnEstado.setOnAction(e -> cambiarEstado());
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnEstado);
    }

    private int seleccionadoId() {
        FichaEmpleado f = modelo.seleccionadoProperty().get();
        return f == null ? 0 : f.id();
    }

    private void cargar(int idSeleccionar) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(servicio::listar, lista -> {
            modelo.ocupadoProperty().set(false);
            todos = lista;
            mostrar(idSeleccionar);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            tabla.setMensajeVacio("No se pudo cargar el personal");
            DialogosFX.fallo(tabla, "cargar el personal", error);
        });
    }

    /** Muestra los del filtro y selecciona {@code idSeleccionar} (0 o fuera del filtro: formulario nuevo). */
    private void mostrar(int idSeleccionar) {
        tabla.setDatos(todos.stream().filter(modelo::pasaFiltro).toList());
        tabla.setMensajeVacio(todos.isEmpty() ? "Aún no hay personal: capture una persona y pulse Guardar"
                : "Nadie coincide con el filtro");
        if (idSeleccionar == 0 || !tabla.seleccionar(f -> f.id() == idSeleccionar)) {
            nuevo();
        }
    }

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        modelo.seleccionadoProperty().set(null);
        modelo.formulario().cargar(null, modelo.grupoParaNueva());
        Platform.runLater(formulario.campoNombre()::requestFocus);
    }

    private void guardar() {
        if (!modelo.puedeGuardarProperty().get()) {
            return;
        }
        DatosEmpleado d = modelo.formulario().datos().orElseThrow();
        FichaEmpleado sel = modelo.seleccionadoProperty().get();
        int idPropio = sel == null ? 0 : sel.id();
        boolean nombreNuevo = sel == null || !sel.nombre().equals(d.nombre());
        if (!nombreNuevo) {
            ejecutar(() -> servicio.actualizar(idPropio, d), "Datos de " + d.nombre() + " actualizados");
            return;
        }
        // Nombre nuevo o cambiado: si ya existe otra persona con ese nombre, se pide confirmar (homónimos).
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(() -> servicio.homonimos(d.nombre(), idPropio), otros -> {
            modelo.ocupadoProperty().set(false);
            Callable<FichaEmpleado> trabajo = sel == null ? () -> servicio.crear(d) : () -> servicio.actualizar(idPropio, d);
            String aviso = sel == null ? d.nombre() + " registrado" : "Datos de " + d.nombre() + " actualizados";
            if (otros.isEmpty()) {
                ejecutar(trabajo, aviso);
                return;
            }
            String lista = otros.stream().map(o -> "•  ID " + o.id() + " · " + (o.grupo().isEmpty() ? "sin grupo" : o.grupo())
                    + (o.activo() ? "" : " (de baja)")).collect(Collectors.joining("\n"));
            DialogosFX.confirmar(tabla, "Nombre repetido", "Ya existe" + (otros.size() == 1 ? "" : "n") + " "
                    + d.nombre() + ":\n" + lista + "\n\n¿Es otra persona con el mismo nombre?",
                    sel == null ? "Sí, registrar" : "Sí, guardar", false, () -> ejecutar(trabajo, aviso));
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "revisar el nombre", error);
        });
    }

    private void cambiarEstado() {
        FichaEmpleado sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        if (!sel.activo()) {
            ejecutar(() -> servicio.reactivar(sel.id()), sel.nombre() + " reactivado");
            return;
        }
        DialogosFX.confirmar(tabla, "Dar de baja", "¿Dar de baja a " + sel.nombre() + "?\n\nDejará de aparecer al "
                + "seleccionar personal y conserva su historial. Puede reactivarlo cuando vuelva a trabajar.",
                "Dar de baja", false, () -> ejecutar(() -> servicio.darDeBaja(sel.id()), sel.nombre() + " dado de baja"));
    }

    private void eliminar() {
        FichaEmpleado sel = modelo.seleccionadoProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar persona", "¿Eliminar a " + sel.nombre() + " (ID " + sel.id() + ")?\n\n"
                + "Nunca ha participado en actividades. Esta acción no se puede deshacer.", "Eliminar", true, () -> {
                    modelo.ocupadoProperty().set(true);
                    TareaFX.ejecutar(() -> { servicio.eliminar(sel.id()); return sel; }, f -> {
                        DialogosFX.notificar(tabla, f.nombre() + " eliminado");
                        recargarGrupos(0);
                        cargar(0);
                    }, error -> {
                        modelo.ocupadoProperty().set(false);
                        DialogosFX.fallo(tabla, "eliminar a la persona", error);
                    });
                });
    }

    private void ejecutar(Callable<FichaEmpleado> trabajo, String aviso) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(trabajo, f -> {
            DialogosFX.notificar(tabla, aviso);
            if (!modelo.pasaFiltro(f)) {   // p. ej. una baja con el filtro «Activos»: se muestra en «todos»
                modelo.filtroEstadoProperty().set(PersonalCampoModelo.FiltroEstado.TODOS);
                ResumenGrupo g = modelo.filtroGrupoProperty().get();
                if (g != null && g.id() > 0 && g.id() != f.idGrupo()) {
                    modelo.filtroGrupoProperty().set(PersonalCampoModelo.TODOS_LOS_GRUPOS);
                }
            }
            recargarGrupos(0);
            cargar(f.id());
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tabla, "guardar los datos de la persona", error);
        });
    }

    // ---- municipio nuevo sin salir

    private void ponerMunicipios(List<Municipio> m) {
        listaMunicipios = m;
        modelo.formulario().municipios().setAll(m);
        formulario.setMunicipios(m);
    }

    private void nuevoMunicipio() {
        FormularioMunicipio f = new FormularioMunicipio();
        f.estados().setAll(estados);
        f.existentes().setAll(listaMunicipios);
        FormularioMunicipioFX vista = new FormularioMunicipioFX();
        vista.setEstados(estados);
        vista.enlazar(f);
        f.cargar(null, null);
        DialogosFX.formulario(tabla, "Nuevo municipio", vista, "Registrar y elegir",
                f.cambiadoProperty().and(f.mensajeProperty().isEmpty()), () -> {
                    var datos = f.datos().orElseThrow();
                    TareaFX.ejecutar(() -> new Object[]{municipios.crear(datos), municipios.listar()}, r -> {
                        Municipio nuevo = (Municipio) r[0];
                        @SuppressWarnings("unchecked") List<Municipio> lista = (List<Municipio>) r[1];
                        ponerMunicipios(lista);
                        modelo.formulario().municipioProperty().set(
                                lista.stream().filter(x -> x.id() == nuevo.id()).findFirst().orElse(nuevo));
                        DialogosFX.notificar(tabla, "Municipio " + nuevo.nombreCompleto() + " registrado");
                    }, error -> DialogosFX.fallo(tabla, "registrar el municipio", error));
                });
        Platform.runLater(vista.campoNombre()::requestFocus);
    }

    // ================================================================== Grupos

    private void iniciarGrupos() {
        tablaGrupos.columnaTexto("Grupo de trabajo", ResumenGrupo::nombre).setPrefWidth(280);
        tablaGrupos.columnaEntero("Activos", ResumenGrupo::activos).setPrefWidth(80);
        tablaGrupos.columnaEntero("De baja", ResumenGrupo::bajas).setPrefWidth(80);
        tablaGrupos.setMensajeVacio("Cargando grupos…");
        tablaGrupos.seleccionado().addListener((o, a, g) -> {
            grupoSel.set(g);
            txtGrupo.setText(g == null ? "" : g.nombre());
        });
        tablaGrupos.setAlActivar(g -> txtGrupo.requestFocus());
        txtGrupo.setTextFormatter(FormatosFX.texto(60, true));
        lblTituloGrupo.textProperty().bind(Bindings.createStringBinding(
                () -> grupoSel.get() == null ? "Nuevo grupo" : grupoSel.get().nombre(), grupoSel));
        lblUsoGrupo.textProperty().bind(Bindings.createStringBinding(() -> {
            ResumenGrupo g = grupoSel.get();
            if (g == null) {
                return "";
            }
            return g.total() == 0 ? "Sin personal: se puede eliminar."
                    : g.activos() + " activ" + (g.activos() == 1 ? "a" : "as") + " y " + g.bajas() + " de baja. "
                    + "Para eliminarlo, cambie de grupo a su personal.";
        }, grupoSel));
        var mensaje = Bindings.createStringBinding(() -> {
            if (txtGrupo.getText().isBlank()) {
                return "";
            }
            try {
                String n = CatalogoPersonalServicio.validarNombreGrupo(txtGrupo.getText());
                ResumenGrupo propio = grupoSel.get();
                return tablaGrupos.getDatos().stream().filter(x -> x.nombre().equalsIgnoreCase(n)
                        && (propio == null || x.id() != propio.id())).findFirst()
                        .map(x -> "Ya existe el grupo " + x.nombre() + ".").orElse("");
            } catch (ErrorNegocio e) {
                return e.getMessage();
            }
        }, txtGrupo.textProperty(), grupoSel, tablaGrupos.getDatos());
        lblMensajeGrupo.textProperty().bind(mensaje);
        lblMensajeGrupo.managedProperty().bind(lblMensajeGrupo.textProperty().isNotEmpty());
        lblMensajeGrupo.visibleProperty().bind(lblMensajeGrupo.managedProperty());

        barraGrupos.getBorrar().setText("Eliminar");
        barraGrupos.guardarHabilitadoProperty().bind(Bindings.createBooleanBinding(() -> {
            String t = txtGrupo.getText();
            ResumenGrupo g = grupoSel.get();
            return !t.isBlank() && mensaje.get().isEmpty() && !modelo.ocupadoProperty().get()
                    && (g == null || !g.nombre().equals(CatalogoPersonalServicio.normalizarNombre(t)));
        }, txtGrupo.textProperty(), grupoSel, mensaje, modelo.ocupadoProperty()));
        barraGrupos.borrarHabilitadoProperty().bind(Bindings.createBooleanBinding(
                () -> grupoSel.get() != null && grupoSel.get().total() == 0 && !modelo.ocupadoProperty().get(),
                grupoSel, modelo.ocupadoProperty()));
        barraGrupos.nuevoHabilitadoProperty().bind(modelo.ocupadoProperty().not());
        barraGrupos.setOnNuevo(() -> {
            tablaGrupos.getSelectionModel().clearSelection();
            grupoSel.set(null);
            txtGrupo.setText("");
            txtGrupo.requestFocus();
        });
        barraGrupos.setOnGuardar(this::guardarGrupo);
        barraGrupos.setOnBorrar(this::eliminarGrupo);
    }

    /** Pone los grupos en la pestaña, el filtro y el combo del formulario; selecciona {@code idSeleccionar}. */
    private void ponerGrupos(List<ResumenGrupo> g, int idSeleccionar) {
        ResumenGrupo enFormulario = modelo.formulario().grupoProperty().get();
        ResumenGrupo enFiltro = modelo.filtroGrupoProperty().get();
        modelo.formulario().grupos().setAll(g);
        if (enFormulario != null) {   // la lista trae objetos nuevos (conteos al día): se vuelve a elegir por id
            modelo.formulario().grupoProperty().set(g.stream().filter(x -> x.id() == enFormulario.id()).findFirst().orElse(null));
        }
        List<ResumenGrupo> filtro = new ArrayList<>();
        filtro.add(PersonalCampoModelo.TODOS_LOS_GRUPOS);
        filtro.addAll(g);
        cmbFiltroGrupo.getItems().setAll(filtro);
        cmbFiltroGrupo.setValue(enFiltro == null || enFiltro.id() <= 0 ? PersonalCampoModelo.TODOS_LOS_GRUPOS
                : g.stream().filter(x -> x.id() == enFiltro.id()).findFirst().orElse(PersonalCampoModelo.TODOS_LOS_GRUPOS));
        int sel = idSeleccionar != 0 ? idSeleccionar : grupoSel.get() == null ? 0 : grupoSel.get().id();
        tablaGrupos.setDatos(g);
        tablaGrupos.setMensajeVacio("Aún no hay grupos: escriba el nombre y pulse Guardar");
        if (sel == 0 || !tablaGrupos.seleccionar(x -> x.id() == sel)) {
            tablaGrupos.getSelectionModel().clearSelection();
            grupoSel.set(null);
            txtGrupo.setText("");
        }
    }

    private void recargarGrupos(int idSeleccionar) {
        TareaFX.ejecutar(servicio::grupos, g -> ponerGrupos(g, idSeleccionar),
                error -> DialogosFX.fallo(tabla, "cargar los grupos de trabajo", error));
    }

    private void guardarGrupo() {
        ResumenGrupo g = grupoSel.get();
        String nombre = txtGrupo.getText();
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(() -> g == null ? servicio.crearGrupo(nombre) : servicio.renombrarGrupo(g.id(), nombre), r -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.notificar(tablaGrupos, "Grupo " + r.nombre() + (g == null ? " registrado" : " guardado"));
            recargarGrupos(r.id());
            if (g != null) {
                cargar(seleccionadoId());   // el nombre del grupo cambia en la lista de personal
            }
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(tablaGrupos, "guardar el grupo", error);
        });
    }

    private void eliminarGrupo() {
        ResumenGrupo g = grupoSel.get();
        if (g == null) {
            return;
        }
        DialogosFX.confirmar(tablaGrupos, "Eliminar grupo", "¿Eliminar el grupo " + g.nombre() + "?", "Eliminar", true, () -> {
            modelo.ocupadoProperty().set(true);
            TareaFX.ejecutar(() -> { servicio.eliminarGrupo(g.id()); return g; }, x -> {
                modelo.ocupadoProperty().set(false);
                DialogosFX.notificar(tablaGrupos, "Grupo " + x.nombre() + " eliminado");
                grupoSel.set(null);
                recargarGrupos(0);
            }, error -> {
                modelo.ocupadoProperty().set(false);
                DialogosFX.fallo(tablaGrupos, "eliminar el grupo", error);
            });
        });
    }

    /** Alta rápida de grupo desde el formulario de la persona. */
    private void nuevoGrupo(java.util.function.Consumer<ResumenGrupo> alCrear) {
        TextField txt = new TextField();
        txt.setTextFormatter(FormatosFX.texto(60, true));
        txt.setPromptText("Nombre del grupo");
        Label msg = new Label();
        msg.getStyleClass().add("mensaje-error");
        msg.setWrapText(true);
        msg.textProperty().bind(Bindings.createStringBinding(() -> {
            if (txt.getText().isBlank()) {
                return "";
            }
            String n = CatalogoPersonalServicio.normalizarNombre(txt.getText());
            return modelo.formulario().grupos().stream().anyMatch(x -> x.nombre().equalsIgnoreCase(n))
                    ? "Ya existe el grupo " + n + "." : "";
        }, txt.textProperty()));
        javafx.scene.layout.VBox campos = new javafx.scene.layout.VBox(6, txt, msg);
        DialogosFX.formulario(tabla, "Nuevo grupo de trabajo", campos, "Registrar y elegir",
                Bindings.createBooleanBinding(() -> !txt.getText().isBlank() && msg.getText().isEmpty(),
                        txt.textProperty(), msg.textProperty()), () ->
                        TareaFX.ejecutar(() -> servicio.crearGrupo(txt.getText()), g -> {
                            TareaFX.ejecutar(servicio::grupos, lista -> {
                                ponerGrupos(lista, 0);
                                alCrear.accept(lista.stream().filter(x -> x.id() == g.id()).findFirst().orElse(g));
                                DialogosFX.notificar(tabla, "Grupo " + g.nombre() + " registrado");
                            }, error -> DialogosFX.fallo(tabla, "cargar los grupos de trabajo", error));
                        }, error -> DialogosFX.fallo(tabla, "registrar el grupo", error)));
        Platform.runLater(txt::requestFocus);
    }
}
