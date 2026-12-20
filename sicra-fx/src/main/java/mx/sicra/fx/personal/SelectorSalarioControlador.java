package mx.sicra.fx.personal;

import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import mx.sicra.core.personal.CambioSalario;
import mx.sicra.core.personal.PersonalServicio;
import mx.sicra.core.personal.Salario;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.SelectorFX;

/**
 * Selector del salario para las personas marcadas de una actividad (Eventos → «Cambiar salario»): tipo, tarifa y
 * fecha de la tarifa; preselecciona el que comparten; confirma con un resumen antes de devolverlo. Lo abre
 * {@link SelectorSalarioFX}.
 */
public class SelectorSalarioControlador {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private Label lblQuien;
    @FXML private SelectorFX<Salario> selector;
    @FXML private Button btnElegir;

    private final PersonalServicio servicio = new PersonalServicio();
    private List<CambioSalario.Actual> actuales = List.of();
    private List<Salario> catalogo = List.of();

    /** Llamar justo después de cargar el FXML. */
    void configurar(List<CambioSalario.Actual> actuales) {
        this.actuales = List.copyOf(actuales);
        int n = actuales.size();
        lblQuien.setText(n == 0 ? "" : n == 1 ? "Para 1 persona marcada" : "Para " + n + " personas marcadas");
        cargar();
    }

    @FXML
    private void initialize() {
        selector.configurar(s -> s.idInsumo() + " " + s.nombre(), "salario", "salarios", false);
        selector.campoBuscar().setPromptText("Buscar tipo de salario…  (Enter elige el primero)");
        var t = selector.tabla();
        t.columnaTexto("Tipo de salario", Salario::nombre).setPrefWidth(340);
        NumberFormat dinero = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"));
        dinero.setMinimumFractionDigits(2);
        dinero.setMaximumFractionDigits(2);
        var tarifa = t.columnaTexto("Tarifa", s -> dinero.format(s.precio()));
        tarifa.setComparator(Comparator.comparingDouble(x -> {
            try {
                return dinero.parse(x).doubleValue();
            } catch (Exception e) {
                return 0;
            }
        }));
        tarifa.getStyleClass().add("alinear-derecha");
        tarifa.setPrefWidth(120);
        var f = t.columnaTexto("Fecha de la tarifa", s -> s.fecha() == null ? "" : FECHA.format(s.fecha()));
        f.setComparator(Comparator.comparing(x -> x.isEmpty() ? "" : x.substring(6) + x.substring(3, 5) + x.substring(0, 2)));
        f.setPrefWidth(130);
        t.setAlActivar(this::elegirUno);
        t.setMensajeVacio("Cargando salarios…");
        btnElegir.disableProperty().bind(t.seleccionado().isNull());
        selector.campoBuscar().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && !t.getItems().isEmpty()) {
                elegirUno(t.getItems().get(0));
                e.consume();
            }
        });
    }

    private void cargar() {
        TareaFX.ejecutar(servicio::salarios, l -> {
            catalogo = l;
            selector.setDatos(l);
            selector.tabla().setMensajeVacio(l.isEmpty() ? "No hay salarios: regístrelos en Insumos (MANO DE OBRA) con su precio"
                    : "Ningún salario coincide con la búsqueda");
            CambioSalario.comun(actuales).ifPresent(id -> selector.tabla().seleccionar(s -> s.idInsumo() == id));
            Platform.runLater(selector.campoBuscar()::requestFocus);
        }, error -> {
            selector.tabla().setMensajeVacio("No se pudieron cargar los salarios");
            DialogosFX.fallo(selector, "cargar los salarios", error);
        });
    }

    private void elegirUno(Salario s) {
        if (s == null) {
            return;
        }
        if (CambioSalario.sinCambio(actuales, s)) {
            DialogosFX.informar(selector, "Cambiar salario", actuales.size() == 1
                    ? "La persona ya tiene " + s.texto() + "." : "Todas ya tienen " + s.texto() + ".");
            return;
        }
        if (actuales.isEmpty()) {
            devolver(s);
            return;
        }
        DialogosFX.confirmar(selector, "Cambiar salario", CambioSalario.resumen(actuales, catalogo, s)
                + "\nEl costo de la mano de obra de la actividad se recalcula con la nueva tarifa.",
                "Cambiar salario", false, () -> devolver(s));
    }

    private void devolver(Salario s) {
        VentanaFX.de(selector).ifPresent(w -> w.cerrarCon(s));
    }

    @FXML
    private void elegir() {
        elegirUno(selector.tabla().seleccionado().get());
    }

    @FXML
    private void cancelar() {
        VentanaFX.cerrarVentanaDe(selector);
    }
}
