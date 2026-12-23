package mx.sicra.fx.eventos;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import mx.sicra.core.actividades.AlcanceActividades;
import mx.sicra.core.eventos.AplicacionMultipleServicio;
import mx.sicra.core.eventos.CabeceraActividad;
import mx.sicra.core.eventos.CapturaActividad;
import mx.sicra.core.eventos.DestinoMultiple;
import mx.sicra.core.eventos.EventoEspecial;
import mx.sicra.core.eventos.EventosServicio;
import mx.sicra.core.eventos.LoteCampo;
import mx.sicra.core.eventos.RepartoMultiple;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.actividades.SelectorActividadesFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Aplicación Múltiple: cabecera (actividad, fecha ≤ hoy, boleta sugerida, observaciones, evento), melgas del lote con %
 * trabajado y la captura TOTAL ({@link CapturaCampoFX} en modo múltiple). «Procesar» usa
 * {@link AplicacionMultipleServicio}: reparto por plantas, reglas y una actividad por melga en una transacción.
 */
public class AplicacionMultipleControlador {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormat DOS = new DecimalFormat("#,##0.00");
    private static final DecimalFormat ENTERO = new DecimalFormat("#,##0");

    /** Una melga del lote con su marca y su % trabajado. */
    static final class FilaMelga {
        final MelgaElegible melga;
        final ObjectProperty<Boolean> marcada = new SimpleObjectProperty<>(false);
        final ObjectProperty<Number> porcentaje = new SimpleObjectProperty<>(100);
        double parte;

        FilaMelga(MelgaElegible m) {
            melga = m;
        }

        int pct() {
            return porcentaje.get() == null ? 0 : porcentaje.get().intValue();
        }

        boolean marcadaSi() {
            return Boolean.TRUE.equals(marcada.get());
        }
    }

    @FXML private Label lblLote;
    @FXML private TextField txtActividad;
    @FXML private Button btnActividad;
    @FXML private DatePicker dpFecha;
    @FXML private TextField txtBoleta;
    @FXML private TextField txtObs;
    @FXML private ComboBox<EventoEspecial> cmbEvento;
    @FXML private Label lblMelgas;
    @FXML private Button btnTodas;
    @FXML private Button btnNinguna;
    @FXML private TablaFX<FilaMelga> tablaMelgas;
    @FXML private CapturaCampoFX captura;
    @FXML private Label lblResumen;
    @FXML private Button btnProcesar;
    @FXML private Button btnCerrar;

    private final AplicacionMultipleServicio servicio = new AplicacionMultipleServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final SimpleIntegerProperty idActividad = new SimpleIntegerProperty();
    private OpcionesEventos opciones = OpcionesEventos.minimas(0);
    private LoteCampo lote;
    private Runnable alProcesar;
    private int boletaSugerida;
    private boolean procesada;

