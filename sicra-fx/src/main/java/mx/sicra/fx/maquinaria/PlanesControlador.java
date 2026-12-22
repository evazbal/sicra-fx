package mx.sicra.fx.maquinaria;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.maquinaria.AlertaMtto;
import mx.sicra.core.maquinaria.AplicaA;
import mx.sicra.core.maquinaria.DatosPerfil;
import mx.sicra.core.maquinaria.Equipo;
import mx.sicra.core.maquinaria.LecturasServicio;
import mx.sicra.core.maquinaria.MaquinariaServicio;
import mx.sicra.core.maquinaria.PerfilMtto;
import mx.sicra.core.maquinaria.PlanMtto;
import mx.sicra.core.maquinaria.PlanesServicio;
import mx.sicra.core.maquinaria.SerieLecturas;
import mx.sicra.core.maquinaria.ServicioMtto;
import mx.sicra.core.maquinaria.TipoEquipo;
import mx.sicra.core.maquinaria.UnidadUso;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;

/** Pestaña Planes: los planes preventivos del equipo elegido, con su semáforo, y aplicar o crear perfiles. */
public class PlanesControlador {

    /** Lo que se carga al elegir un equipo. */
    record Carga(List<PlanMtto> planes, Map<Integer, AlertaMtto> alertas, SerieLecturas serie) {
    }

    @FXML private ComboBox<Equipo> cmbEquipo;
    @FXML private Label lblEquipo;
    @FXML private Button btnAplicar;
    @FXML private Button btnComoPerfil;
    @FXML private TablaFX<PlanMtto> tabla;
    @FXML private Label lblTitulo;
    @FXML private GridPane form;
    @FXML private Label lblMensaje;
    @FXML private Label lblReferencia;
    @FXML private BarraAccionesFX barra;

