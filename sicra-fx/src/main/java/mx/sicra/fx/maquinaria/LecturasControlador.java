package mx.sicra.fx.maquinaria;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import mx.sicra.core.maquinaria.Lectura;
import mx.sicra.core.maquinaria.LecturasServicio;
import mx.sicra.core.maquinaria.RevisionLectura;
import mx.sicra.core.maquinaria.SerieLecturas;
import mx.sicra.core.maquinaria.UnidadUso;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Pestaña Lecturas: captura del horómetro/odómetro de toda la flota en una fecha (arriba) y el historial del equipo
 * elegido, donde se corrige o elimina una lectura (abajo). Las reglas son las de {@link SerieLecturas}.
 */
public class LecturasControlador {

    /** Una lectura del historial; {@code valor} es la celda editable. */
    public static final class FilaHistorial {
        final Lectura lectura;
        final ObjectProperty<Number> valor;
        final double uso;
        final Double porDia;

        FilaHistorial(Lectura l, Lectura anterior) {
            this.lectura = l;
            this.valor = new SimpleObjectProperty<>(l.valor());
            this.uso = anterior == null ? 0 : Math.max(0, l.valor() - anterior.valor());
            long dias = anterior == null ? 0 : ChronoUnit.DAYS.between(anterior.fecha(), l.fecha());
            this.porDia = dias > 0 ? uso / dias : null;
        }
    }

    @FXML private DatePicker dpFecha;
    @FXML private Label lblResumen;
    @FXML private Button btnLimpiar;
    @FXML private Button btnGuardar;
    @FXML private TablaFX<FilaCaptura> tabla;
    @FXML private Label lblEquipo;
    @FXML private Button btnEliminar;
    @FXML private TablaFX<FilaHistorial> historial;

    private final CapturaLecturas captura = new CapturaLecturas();
    private final LecturasServicio servicio = new LecturasServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private OpcionesMaquinaria opciones = OpcionesMaquinaria.minimas(0);
    private Runnable alGuardar = () -> { };

