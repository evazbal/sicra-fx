package mx.sicra.fx.maquinaria;

import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.binding.StringBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import mx.sicra.core.maquinaria.AplicaA;
import mx.sicra.core.maquinaria.CriterioMtto;
import mx.sicra.core.maquinaria.DatosPerfil;
import mx.sicra.core.maquinaria.MaquinariaServicio;
import mx.sicra.core.maquinaria.PerfilMtto;
import mx.sicra.core.maquinaria.PlanesServicio;
import mx.sicra.core.maquinaria.RenglonPerfil;
import mx.sicra.core.maquinaria.ServicioMtto;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Pestaña Perfiles: plantillas de planes («Tractor de 90 hp», «Rastras») que se aplican a un equipo desde Planes.
 * Arriba la lista de perfiles con su formulario; abajo los servicios del perfil elegido con el suyo.
 */
public class PerfilesControlador {

    @FXML private TextField txtBuscar;
    @FXML private CheckBox chkInactivos;
    @FXML private TablaFX<PerfilMtto> tabla;
    @FXML private Label lblTitulo;
    @FXML private TextField txtNombre;
    @FXML private TextField txtDescripcion;
    @FXML private ComboBox<AplicaA> cmbAplicaA;
    @FXML private CheckBox chkActivo;
    @FXML private Label lblMensaje;
    @FXML private BarraAccionesFX barra;
    @FXML private Label lblServicios;
    @FXML private TablaFX<RenglonPerfil> tablaRenglones;
    @FXML private ComboBox<ServicioMtto> cmbServicio;
    @FXML private TextField txtUso;
    @FXML private TextField txtMeses;
    @FXML private TextField txtMargenUso;
    @FXML private TextField txtMargenDias;
    @FXML private Label lblMensajeRenglon;
    @FXML private Button btnNuevoRenglon;
    @FXML private Button btnGuardarRenglon;
    @FXML private Button btnQuitarRenglon;

