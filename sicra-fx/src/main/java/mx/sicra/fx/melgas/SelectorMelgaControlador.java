package mx.sicra.fx.melgas;

import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Locale;
import java.util.prefs.Preferences;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import mx.sicra.core.melgas.ConsultaMelgas;
import mx.sicra.core.melgas.LoteDeMelgas;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.melgas.MelgasSeleccionServicio;
import mx.sicra.core.melgas.PedidoMelga;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.SelectorFX;

/**
 * Selector de UNA melga (mover actividad en Eventos, añadir melga a un reporte de campo): combo de lote (recuerda
 * el último por pantalla), búsqueda; cosechadas atenuadas, la DISTRIBUIBLE al final de su lote, la de origen y las
 * ya agregadas bloqueadas. Lo abre {@link SelectorMelgaFX}.
 */
public class SelectorMelgaControlador {

    private static final Preferences RECUERDO = Preferences.userRoot().node("mx/sicra/fx/melgas");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private Label lblTitulo;
    @FXML private Label lblNota;
    @FXML private CheckBox chkCerrados;
    @FXML private SelectorFX<MelgaElegible> selector;
    @FXML private Button btnElegir;

    private final MelgasSeleccionServicio servicio = new MelgasSeleccionServicio();
    private PedidoMelga pedido;
    private String clave;
    private ConsultaMelgas consulta;
    private boolean recordando;
    private boolean escuchaFiltro;

    /** Llamar justo después de cargar el FXML. */
    void configurar(PedidoMelga pedido, String pantalla, int idUsuario) {
        this.pedido = pedido;
        this.clave = "lote." + (pantalla == null || pantalla.isBlank() ? "general" : pantalla) + ".usuario." + idUsuario;
        lblTitulo.setText(pedido.idMelgaOrigen() > 0 ? "¿A qué melga se mueve?" : "Seleccione la melga");
        // Con un lote fijo (reporte de campo) ya se ofrece ese lote aunque esté cerrado: la casilla no aplica.
        chkCerrados.setVisible(pedido.idLote() == 0);
        chkCerrados.setManaged(pedido.idLote() == 0);
        chkCerrados.selectedProperty().addListener((o, a, b) -> {
            this.pedido = this.pedido.conCerrados(b);
            cargar();
        });
        cargar();
    }

    @FXML
    private void initialize() {
        selector.configurar(m -> m.id() + " " + m.nombre() + " " + m.lote() + " " + m.predio() + " " + m.ciclo(),
                "melga", "melgas", true);
        selector.campoBuscar().setPromptText("Buscar melga, lote, predio o ID…  (Enter elige la primera)");
        selector.setEtiquetas(m -> consulta == null ? null : consulta.etiqueta(m));
        var t = selector.tabla();
        selector.columnaConEstado("Melga", MelgaElegible::nombre).setPrefWidth(210);
        t.columnaTexto("Lote", MelgaElegible::lote).setPrefWidth(140);
        t.columnaTexto("Predio", MelgaElegible::predio).setPrefWidth(140);
        t.columnaTexto("Ciclo", MelgaElegible::ciclo).setPrefWidth(90);
        NumberFormat dos = NumberFormat.getNumberInstance(Locale.forLanguageTag("es-MX"));
        dos.setMinimumFractionDigits(2);
        dos.setMaximumFractionDigits(2);
        var sup = t.columnaTexto("Superficie (ha)", m -> dos.format(m.superficie()));
        sup.setComparator(Comparator.comparingDouble(s -> Double.parseDouble(s.replace(",", ""))));
        sup.getStyleClass().add("alinear-derecha");
        sup.setPrefWidth(110);
        t.columnaEntero("Plantas", MelgaElegible::plantas).setPrefWidth(90);
        var siembra = t.columnaTexto("Siembra", m -> m.siembra() == null ? "" : FECHA.format(m.siembra()));
        siembra.setComparator(Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5) + s.substring(0, 2)));
        siembra.setPrefWidth(95);
        t.setFilaAtenuada(m -> consulta != null && (!consulta.elegible(m) || m.cosechada() || m.loteCerrado()));
        t.setAlActivar(this::elegirUna);
        t.setMensajeVacio("Cargando melgas…");
        btnElegir.disableProperty().bind(Bindings.createBooleanBinding(() -> {
            MelgaElegible m = t.seleccionado().get();
            return m == null || consulta == null || !consulta.elegible(m);
        }, t.seleccionado()));
        lblNota.managedProperty().bind(lblNota.textProperty().isNotEmpty());
        lblNota.visibleProperty().bind(lblNota.managedProperty());

        selector.campoBuscar().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && consulta != null) {
                t.getItems().stream().filter(consulta::elegible).findFirst().ifPresent(this::elegirUna);
                e.consume();
            }
        });
    }

    private void cargar() {
        PedidoMelga p = pedido;
        TareaFX.ejecutar(() -> servicio.consultar(p), q -> {
            consulta = q;
            if (q.lotes().size() > 1) {
                recordando = false;   // poner el combo de nuevo no cuenta como elección del usuario
                selector.setFiltro("Todos los lotes", q.lotes(), (l, m) -> l.id() == m.idLote());
                String ultimo = RECUERDO.get(clave, "");
                if (!ultimo.isEmpty()) {
                    selector.elegirFiltro(o -> o instanceof LoteDeMelgas l && String.valueOf(l.id()).equals(ultimo));
                }
                if (!escuchaFiltro) {
                    escuchaFiltro = true;
                    selector.valorFiltro().addListener((o, a, b) -> {
                        if (recordando) {
                            RECUERDO.put(clave, b instanceof LoteDeMelgas l ? String.valueOf(l.id()) : "");
                        }
                    });
                }
                recordando = true;
            }
            selector.setDatos(q.melgas());
            selector.tabla().setMensajeVacio(q.melgas().isEmpty() ? "No hay melgas"
                    + (p.incluirCerrados() || p.idLote() > 0 ? "" : " en lotes activos: marque «Incluir lotes cerrados»")
                    : "Ninguna melga coincide con la búsqueda");
            lblNota.setText(q.cultivo().isEmpty() ? "" : "Solo melgas de " + q.cultivo()
                    + ", el cultivo de la melga actual: un trabajo no se pasa a otro cultivo.");
            if (p.idMelgaOrigen() > 0) {
                selector.tabla().seleccionar(m -> m.id() == p.idMelgaOrigen());   // a la vista, aunque no se elija
            }
            Platform.runLater(selector.campoBuscar()::requestFocus);
        }, error -> {
            selector.tabla().setMensajeVacio("No se pudieron cargar las melgas");
            DialogosFX.fallo(selector, "cargar las melgas", error);
        });
    }

    private void elegirUna(MelgaElegible m) {
        if (m != null && consulta != null && consulta.elegible(m)) {
            VentanaFX.de(selector).ifPresent(w -> w.cerrarCon(m));
        }
    }

    @FXML
    private void elegir() {
        elegirUna(selector.tabla().seleccionado().get());
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(selector);
    }
}