    @FXML
    private void initialize() {
        FormatosFX.aplicar(txtBoleta, FormatosFX.entero(9));
        FormatosFX.aplicar(txtObs, FormatosFX.texto(EventosServicio.MAX_OBSERVACIONES, false));
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setValue(LocalDate.now());
        txtObs.setText("AM.:> ");
        cmbEvento.getItems().setAll(EventoEspecial.values());
        cmbEvento.setValue(EventoEspecial.NINGUNO);
        cmbEvento.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(EventoEspecial e) { return e == null ? "" : e.texto(); }
            @Override public EventoEspecial fromString(String s) { return null; }
        });

        fija(tablaMelgas.columnaCasilla("", f -> f.marcada).editableSi(f -> !ocupado.get()).alCambiar(f -> revisar())
                .columna(), 38);
        tablaMelgas.columnaTexto("Melga", f -> f.melga.nombre()
                + (f.melga.distribuible() ? " · se reparte en el lote" : "")
                + (f.melga.cosechada() ? " · cosechada" : "")).setPrefWidth(120);
        fija(tablaMelgas.columnaDecimal("Ha", f -> f.melga.superficie(), 2), 56);
        fija(tablaMelgas.columnaEntero("Plantas", f -> f.melga.plantas()), 76);
        fija(tablaMelgas.columnaTexto("Siembra", f -> f.melga.siembra() == null ? "" : FECHA.format(f.melga.siembra())),
                86);
        tablaMelgas.columnaEditableEntero("%", f -> f.porcentaje).editableSi(f -> !ocupado.get())
                .validar((f, v) -> v == null || v.intValue() < 1 || v.intValue() > 100 ? "El % es de 1 a 100" : null)
                .alCambiar(f -> revisar()).columna().setPrefWidth(50);
        fija(tablaMelgas.columnaTexto("Parte", f -> f.marcadaSi() && f.parte > 0 ? DOS.format(f.parte * 100) + " %"
                : ""), 70);
        tablaMelgas.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaMelgas.setFilaAtenuada(f -> f.melga.distribuible() || f.melga.plantas() <= 0);
        tablaMelgas.setMensajeVacio("El lote no tiene melgas activas");

        captura.setMultiple(true);
        captura.totalProperty().addListener((o, a, b) -> revisar());
        idActividad.addListener((o, a, b) -> revisar());
        for (var n : List.of(dpFecha, txtObs, txtBoleta, cmbEvento, btnActividad, btnTodas, btnNinguna)) {
            n.disableProperty().bind(ocupado);
        }
        captura.editableProperty().bind(ocupado.not());
        btnCerrar.disableProperty().bind(ocupado);
        btnProcesar.disableProperty().bind(ocupado.or(idActividad.isEqualTo(0)));
    }

    private static void fija(javafx.scene.control.TableColumn<?, ?> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    void configurar(OpcionesEventos op, LoteCampo lote, Runnable alProcesar) {
        this.opciones = op;
        this.lote = lote;
        this.alProcesar = alProcesar;
        lblLote.setText("Lote " + lote.nombre() + (lote.programa().isBlank() ? " · sin programa de nutrición"
                : " · programa " + lote.programa()));
        captura.configurar(op.idEmpresa(), op.idUsuario(), this::verAplicacion);
        captura.programaProperty().set(new CapturaCampoFX.Programa(lote.idPrograma(), lote.programa(),
                lote.cicloPrograma()));
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.melgas(lote.id()), servicio.siguienteBoleta()}, r -> {
            ocupado.set(false);
            @SuppressWarnings("unchecked")
            List<MelgaElegible> ms = (List<MelgaElegible>) r[0];
            tablaMelgas.setDatos(ms.stream().sorted(mx.sicra.core.melgas.MelgasSeleccionServicio.ORDEN)
                    .map(FilaMelga::new).toList());
            boletaSugerida = (Integer) r[1];
            txtBoleta.setText(String.valueOf(boletaSugerida));
            revisar();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tablaMelgas, "leer las melgas del lote", error);
        });
    }

    // ------------------------------------------------------------------ melgas

    @FXML
    private void marcarTodas() {
        for (FilaMelga f : tablaMelgas.getDatos()) {
            boolean real = !f.melga.distribuible() && f.melga.plantas() > 0;
            f.marcada.set(real);
            if (real) {
                f.porcentaje.set(100);
            }
        }
        revisar();
    }

    @FXML
    private void marcarNinguna() {
        tablaMelgas.getDatos().forEach(f -> f.marcada.set(false));
        revisar();
    }

    private List<FilaMelga> marcadas() {
        return tablaMelgas.getDatos().stream().filter(FilaMelga::marcadaSi).toList();
    }

    /** Parte de cada melga (vista previa del reparto del núcleo) y el resumen. */
    private void revisar() {
        List<FilaMelga> m = marcadas();
        List<Double> eq = new ArrayList<>();
        for (FilaMelga f : m) {
            eq.add(RepartoMultiple.plantasEquivalentes(f.melga.plantas(), Math.max(0, Math.min(100, f.pct()))));
        }
        double total = eq.stream().mapToDouble(Double::doubleValue).sum();
        tablaMelgas.getDatos().forEach(f -> f.parte = 0);
        if (total > 0) {
            List<Double> fr = RepartoMultiple.fracciones(eq);
            for (int i = 0; i < m.size(); i++) {
                m.get(i).parte = fr.get(i);
            }
        }
        tablaMelgas.refresh();
        lblMelgas.setText(m.isEmpty() ? "ninguna marcada"
                : m.size() + (m.size() == 1 ? " marcada · " : " marcadas · ") + ENTERO.format(total) + " plantas");
        boolean distribuibleConOtras = m.size() > 1 && m.stream().anyMatch(f -> f.melga.distribuible());
        String aviso = distribuibleConOtras ? "La DISTRIBUIBLE va sola: desmárquela o desmarque las melgas reales. " : "";
        lblResumen.setText(aviso + (m.isEmpty() ? "Marque las melgas donde se hizo la actividad."
                : "Se registrará una actividad en cada una de las " + m.size() + " melgas con la misma boleta · costo "
                + "total $" + DOS.format(captura.totalProperty().get())));
    }

    // ------------------------------------------------------------------ cabecera

    @FXML
    private void elegirActividad() {
        VentanaFX.de(tablaMelgas).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> {
            var r = SelectorActividadesFX.seleccionar(v, TemaFX.tema(), AlcanceActividades.CAPTURA,
                    "AplicacionMultiple", opciones.idUsuario(), idActividad.get());
            Platform.runLater(() -> r.ifPresent(a -> {
                txtActividad.setText(a.nombre());
                idActividad.set(a.id());
            }));
        }));
    }

    private int leerBoleta() {
        try {
            return Integer.parseInt(txtBoleta.getText().trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ procesar

    @FXML
    private void procesar() {
        if (!captura.confirmarEdicion() || !tablaMelgas.confirmarEdicion()) {
            return;
        }
        if (cmbEvento.getValue() == EventoEspecial.INDUCCION && !lote.usaInduccion()) {
            DialogosFX.avisar(tablaMelgas, "Aplicación Múltiple", "El cultivo del lote no usa inducción floral: "
                    + "elija otro evento.");
            return;
        }
        List<FilaMelga> m = marcadas();
        List<DestinoMultiple> destinos = m.stream().map(f -> new DestinoMultiple(f.melga.id(), f.pct())).toList();
        int boleta = leerBoleta();
        CabeceraActividad cab = new CabeceraActividad(dpFecha.getValue(), idActividad.get(), boleta, txtObs.getText(),
                CabeceraActividad.status(cmbEvento.getValue() == null ? EventoEspecial.NINGUNO : cmbEvento.getValue(),
                        1));
        CapturaActividad total = captura.captura();
        // las reglas que no requieren la base, antes de preguntar
        try {
            if (m.isEmpty()) {
                throw new ErrorNegocio("Marque las melgas donde se hizo la actividad.");
            }
            AplicacionMultipleServicio.validarCaptura(total);
            AplicacionMultipleServicio.validarDestinos(destinos, m.stream().map(f -> f.melga).toList());
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(tablaMelgas, "Aplicación Múltiple", e.getMessage());
            return;
        }
        String melgas = String.join(", ", m.stream().map(f -> f.melga.nombre()).toList());
        DialogosFX.confirmar(tablaMelgas, "Procesar Aplicación Múltiple", "Se registrará «" + txtActividad.getText()
                + "» del " + (cab.fecha() == null ? "" : FECHA.format(cab.fecha())) + " en " + m.size()
                + (m.size() == 1 ? " melga" : " melgas") + " (" + melgas + ") con la boleta " + boleta
                + ", costo total $" + DOS.format(total.total()) + ", repartido por plantas.", "Procesar", false,
                () -> hacerProcesar(cab, destinos, total, boleta == boletaSugerida && boleta > 0));
    }

    private void hacerProcesar(CabeceraActividad cab, List<DestinoMultiple> destinos, CapturaActividad total,
            boolean sugerida) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            var r = servicio.procesar(lote.id(), cab, destinos, total, LocalDate.now(), sugerida);
            if (opciones.auditar() != null) {
                for (int id : r.ids()) {
                    opciones.auditar().registrar("actividadmelgas", "INSERT", id);
                }
            }
            return r;
        }, r -> {
            ocupado.set(false);
            procesada = true;
            DialogosFX.notificar(tablaMelgas, r.ids().size() + " actividades registradas con la boleta " + r.boleta());
            if (!r.aviso().isEmpty()) {
                DialogosFX.informar(tablaMelgas, "Boleta", r.aviso());
            }
            if (alProcesar != null) {
                alProcesar.run();
            }
            if (opciones.anfitrion() != null) {
                enSwing(w -> opciones.anfitrion().boletaMultiple(w, r.boleta()));
            }
            VentanaFX.cerrarVentanaDe(tablaMelgas);
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tablaMelgas, "Aplicación Múltiple", n.getMessage());
            } else {
                DialogosFX.fallo(tablaMelgas, "procesar la Aplicación Múltiple", error);
            }
        });
    }

    // ------------------------------------------------------------------ cerrar

    private boolean hayCaptura() {
        return !captura.captura().vacia() || !marcadas().isEmpty();
    }

    @FXML
    private void cerrar() {
        VentanaFX.cerrarVentanaDe(tablaMelgas);
    }

    void antesDeCerrar(Runnable cerrar) {
        if (procesada || !hayCaptura()) {
            cerrar.run();
            return;
        }
        DialogosFX.confirmar(tablaMelgas, "Cerrar sin procesar", "Lo capturado no se ha procesado y se perderá.",
                "Cerrar", true, cerrar);
    }

    private void verAplicacion(int idAplicacion) {
        if (opciones.anfitrion() != null) {
            enSwing(w -> opciones.anfitrion().verAplicacion(w, idAplicacion, lote.programa(), lote.cicloPrograma()));
        }
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(tablaMelgas).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }
}