    private final PlanesServicio servicio = new PlanesServicio();
    private final MaquinariaServicio maquinaria = new MaquinariaServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final ObjectProperty<PerfilMtto> perfil = new SimpleObjectProperty<>(this, "perfil");
    private final ObjectProperty<RenglonPerfil> renglon = new SimpleObjectProperty<>(this, "renglon");
    private final FormularioCriterio criterio = new FormularioCriterio();
    private List<ServicioMtto> catalogo = List.of();
    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);
    private Runnable alCambiar = () -> { };
    private BooleanBinding perfilCambiado;
    private BooleanBinding renglonCambiado;

    @FXML
    private void initialize() {
        tabla.columnaTexto("Perfil", PerfilMtto::nombre).setPrefWidth(220);
        tabla.columnaTexto("Aplica a", p -> p.datos().aplicaA().etiqueta()).setPrefWidth(150);
        tabla.columnaTexto("Servicios", p -> String.valueOf(p.servicios())).setPrefWidth(80);
        tabla.columnaTexto("Descripción", p -> p.datos().descripcion()).setPrefWidth(260);
        tabla.setFilaAtenuada(p -> !p.datos().activo());
        tabla.filtrarCon(txtBuscar.textProperty(), p -> p.nombre() + " " + p.datos().descripcion());
        tabla.filtrarTambien(Bindings.createObjectBinding(() -> chkInactivos.isSelected() ? null
                : (java.util.function.Predicate<PerfilMtto>) p -> p.datos().activo(), chkInactivos.selectedProperty()));
        tabla.setMensajeVacio("Aún no hay perfiles: capture uno, o en Planes use «Guardar como perfil…»");
        tabla.seleccionado().addListener((o, a, p) -> cargarPerfil(p));

        txtNombre.setTextFormatter(FormatosFX.texto(80, false));
        txtDescripcion.setTextFormatter(FormatosFX.texto(255, false));
        cmbAplicaA.getItems().setAll(AplicaA.values());
        cmbAplicaA.setMaxWidth(Double.MAX_VALUE);
        StringBinding mensaje = Bindings.createStringBinding(this::mensajePerfil, txtNombre.textProperty(),
                tabla.getDatos(), perfil);
        lblMensaje.textProperty().bind(mensaje);
        oculto(lblMensaje);
        perfilCambiado = Bindings.createBooleanBinding(() -> {
            if (txtNombre.getText() == null || txtNombre.getText().isBlank()) {
                return false;
            }
            PerfilMtto p = perfil.get();
            return p == null || !p.datos().equals(capturado());
        }, txtNombre.textProperty(), txtDescripcion.textProperty(), cmbAplicaA.valueProperty(),
                chkActivo.selectedProperty(), perfil);
        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> perfil.get() == null ? "Perfil nuevo"
                : "Perfil: " + perfil.get().nombre(), perfil));
        barra.getBorrar().setText("Eliminar");
        barra.guardarHabilitadoProperty().bind(perfilCambiado.and(mensaje.isEmpty()).and(ocupado.not()));
        barra.borrarHabilitadoProperty().bind(perfil.isNotNull().and(ocupado.not()));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);

        // --- servicios del perfil
        tablaRenglones.columnaTexto("Servicio", RenglonPerfil::servicio).setPrefWidth(220);
        tablaRenglones.columnaTexto("Vence", r -> r.criterio().texto(null)).setPrefWidth(200);
        tablaRenglones.columnaTexto("Avisa antes", r -> aviso(r.criterio())).setPrefWidth(160);
        tablaRenglones.setMensajeVacio("Elija un perfil");
        tablaRenglones.seleccionado().addListener((o, a, r) -> cargarRenglon(r));
        lblServicios.textProperty().bind(Bindings.createStringBinding(() -> perfil.get() == null
                ? "Servicios del perfil" : "Servicios de «" + perfil.get().nombre() + "»", perfil));
        cmbServicio.setMaxWidth(Double.MAX_VALUE);
        enlazar(txtUso, criterio.usoProperty(), FormatosFX.decimal(2, false));
        enlazar(txtMeses, criterio.mesesProperty(), FormatosFX.entero(3));
        enlazar(txtMargenUso, criterio.margenUsoProperty(), FormatosFX.decimal(2, false));
        enlazar(txtMargenDias, criterio.margenDiasProperty(), FormatosFX.entero(4));
        StringBinding mensajeRenglon = Bindings.createStringBinding(this::mensajeRenglon, cmbServicio.valueProperty(),
                criterio.mensajeProperty(), criterio.usoProperty(), criterio.mesesProperty(),
                tablaRenglones.getDatos(), renglon);
        lblMensajeRenglon.textProperty().bind(mensajeRenglon);
        oculto(lblMensajeRenglon);
        renglonCambiado = Bindings.createBooleanBinding(() -> {
            var c = criterio.criterio();
            if (cmbServicio.getValue() == null || c.isEmpty()) {
                return false;
            }
            RenglonPerfil r = renglon.get();
            return r == null || r.idServicio() != cmbServicio.getValue().id() || !r.criterio().equals(c.get());
        }, cmbServicio.valueProperty(), criterio.usoProperty(), criterio.mesesProperty(),
                criterio.margenUsoProperty(), criterio.margenDiasProperty(), renglon);
        var hayPerfil = perfil.isNotNull();
        for (var n : List.of(cmbServicio, txtUso, txtMeses, txtMargenUso, txtMargenDias)) {
            n.disableProperty().bind(hayPerfil.not());
        }
        btnNuevoRenglon.disableProperty().bind(hayPerfil.not().or(ocupado));
        btnGuardarRenglon.disableProperty().bind(hayPerfil.not().or(ocupado).or(renglonCambiado.not())
                .or(mensajeRenglon.isNotEmpty()));
        btnGuardarRenglon.textProperty().bind(Bindings.when(renglon.isNull()).then("Agregar servicio")
                .otherwise("Actualizar servicio"));
        btnQuitarRenglon.disableProperty().bind(renglon.isNull().or(ocupado));
    }

    private static void enlazar(TextField t, javafx.beans.property.StringProperty p,
            javafx.scene.control.TextFormatter<?> f) {
        t.setTextFormatter(f);
        t.textProperty().bindBidirectional(p);
    }

    private static void oculto(Label l) {
        l.managedProperty().bind(l.textProperty().isNotEmpty());
        l.visibleProperty().bind(l.managedProperty());
    }

    void configurar(OpcionesMaquinaria op, Runnable alCambiar) {
        this.opciones = op;
        this.alCambiar = alCambiar;
        cargar(0);
    }

    void refrescar() {
        if (!sucio() && !ocupado.get()) {
            cargar(perfil.get() == null ? 0 : perfil.get().id());
        }
    }

    boolean sucio() {
        return perfilCambiado.get() || renglonCambiado.get();
    }

    // ------------------------------------------------------------------ perfiles

    private DatosPerfil capturado() {
        return new DatosPerfil(limpio(txtNombre.getText()), limpio(txtDescripcion.getText()),
                cmbAplicaA.getValue() == null ? AplicaA.TODOS : cmbAplicaA.getValue(), chkActivo.isSelected());
    }

    private static String limpio(String s) {
        return s == null ? "" : s.trim().replaceAll("\\s+", " ");
    }

    private String mensajePerfil() {
        String n = limpio(txtNombre.getText());
        if (n.isEmpty()) {
            return "";
        }
        PerfilMtto propio = perfil.get();
        for (PerfilMtto p : tabla.getDatos()) {
            if (p.nombre().equalsIgnoreCase(n) && (propio == null || p.id() != propio.id())) {
                return "Ya existe un perfil llamado «" + p.nombre() + "».";
            }
        }
        return "";
    }

    private void cargar(int idSeleccionar) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.perfiles(), maquinaria.servicios()}, r -> {
            ocupado.set(false);
            @SuppressWarnings("unchecked") List<PerfilMtto> l = (List<PerfilMtto>) r[0];
            @SuppressWarnings("unchecked") List<ServicioMtto> s = (List<ServicioMtto>) r[1];
            catalogo = s;
            // Lo elegido mientras cargaba manda sobre lo que había al pedir la carga.
            int id = idSeleccionar != 0 ? idSeleccionar : perfil.get() == null ? 0 : perfil.get().id();
            tabla.setDatos(l);
            if (id == 0 || !tabla.seleccionar(p -> p.id() == id)) {
                nuevo();
            } else {
                cargarRenglones(0);
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar los perfiles", error);
        });
    }

    private void cargarPerfil(PerfilMtto p) {
        perfil.set(p);
        txtNombre.setText(p == null ? "" : p.nombre());
        txtDescripcion.setText(p == null ? "" : p.datos().descripcion());
        cmbAplicaA.setValue(p == null ? AplicaA.TODOS : p.datos().aplicaA());
        chkActivo.setSelected(p == null || p.datos().activo());
        cargarRenglones(0);
    }

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        cargarPerfil(null);
        Platform.runLater(txtNombre::requestFocus);
    }

    private void guardar() {
        if (!barra.guardarHabilitadoProperty().get()) {
            return;
        }
        DatosPerfil d = capturado();
        PerfilMtto p = perfil.get();
        if (p == null) {
            ejecutarPerfil(() -> servicio.crearPerfil(d), "INSERT", "Perfil creado: agréguele sus servicios abajo");
        } else {
            ejecutarPerfil(() -> servicio.actualizarPerfil(p.id(), d), "UPDATE", "Perfil actualizado");
        }
    }

    private void ejecutarPerfil(Callable<PerfilMtto> trabajo, String operacion, String aviso) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            PerfilMtto p = trabajo.call();
            auditar("maquinaria_perfil_mtto", operacion, p.id());
            return p;
        }, p -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, aviso);
            cargar(p.id());
            alCambiar.run();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "guardar el perfil", error);
        });
    }

    private void eliminar() {
        PerfilMtto p = perfil.get();
        if (p == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar perfil", "¿Eliminar el perfil «" + p.nombre() + "» y sus " + p.servicios()
                + " servicios?\n\nLos planes que ya se crearon en los equipos con este perfil NO se tocan.",
                "Eliminar", true, () -> ejecutarPerfil(() -> servicio.eliminarPerfil(p.id()), "DELETE",
                        "Perfil eliminado"));
    }

    // ------------------------------------------------------------------ servicios del perfil

    private void cargarRenglones(int idSeleccionar) {
        PerfilMtto p = perfil.get();
        cmbServicio.getItems().setAll(p == null ? List.of() : catalogo.stream().filter(s -> s.activo()
                && compatibles(s.datos().aplicaA(), p.datos().aplicaA())).toList());
        if (p == null) {
            tablaRenglones.setDatos(List.of());
            tablaRenglones.setMensajeVacio(tabla.getDatos().isEmpty() ? "" : "Guarde el perfil para agregarle servicios");
            cargarRenglon(null);
            return;
        }
        TareaFX.ejecutar(() -> servicio.renglones(p.id()), l -> {
            if (perfil.get() == null || perfil.get().id() != p.id()) {
                return;   // ya se eligió otro perfil: esta respuesta llegó tarde
            }
            tablaRenglones.setDatos(l);
            tablaRenglones.setMensajeVacio("El perfil aún no tiene servicios: agréguelos con el formulario de la derecha");
            if (idSeleccionar == 0 || !tablaRenglones.seleccionar(r -> r.id() == idSeleccionar)) {
                cargarRenglon(null);
            }
        }, error -> DialogosFX.fallo(tabla, "cargar los servicios del perfil", error));
    }

    /** Un servicio «solo implementos» no cabe en un perfil para equipos con motor, y viceversa. */
    private static boolean compatibles(AplicaA servicio, AplicaA perfil) {
        return servicio == AplicaA.TODOS || perfil == AplicaA.TODOS || servicio == perfil;
    }

    private void cargarRenglon(RenglonPerfil r) {
        renglon.set(r);
        ServicioMtto s = r == null ? null : catalogo.stream().filter(x -> x.id() == r.idServicio()).findFirst()
                .orElse(null);
        if (s != null && !cmbServicio.getItems().contains(s)) {
            cmbServicio.getItems().add(s);
        }
        cmbServicio.setValue(s);
        criterio.cargar(r == null ? null : r.criterio());
    }

    private String mensajeRenglon() {
        if (perfil.get() == null || cmbServicio.getValue() == null && criterio.vacio()) {
            return "";
        }
        if (cmbServicio.getValue() == null) {
            return "Elija el servicio.";
        }
        RenglonPerfil propio = renglon.get();
        for (RenglonPerfil r : tablaRenglones.getDatos()) {
            if (r.idServicio() == cmbServicio.getValue().id() && (propio == null || r.id() != propio.id())) {
                return "El perfil ya incluye «" + r.servicio() + "».";
            }
        }
        if (!criterio.mensajeProperty().get().isEmpty()) {
            return criterio.mensajeProperty().get();
        }
        return criterio.vacio() ? "Defina cada cuánto vence: horas/km, meses, o los dos." : "";
    }

    @FXML
    private void nuevoRenglon() {
        tablaRenglones.getSelectionModel().clearSelection();
        cargarRenglon(null);
        Platform.runLater(cmbServicio::requestFocus);
    }

    @FXML
    private void guardarRenglon() {
        PerfilMtto p = perfil.get();
        var c = criterio.criterio();
        if (p == null || cmbServicio.getValue() == null || c.isEmpty()) {
            return;
        }
        RenglonPerfil r = renglon.get();
        int idServicio = cmbServicio.getValue().id();
        CriterioMtto cr = c.get();
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            RenglonPerfil g = servicio.guardarRenglon(p.id(), r == null ? 0 : r.id(), idServicio, cr);
            auditar("maquinaria_perfil_detalle", r == null ? "INSERT" : "UPDATE", g.id());
            return g;
        }, g -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, (r == null ? "Servicio agregado: " : "Servicio actualizado: ") + g.servicio());
            recontar(p.id(), r == null ? 0 : g.id());
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "guardar el servicio del perfil", error);
        });
    }

    @FXML
    private void quitarRenglon() {
        RenglonPerfil r = renglon.get();
        PerfilMtto p = perfil.get();
        if (r == null || p == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Quitar servicio", "¿Quitar «" + r.servicio() + "» del perfil «" + p.nombre()
                + "»?\n\nLos equipos que ya tienen ese plan lo conservan.", "Quitar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        servicio.quitarRenglon(r.id());
                        auditar("maquinaria_perfil_detalle", "DELETE", r.id());
                        return r;
                    }, x -> {
                        ocupado.set(false);
                        recontar(p.id(), 0);
                    }, error -> {
                        ocupado.set(false);
                        DialogosFX.fallo(tabla, "quitar el servicio", error);
                    });
                });
    }

    /** Tras cambiar los servicios: se recarga la lista (cambia el conteo) dejando el perfil y el renglón. */
    private void recontar(int idPerfil, int idRenglon) {
        TareaFX.ejecutar(servicio::perfiles, l -> {
            tabla.setDatos(l);
            tabla.seleccionar(p -> p.id() == idPerfil);
            cargarRenglones(idRenglon);
            alCambiar.run();
        }, error -> DialogosFX.fallo(tabla, "cargar los perfiles", error));
    }

    private static String aviso(CriterioMtto c) {
        String u = c.margenUso() == null ? "" : LecturasControlador.numero(c.margenUso()) + " h/km";
        String d = c.margenDias() == null ? "" : c.margenDias() + (c.margenDias() == 1 ? " día" : " días");
        return u.isEmpty() ? d : d.isEmpty() ? u : u + " o " + d;
    }

    private void auditar(String t, String operacion, int id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar(t, operacion, id);
        }
    }
}