    private final FormularioPlan formulario = new FormularioPlan();
    private final PlanesServicio servicio = new PlanesServicio();
    private final MaquinariaServicio maquinaria = new MaquinariaServicio();
    private final LecturasServicio lecturas = new LecturasServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final ComboBox<ServicioMtto> cmbServicio = new ComboBox<>();
    private final Label lblUso = new Label("Cada (horas)");
    private final Label lblMargenUso = new Label("Aviso antes (horas)");
    private List<ServicioMtto> catalogo = List.of();
    private Map<Integer, AlertaMtto> alertas = Map.of();
    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);
    private Runnable alCambiar = () -> { };
    private int planPorSeleccionar;

    @FXML
    private void initialize() {
        cmbEquipo.setPromptText("Elija un equipo");
        cmbEquipo.valueProperty().addListener((o, a, e) -> {
            formulario.equipoProperty().set(e);
            cargarPlanes(0);
        });
        lblEquipo.textProperty().bind(Bindings.createStringBinding(() -> {
            Equipo e = cmbEquipo.getValue();
            if (e == null) {
                return "";
            }
            UnidadUso u = e.datos().unidad();
            if (!u.llevaLecturas()) {
                return "Sin medidor: vence solo por calendario";
            }
            return e.ultimaLectura() == null ? u.etiqueta() + " · sin lecturas todavía"
                    : u.etiqueta() + " · última lectura " + InventarioControlador.ultimaLectura(e);
        }, cmbEquipo.valueProperty()));

        tabla.columnaTexto("Servicio", PlanMtto::servicio).setPrefWidth(185);
        tabla.columnaTexto("Vence", p -> p.criterio().texto(unidad()) + (aviso(p).isEmpty() ? ""
                : " (aviso " + aviso(p) + ")")).setPrefWidth(185);
        tabla.columnaTexto("Base", p -> base(p)).setPrefWidth(160);
        var estado = tabla.columnaTexto("Estado", p -> p.datos().activo() && alertas.containsKey(p.id())
                ? alertas.get(p.id()).estado().semaforo().etiqueta() : p.datos().activo() ? "" : "INACTIVO");
        AlertasControlador.pildora(estado);
        estado.setPrefWidth(100);
        tabla.columnaTexto("Situación", p -> alertas.containsKey(p.id()) ? alertas.get(p.id()).estado().detalle()
                : "").setPrefWidth(210);
        tabla.setFilaAtenuada(p -> !p.datos().activo());
        tabla.setMensajeVacio("Elija un equipo");
        tabla.seleccionado().addListener((o, a, p) -> cargarFormulario(p));

        construirFormulario();
        var sel = formulario.originalProperty();
        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> sel.get() == null ? "Plan nuevo"
                : "Plan: " + sel.get().servicio(), sel));
        lblMensaje.textProperty().bind(formulario.mensajeProperty());
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());
        lblReferencia.textProperty().bind(Bindings.createStringBinding(() -> {
            PlanMtto p = sel.get();
            if (p == null) {
                return "La fecha base (y la lectura base, si vence por uso) es desde donde se cuenta mientras no haya "
                        + "un servicio registrado. La lectura base se registra también en Lecturas.";
            }
            AlertaMtto a = alertas.get(p.id());
            String ref = a == null ? "" : a.referencia();
            return (ref.isEmpty() ? "" : "Se cuenta desde: " + ref + ". ")
                    + (p.mantenimientos() == 0 ? "Aún sin servicios registrados de este tipo."
                            : p.mantenimientos() + (p.mantenimientos() == 1 ? " servicio registrado." : " servicios registrados."))
                    + " Eliminar el plan no borra los servicios hechos.";
        }, sel));

        boolean[] equipoElegido = {false};
        var hayEquipo = cmbEquipo.valueProperty().isNotNull();
        barra.getBorrar().setText("Eliminar");
        barra.guardarHabilitadoProperty().bind(formulario.cambiadoProperty().and(formulario.mensajeProperty()
                .isEmpty()).and(ocupado.not()).and(hayEquipo));
        barra.borrarHabilitadoProperty().bind(sel.isNotNull().and(ocupado.not()));
        barra.nuevoHabilitadoProperty().bind(hayEquipo.and(ocupado.not()));
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        btnAplicar.disableProperty().bind(hayEquipo.not().or(ocupado));
        btnComoPerfil.disableProperty().bind(hayEquipo.not().or(ocupado).or(Bindings.isEmpty(tabla.getDatos())));
    }

    private void construirFormulario() {
        cmbServicio.setMaxWidth(Double.MAX_VALUE);
        cmbServicio.valueProperty().bindBidirectional(formulario.servicioProperty());
        cmbServicio.disableProperty().bind(formulario.originalProperty().isNotNull());
        FormularioCriterio c = formulario.criterio();
        TextField txtUso = campo(c.usoProperty(), FormatosFX.decimal(2, false), "Vacío = no vence por uso");
        TextField txtMeses = campo(c.mesesProperty(), FormatosFX.entero(3), "Vacío = no vence por calendario");
        TextField txtMargenUso = campo(c.margenUsoProperty(), FormatosFX.decimal(2, false), "Opcional");
        TextField txtMargenDias = campo(c.margenDiasProperty(), FormatosFX.entero(4), "Opcional");
        var sinMedidor = Bindings.createBooleanBinding(() -> cmbEquipo.getValue() != null
                && !cmbEquipo.getValue().datos().unidad().llevaLecturas(), cmbEquipo.valueProperty());
        txtUso.disableProperty().bind(sinMedidor);
        txtMargenUso.disableProperty().bind(sinMedidor);
        DatePicker dpBase = new DatePicker();
        FormatosFX.hastaHoy(dpBase);
        dpBase.valueProperty().bindBidirectional(formulario.fechaBaseProperty());
        dpBase.setMaxWidth(Double.MAX_VALUE);
        TextField txtLectura = campo(formulario.lecturaBaseProperty(), FormatosFX.decimal(2, false),
                "La del medidor en la fecha base");
        txtLectura.disableProperty().bind(sinMedidor);
        CheckBox chkActivo = new CheckBox("Activo (entra a las alertas)");
        chkActivo.selectedProperty().bindBidirectional(formulario.activoProperty());
        cmbEquipo.valueProperty().addListener((o, a, e) -> {
            String u = e == null || !e.datos().unidad().llevaLecturas() ? "horas/km"
                    : e.datos().unidad() == UnidadUso.KM ? "km" : "horas";
            lblUso.setText("Cada (" + u + ")");
            lblMargenUso.setText("Aviso antes (" + u + ")");
        });
        Label nota = new Label("Si se llenan los dos, vence con lo que ocurra primero.");
        nota.getStyleClass().add("text-muted");
        nota.setWrapText(true);
        nota.setMinHeight(Region.USE_PREF_SIZE);
        int r = 0;
        fila(r++, new Label("Servicio *"), cmbServicio);
        fila(r++, lblUso, txtUso);
        fila(r++, new Label("Cada (meses)"), txtMeses);
        form.add(nota, 1, r++);
        fila(r++, lblMargenUso, txtMargenUso);
        fila(r++, new Label("Aviso antes (días)"), txtMargenDias);
        fila(r++, new Label("Fecha base"), dpBase);
        fila(r++, new Label("Lectura base"), txtLectura);
        form.add(chkActivo, 1, r);
    }

    private static TextField campo(javafx.beans.property.StringProperty p, javafx.scene.control.TextFormatter<?> f,
            String ayuda) {
        TextField t = new TextField();
        t.setTextFormatter(f);
        t.setPromptText(ayuda);
        t.textProperty().bindBidirectional(p);
        return t;
    }

    private void fila(int r, Label l, Region campo) {
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        form.add(l, 0, r);
        form.add(campo, 1, r);
    }

    void configurar(OpcionesMaquinaria op, Runnable alCambiar) {
        this.opciones = op;
        this.alCambiar = alCambiar;
        cargarEquipos();
    }

    /** Al entrar a la pestaña: equipos y catálogo pudieron cambiar. */
    void refrescar() {
        if (!sucio() && !ocupado.get()) {
            cargarEquipos();
        }
    }

    /** Abre un plan (desde Alertas). */
    void mostrarPlan(int idMaquinaria, int idPlan) {
        planPorSeleccionar = idPlan;
        for (Equipo e : cmbEquipo.getItems()) {
            if (e.id() == idMaquinaria) {
                if (e.equals(cmbEquipo.getValue())) {
                    cargarPlanes(idPlan);
                } else {
                    cmbEquipo.setValue(e);
                }
                return;
            }
        }
    }

    boolean sucio() {
        return formulario.cambiadoProperty().get();
    }

    // ------------------------------------------------------------------ datos

    private void cargarEquipos() {
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{maquinaria.equipos(opciones.idEmpresa()), maquinaria.servicios()}, r -> {
            ocupado.set(false);
            @SuppressWarnings("unchecked") List<Equipo> eq = (List<Equipo>) r[0];
            @SuppressWarnings("unchecked") List<ServicioMtto> sv = (List<ServicioMtto>) r[1];
            catalogo = sv;
            Equipo antes = cmbEquipo.getValue();
            cmbEquipo.getItems().setAll(eq.stream().filter(e -> !e.deBaja()).toList());
            Equipo nuevo = antes == null ? null : cmbEquipo.getItems().stream().filter(e -> e.id() == antes.id())
                    .findFirst().orElse(null);
            if (nuevo == null && !cmbEquipo.getItems().isEmpty()) {
                nuevo = cmbEquipo.getItems().get(0);
            }
            if (nuevo != null && nuevo.equals(cmbEquipo.getValue())) {
                cargarPlanes(seleccionadoId());
            } else {
                cmbEquipo.setValue(nuevo);
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar los equipos", error);
        });
    }

    private int seleccionadoId() {
        PlanMtto p = formulario.originalProperty().get();
        return p == null ? 0 : p.id();
    }

    private void cargarPlanes(int idSeleccionar) {
        Equipo e = cmbEquipo.getValue();
        if (e == null) {
            tabla.setDatos(List.of());
            tabla.setMensajeVacio("No hay equipos activos: dé de alta uno en Inventario");
            nuevo();
            return;
        }
        int buscar = idSeleccionar != 0 ? idSeleccionar : planPorSeleccionar;
        planPorSeleccionar = 0;
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            Map<Integer, AlertaMtto> m = new HashMap<>();
            for (AlertaMtto a : servicio.alertasDeEquipo(opciones.idEmpresa(), e.id(), LocalDate.now())) {
                m.put(a.idPlan(), a);
            }
            return new Carga(servicio.planes(e.id()), m, lecturas.serie(e.id()));
        }, c -> {
            ocupado.set(false);
            if (!e.equals(cmbEquipo.getValue())) {
                return;   // ya se eligió otro equipo: esta respuesta llegó tarde
            }
            alertas = c.alertas();
            formulario.serieProperty().set(c.serie());
            formulario.existentes().setAll(c.planes());
            cmbServicio.getItems().setAll(serviciosPara(e.datos().tipo()));
            tabla.setDatos(c.planes());
            tabla.setMensajeVacio("El equipo aún no tiene planes: capture uno o use «Aplicar perfil…»");
            if (buscar == 0 || !tabla.seleccionar(p -> p.id() == buscar)) {
                nuevo();
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar los planes", error);
        });
    }

    /** Servicios activos que aplican al tipo de equipo («Aplica a» solo filtra la lista). */
    private List<ServicioMtto> serviciosPara(TipoEquipo tipo) {
        return catalogo.stream().filter(s -> s.activo() && s.datos().aplicaA().aplicaA(tipo)).toList();
    }

    private void cargarFormulario(PlanMtto p) {
        ServicioMtto s = null;
        if (p != null) {
            s = catalogo.stream().filter(x -> x.id() == p.datos().idServicio()).findFirst().orElse(null);
            if (s != null && !cmbServicio.getItems().contains(s)) {
                cmbServicio.getItems().add(s);   // inactivo o de otro tipo: se muestra el suyo
            }
        }
        formulario.cargar(p, s);
    }

    private UnidadUso unidad() {
        return cmbEquipo.getValue() == null ? null : cmbEquipo.getValue().datos().unidad();
    }

    private String aviso(PlanMtto p) {
        var c = p.criterio();
        String u = c.margenUso() == null ? "" : LecturasControlador.numero(c.margenUso()) + " " + unidad().abreviatura();
        String d = c.margenDias() == null ? "" : c.margenDias() + (c.margenDias() == 1 ? " día" : " días");
        return u.isEmpty() ? d : d.isEmpty() ? u : u + " o " + d;
    }

    private String base(PlanMtto p) {
        var d = p.datos();
        String f = d.fechaBase() == null ? "" : InventarioControlador.FECHA.format(d.fechaBase());
        String l = d.lecturaBase() == null ? "" : LecturasControlador.numero(d.lecturaBase()) + " " + unidad().abreviatura();
        return f.isEmpty() ? l : l.isEmpty() ? f : f + " · " + l;
    }

    // ------------------------------------------------------------------ acciones

    private void nuevo() {
        tabla.getSelectionModel().clearSelection();
        formulario.cargar(null, null);
        Platform.runLater(cmbServicio::requestFocus);
    }

    private void guardar() {
        if (!barra.guardarHabilitadoProperty().get()) {
            return;
        }
        var d = formulario.datos().orElseThrow();
        PlanMtto sel = formulario.originalProperty().get();
        Equipo e = cmbEquipo.getValue();
        if (sel == null) {
            ejecutar(() -> servicio.crearPlan(e.id(), d, LocalDate.now()), "INSERT", "Plan guardado");
        } else {
            ejecutar(() -> servicio.actualizarPlan(sel.id(), d, LocalDate.now()), "UPDATE", "Plan actualizado");
        }
    }

    private void ejecutar(Callable<PlanMtto> trabajo, String operacion, String aviso) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            PlanMtto p = trabajo.call();
            auditar("maquinaria_plan_mtto", operacion, p.id());
            return p;
        }, p -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, aviso + ": " + p.servicio());
            cargarPlanes(p.id());
            alCambiar.run();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "guardar el plan", error);
        });
    }

    private void eliminar() {
        PlanMtto sel = formulario.originalProperty().get();
        if (sel == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar plan", "¿Eliminar el plan «" + sel.servicio() + "» de "
                + cmbEquipo.getValue().etiqueta() + "?\n\nDeja de vigilarse ese servicio. Los servicios ya hechos se "
                + "conservan. Si solo quiere pausarlo, desmarque «Activo».", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        PlanMtto p = servicio.eliminarPlan(sel.id());
                        auditar("maquinaria_plan_mtto", "DELETE", p.id());
                        return p;
                    }, p -> {
                        ocupado.set(false);
                        DialogosFX.notificar(tabla, "Plan eliminado: " + p.servicio());
                        cargarPlanes(0);
                        alCambiar.run();
                    }, error -> {
                        ocupado.set(false);
                        DialogosFX.fallo(tabla, "eliminar el plan", error);
                    });
                });
    }

    @FXML
    private void aplicarPerfil() {
        Equipo e = cmbEquipo.getValue();
        if (e == null) {
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.perfilesPara(e.datos().tipo()), perfiles -> {
            ocupado.set(false);
            if (perfiles.isEmpty()) {
                DialogosFX.avisar(tabla, "Aplicar perfil", "No hay perfiles activos para " + e.datos().tipo()
                        .etiqueta().toLowerCase() + ". Cree uno en la pestaña Perfiles, o configure este equipo y use "
                        + "«Guardar como perfil…».");
                return;
            }
            dialogoAplicar(e, perfiles);
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar los perfiles", error);
        });
    }

    private void dialogoAplicar(Equipo e, List<PerfilMtto> perfiles) {
        ComboBox<PerfilMtto> cmb = new ComboBox<>();
        cmb.getItems().setAll(perfiles);
        cmb.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(PerfilMtto p) {
                return p == null ? "" : p.nombre() + " (" + p.servicios() + (p.servicios() == 1 ? " servicio)" : " servicios)");
            }
            @Override public PerfilMtto fromString(String s) { return null; }
        });
        cmb.getSelectionModel().selectFirst();
        cmb.setMaxWidth(Double.MAX_VALUE);
        DatePicker dp = new DatePicker(LocalDate.now());
        FormatosFX.hastaHoy(dp);
        dp.setMaxWidth(Double.MAX_VALUE);
        TextField txtLectura = new TextField();
        txtLectura.setTextFormatter(FormatosFX.decimal(2, false));
        boolean medidor = e.datos().unidad().llevaLecturas();
        txtLectura.setDisable(!medidor);
        txtLectura.setPromptText(medidor ? "Lectura del " + e.datos().unidad().etiqueta().toLowerCase() + " ese día"
                : "Sin medidor");
        if (medidor && e.ultimaLectura() != null && LocalDate.now().equals(e.fechaUltimaLectura())) {
            txtLectura.setText(FormularioEquipo.texto(e.ultimaLectura()));
        }
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        g.addRow(0, etiqueta("Equipo"), new Label(e.etiqueta()));
        g.addRow(1, etiqueta("Perfil"), cmb);
        g.addRow(2, etiqueta("Fecha base"), dp);
        g.addRow(3, etiqueta("Lectura base"), txtLectura);
        Label nota = new Label("Se copian los servicios del perfil como planes de este equipo; los que ya tenga se "
                + "respetan. La lectura se registra también en Lecturas.");
        nota.setWrapText(true);
        nota.getStyleClass().add("text-muted");
        VBox caja = new VBox(10, g, nota);
        var puede = Bindings.createBooleanBinding(() -> cmb.getValue() != null && dp.getValue() != null,
                cmb.valueProperty(), dp.valueProperty());
        DialogosFX.formulario(tabla, "Aplicar perfil de mantenimiento", caja, "Aplicar", puede, () -> {
            PerfilMtto p = cmb.getValue();
            LocalDate f = dp.getValue();
            String t = txtLectura.getText();
            Double l = t == null || t.isBlank() ? null : Double.valueOf(t.replace(",", ""));
            ocupado.set(true);
            TareaFX.ejecutar(() -> {
                var r = servicio.aplicarPerfil(p.id(), e.id(), f, l, LocalDate.now());
                r.planes().forEach(id -> auditar("maquinaria_plan_mtto", "INSERT", id));
                return r;
            }, r -> {
                ocupado.set(false);
                DialogosFX.informar(tabla, "Perfil aplicado", r.resumen());
                cargarPlanes(0);
                alCambiar.run();
            }, error -> {
                ocupado.set(false);
                DialogosFX.fallo(tabla, "aplicar el perfil", error);
            });
        }, null, 480);
    }

    @FXML
    private void guardarComoPerfil() {
        Equipo e = cmbEquipo.getValue();
        if (e == null) {
            return;
        }
        TextField txtNombre = new TextField();
        txtNombre.setTextFormatter(FormatosFX.texto(80, false));
        txtNombre.setPromptText("p. ej. Tractor de 90 hp");
        TextField txtDesc = new TextField();
        txtDesc.setTextFormatter(FormatosFX.texto(255, false));
        txtDesc.setPromptText("Opcional");
        ComboBox<AplicaA> cmb = new ComboBox<>();
        cmb.getItems().setAll(AplicaA.values());
        cmb.setValue(e.datos().tipo() == TipoEquipo.IMPLEMENTO ? AplicaA.IMPLEMENTO : AplicaA.MOTORIZADO);
        cmb.setMaxWidth(Double.MAX_VALUE);
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        g.addRow(0, etiqueta("Nombre *"), txtNombre);
        g.addRow(1, etiqueta("Descripción"), txtDesc);
        g.addRow(2, etiqueta("Aplica a"), cmb);
        long activos = tabla.getDatos().stream().filter(p -> p.datos().activo()).count();
        Label nota = new Label("Se copian los " + activos + " planes activos de " + e.etiqueta() + ", sin su fecha ni "
                + "lectura base (son de cada equipo).");
        nota.setWrapText(true);
        nota.getStyleClass().add("text-muted");
        var puede = txtNombre.textProperty().isNotEmpty();
        DialogosFX.formulario(tabla, "Guardar planes como perfil", new VBox(10, g, nota), "Crear perfil", puede, () -> {
            DatosPerfil d = new DatosPerfil(txtNombre.getText(), txtDesc.getText(), cmb.getValue(), true);
            ocupado.set(true);
            TareaFX.ejecutar(() -> {
                PerfilMtto p = servicio.crearPerfilDesdeEquipo(e.id(), d);
                auditar("maquinaria_perfil_mtto", "INSERT", p.id());
                return p;
            }, p -> {
                ocupado.set(false);
                DialogosFX.notificar(tabla, "Perfil «" + p.nombre() + "» creado con " + p.servicios() + " servicios");
                alCambiar.run();
            }, error -> {
                ocupado.set(false);
                DialogosFX.fallo(tabla, "crear el perfil", error);
            });
        }, null, 460);
    }

    private static Label etiqueta(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private void auditar(String tabla, String operacion, int id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar(tabla, operacion, id);
        }
    }
}