    @FXML
    private void initialize() {
        dpFecha.valueProperty().bindBidirectional(captura.fechaProperty());
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.disableProperty().bind(ocupado);

        // ---- captura
        tabla.columnaTexto("No. econ.", f -> f.medible().equipo().noEconomico()).setPrefWidth(80);
        tabla.columnaTexto("Equipo", f -> (f.medible().equipo().datos().marca() + " "
                + f.medible().equipo().datos().modelo()).trim()).setPrefWidth(170);
        tabla.columnaTexto("Medidor", f -> f.medible().equipo().datos().unidad().abreviatura()).setPrefWidth(78);
        derecha(columnaViva("Lectura anterior", f -> Bindings.createStringBinding(() -> conFecha(
                f.anteriorProperty().get(), unidad(f)), f.anteriorProperty()))).setPrefWidth(165);
        derecha(columnaViva("Ya registrada ese día", f -> Bindings.createStringBinding(() -> conFecha(
                f.mismoDiaProperty().get(), unidad(f)), f.mismoDiaProperty()))).setPrefWidth(150);
        var nueva = tabla.columnaEditableDecimalOpcional("Nueva lectura", FilaCaptura::nuevaProperty, 2);
        nueva.editableSi(f -> !ocupado.get());
        nueva.columna().setPrefWidth(115);
        derecha(columnaViva("Uso", f -> Bindings.createStringBinding(() -> {
            RevisionLectura r = f.revisionProperty().get();
            return r == null || r.uso() == null ? "" : numero(r.uso()) + " " + unidad(f).abreviatura();
        }, f.revisionProperty()))).setPrefWidth(95);
        derecha(columnaViva("Por día", f -> Bindings.createStringBinding(() -> {
            RevisionLectura r = f.revisionProperty().get();
            return r == null || r.porDia() == null ? "" : numero(r.porDia()) + " " + unidad(f).abreviatura();
        }, f.revisionProperty()))).setPrefWidth(85);
        TableColumn<FilaCaptura, String> rev = columnaViva("Revisión", f -> Bindings.createStringBinding(
                () -> textoRevision(f.revisionProperty().get()), f.revisionProperty()));
        rev.setPrefWidth(380);
        rev.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                getStyleClass().removeAll("revision-error", "revision-aviso", "revision-ok");
                setText(vacio ? null : s);
                FilaCaptura f = vacio || getTableRow() == null ? null : getTableRow().getItem();
                RevisionLectura r = f == null ? null : f.revisionProperty().get();
                if (r != null) {
                    getStyleClass().add(!r.valida() ? "revision-error" : r.aviso().isEmpty() ? "revision-ok"
                            : "revision-aviso");
                }
                setTooltip(s == null || s.isEmpty() ? null : new javafx.scene.control.Tooltip(s));
            }
        });
        tabla.setMensajeVacio("Cargando la flota…");
        tabla.seleccionado().addListener((o, a, f) -> mostrarHistorial(f));

        lblResumen.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = captura.capturadasProperty().get(), e = captura.conErrorProperty().get();
            if (n == 0) {
                return "Capture la lectura de los equipos que se leyeron; los demás déjelos vacíos.";
            }
            return n + (n == 1 ? " lectura capturada" : " lecturas capturadas")
                    + (e == 0 ? "" : " · " + e + (e == 1 ? " por corregir" : " por corregir"));
        }, captura.capturadasProperty(), captura.conErrorProperty()));
        var guardable = Bindings.createBooleanBinding(captura::guardable, captura.capturadasProperty(),
                captura.conErrorProperty(), captura.fechaProperty());
        btnGuardar.disableProperty().bind(guardable.not().or(ocupado));
        btnLimpiar.disableProperty().bind(captura.capturadasProperty().isEqualTo(0).or(ocupado));

        // ---- historial
        historial.columnaTexto("Fecha", h -> InventarioControlador.FECHA.format(h.lectura.fecha()))
                .setPrefWidth(100);
        var valor = historial.columnaEditableDecimal("Lectura", h -> h.valor, 2);
        valor.columna().setPrefWidth(120);
        valor.validar((h, v) -> {
            var f = tabla.seleccionado().get();
            if (f == null || v == null) {
                return null;
            }
            RevisionLectura r = f.medible().serie().sin(h.lectura.id()).revisar(h.lectura.fecha(), v.doubleValue(),
                    unidad(f), LocalDate.now());
            return r.valida() ? null : r.error();
        });
        valor.editableSi(h -> !ocupado.get());
        valor.alCambiar(this::corregir);
        derecha(historial.columnaTexto("Uso del periodo", h -> h.uso == 0 ? "" : numero(h.uso) + " "
                + unidadElegida())).setPrefWidth(120);
        derecha(historial.columnaTexto("Por día", h -> h.porDia == null ? "" : numero(h.porDia) + " "
                + unidadElegida())).setPrefWidth(90);
        historial.setMensajeVacio("Elija un equipo arriba para ver sus lecturas");
        btnEliminar.disableProperty().bind(historial.seleccionado().isNull().or(ocupado));
    }

    void configurar(OpcionesMaquinaria op, Runnable alGuardar) {
        this.opciones = op;
        this.alGuardar = alGuardar;
        cargar();
    }

    /** Recarga la flota (al entrar a la pestaña); no si hay captura sin guardar. */
    void refrescar() {
        if (!sucio() && !ocupado.get()) {
            cargar();
        }
    }

    boolean sucio() {
        return captura.capturadasProperty().get() > 0;
    }

    private void cargar() {
        var antes = tabla.seleccionado().get();
        int id = antes == null ? 0 : antes.medible().equipo().id();
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.medibles(opciones.idEmpresa()), lista -> {
            ocupado.set(false);
            captura.cargar(lista);
            tabla.setDatos(captura.filas());
            tabla.setMensajeVacio("No hay equipos con horómetro u odómetro activos: dé de alta uno en Inventario");
            if (id == 0 || !tabla.seleccionar(f -> f.medible().equipo().id() == id)) {
                mostrarHistorial(null);
            }
        }, error -> {
            ocupado.set(false);
            tabla.setMensajeVacio("No se pudo cargar la flota");
            DialogosFX.fallo(tabla, "cargar las lecturas", error);
        });
    }

    private void mostrarHistorial(FilaCaptura f) {
        if (f == null) {
            lblEquipo.setText("Historial del equipo");
            historial.setDatos(List.of());
            return;
        }
        lblEquipo.setText("Historial de " + f.medible().equipo().etiqueta() + " · " + unidad(f).etiqueta());
        List<Lectura> l = f.medible().serie().lecturas();
        java.util.ArrayList<FilaHistorial> filas = new java.util.ArrayList<>();
        for (int i = l.size() - 1; i >= 0; i--) {
            filas.add(new FilaHistorial(l.get(i), i == 0 ? null : l.get(i - 1)));
        }
        historial.setDatos(filas);
        historial.setMensajeVacio("El equipo aún no tiene lecturas");
    }

    // ------------------------------------------------------------------ acciones

    @FXML
    private void limpiar() {
        captura.limpiar();
    }

    @FXML
    private void guardar() {
        if (!tabla.confirmarEdicion() || !captura.guardable()) {
            return;
        }
        LocalDate fecha = captura.fechaProperty().get();
        var capturas = captura.capturas();
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            var g = servicio.guardar(fecha, capturas, LocalDate.now());
            g.forEach(x -> auditar(x.nueva() ? "INSERT" : "UPDATE", x.lectura().id()));
            return g.size();
        }, n -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, n + (n == 1 ? " lectura guardada" : " lecturas guardadas") + " del "
                    + InventarioControlador.FECHA.format(fecha));
            captura.limpiar();
            cargar();
            alGuardar.run();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "guardar las lecturas", error);
        });
    }

    private void corregir(FilaHistorial h) {
        double v = h.valor.get() == null ? 0 : h.valor.get().doubleValue();
        if (SerieLecturas.redondear(v) == h.lectura.valor()) {
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            Lectura l = servicio.corregir(h.lectura.id(), v, LocalDate.now());
            auditar("UPDATE", l.id());
            return l;
        }, l -> {
            ocupado.set(false);
            DialogosFX.notificar(tabla, "Lectura del " + InventarioControlador.FECHA.format(l.fecha()) + " corregida");
            cargar();
            alGuardar.run();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "corregir la lectura", error);
            cargar();
        });
    }

    @FXML
    private void eliminar() {
        FilaHistorial h = historial.seleccionado().get();
        FilaCaptura f = tabla.seleccionado().get();
        if (h == null || f == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Eliminar lectura", "¿Eliminar la lectura del "
                + InventarioControlador.FECHA.format(h.lectura.fecha()) + " (" + numero(h.lectura.valor()) + " "
                + unidad(f).abreviatura() + ") de " + f.medible().equipo().etiqueta() + "?\n\nÚsela solo para un "
                + "error de captura: el uso de los periodos vecinos se recalcula.", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        Lectura l = servicio.eliminar(h.lectura.id());
                        auditar("DELETE", l.id());
                        return l;
                    }, l -> {
                        ocupado.set(false);
                        DialogosFX.notificar(tabla, "Lectura eliminada");
                        cargar();
                        alGuardar.run();
                    }, error -> {
                        ocupado.set(false);
                        DialogosFX.fallo(tabla, "eliminar la lectura", error);
                    });
                });
    }

    private void auditar(String operacion, int id) {
        if (opciones.auditar() != null) {
            opciones.auditar().registrar("maquinaria_lectura", operacion, id);
        }
    }

    // ------------------------------------------------------------------ apoyo

    private TableColumn<FilaCaptura, String> columnaViva(String titulo,
            java.util.function.Function<FilaCaptura, javafx.beans.value.ObservableValue<String>> valor) {
        TableColumn<FilaCaptura, String> c = new TableColumn<>(titulo);
        c.setCellValueFactory(x -> valor.apply(x.getValue()));
        tabla.getColumns().add(c);
        return c;
    }

    private static <S> TableColumn<S, String> derecha(TableColumn<S, String> c) {
        c.getStyleClass().add("alinear-derecha");
        return c;
    }

    private String unidadElegida() {
        FilaCaptura f = tabla.seleccionado().get();
        return f == null ? "" : unidad(f).abreviatura();
    }

    private static UnidadUso unidad(FilaCaptura f) {
        return f.medible().equipo().datos().unidad();
    }

    static String numero(double v) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
        f.setMinimumFractionDigits(0);
        f.setMaximumFractionDigits(2);
        return f.format(v);
    }

    private static String conFecha(Lectura l, UnidadUso u) {
        return l == null ? "" : numero(l.valor()) + " " + u.abreviatura() + "  ("
                + InventarioControlador.FECHA.format(l.fecha()) + ")";
    }

    static String textoRevision(RevisionLectura r) {
        if (r == null) {
            return "";
        }
        if (!r.valida()) {
            return r.error();
        }
        return r.aviso().isEmpty() ? "Correcta" : r.aviso();
    }
}
