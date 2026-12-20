package mx.sicra.fx.aplicaciones;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.input.KeyCode;
import mx.sicra.core.aplicaciones.AplicacionElegible;
import mx.sicra.core.aplicaciones.AplicacionesSeleccionServicio;
import mx.sicra.core.aplicaciones.ConsultaAplicaciones;
import mx.sicra.core.aplicaciones.InsumoDeAplicacion;
import mx.sicra.core.aplicaciones.PedidoAplicacion;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.SelectorFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Selector de UNA aplicación del programa de nutrición (Eventos, Aplicación múltiple, reportes de campo): tabla
 * con fecha, etapa, insumos y costo; abajo los insumos y dosis de la elegida. Preselecciona la de fecha más cercana
 * a hoy; sin insumos o ya agregadas no se eligen. Lo abre {@link SelectorAplicacionFX}.
 */
public class SelectorAplicacionControlador {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @FXML private Label lblPrograma;
    @FXML private SplitPane split;
    @FXML private SelectorFX<AplicacionElegible> selector;
    @FXML private Label lblDetalle;
    @FXML private TablaFX<InsumoDeAplicacion> tablaInsumos;
    @FXML private Label lblTotal;
    @FXML private Button btnElegir;

    private final AplicacionesSeleccionServicio servicio = new AplicacionesSeleccionServicio();
    private final NumberFormat dinero = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("es-MX"));
    private ConsultaAplicaciones consulta;

    /** Llamar justo después de cargar el FXML. */
    void configurar(PedidoAplicacion pedido, String programa) {
        lblPrograma.setText(programa == null ? "" : programa);
        lblPrograma.setVisible(programa != null && !programa.isBlank());
        lblPrograma.setManaged(lblPrograma.isVisible());
        cargar(pedido);
    }

    @FXML
    private void initialize() {
        dinero.setMinimumFractionDigits(2);
        dinero.setMaximumFractionDigits(2);
        DivisorFX.recordar(split, "selector-aplicacion", 0.66);
        selector.configurar(a -> a.id() + " " + a.descripcion() + " " + a.etapaTexto()
                + (a.fecha() == null ? "" : " " + FECHA.format(a.fecha())), "aplicación", "aplicaciones", true);
        selector.campoBuscar().setPromptText("Buscar descripción, fecha, etapa o ID…  (Enter elige la primera)");
        selector.setEtiquetas(a -> consulta == null ? null : consulta.etiqueta(a));
        var t = selector.tabla();
        var id = t.columnaTexto("ID", a -> String.valueOf(a.id()));
        id.setComparator(Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(60);
        selector.columnaConEstado("Descripción", AplicacionElegible::descripcion).setPrefWidth(330);
        var f = t.columnaTexto("Fecha", a -> a.fecha() == null ? "" : FECHA.format(a.fecha()));
        f.setComparator(Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5) + s.substring(0, 2)));
        f.setPrefWidth(95);
        t.columnaTexto("Etapa objetivo", AplicacionElegible::etapaTexto).setPrefWidth(160);
        t.columnaEntero("Insumos", AplicacionElegible::insumos).setPrefWidth(75);
        var costo = t.columnaTexto("Costo", a -> dinero.format(a.costo()));
        costo.setComparator(Comparator.comparingDouble(this::valor));
        costo.getStyleClass().add("alinear-derecha");
        costo.setPrefWidth(115);
        t.setFilaAtenuada(a -> consulta != null && !consulta.elegible(a));
        t.setAlActivar(this::elegirUna);
        t.setMensajeVacio("Cargando aplicaciones…");
        btnElegir.disableProperty().bind(Bindings.createBooleanBinding(() -> {
            AplicacionElegible a = t.seleccionado().get();
            return a == null || consulta == null || !consulta.elegible(a);
        }, t.seleccionado()));
        t.seleccionado().addListener((o, a, b) -> detalle(b));

        tablaInsumos.columnaTexto("Insumo", InsumoDeAplicacion::nombre).setPrefWidth(300);
        tablaInsumos.columnaDecimal("Dosis", InsumoDeAplicacion::dosis, 2).setPrefWidth(90);
        tablaInsumos.columnaTexto("Unidad", InsumoDeAplicacion::unidad).setPrefWidth(70);
        var precio = tablaInsumos.columnaTexto("Último precio", i -> i.precio() == null ? "sin precio" : dinero.format(i.precio()));
        precio.getStyleClass().add("alinear-derecha");
        precio.setPrefWidth(120);
        var imp = tablaInsumos.columnaTexto("Importe", i -> dinero.format(i.importe()));
        imp.getStyleClass().add("alinear-derecha");
        imp.setPrefWidth(120);
        tablaInsumos.setFilaAtenuada(i -> i.precio() == null);
        tablaInsumos.setMensajeVacio("Elija una aplicación para ver sus insumos");

        selector.campoBuscar().addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER && consulta != null) {
                t.getItems().stream().filter(consulta::elegible).findFirst().ifPresent(this::elegirUna);
                e.consume();
            }
        });
    }

    private double valor(String moneda) {
        try {
            return dinero.parse(moneda).doubleValue();
        } catch (Exception e) {
            return 0;
        }
    }

    private void cargar(PedidoAplicacion pedido) {
        TareaFX.ejecutar(() -> servicio.consultar(pedido, LocalDate.now()), q -> {
            consulta = q;
            selector.setDatos(q.aplicaciones());
            selector.tabla().setMensajeVacio(q.aplicaciones().isEmpty() ? "El programa no tiene aplicaciones"
                    : "Ninguna aplicación coincide con la búsqueda");
            if (q.sugerida() != 0) {
                selector.tabla().seleccionar(a -> a.id() == q.sugerida());
            }
            Platform.runLater(selector.campoBuscar()::requestFocus);
        }, error -> {
            selector.tabla().setMensajeVacio("No se pudieron cargar las aplicaciones");
            DialogosFX.fallo(selector, "cargar las aplicaciones", error);
        });
    }

    private void detalle(AplicacionElegible a) {
        if (a == null) {
            lblDetalle.setText("Insumos");
            tablaInsumos.setDatos(List.of());
            lblTotal.setText("");
            return;
        }
        lblDetalle.setText("Insumos de (" + a.id() + ") " + a.descripcion());
        tablaInsumos.setMensajeVacio(a.insumos() == 0 ? "Esta aplicación no tiene insumos: complétela en el programa"
                : "Cargando insumos…");
        tablaInsumos.setDatos(List.of());
        lblTotal.setText("");
        if (a.insumos() == 0) {
            return;
        }
        int idPedido = a.id();
        TareaFX.ejecutar(() -> servicio.insumos(idPedido), l -> {
            AplicacionElegible actual = selector.tabla().seleccionado().get();
            if (actual == null || actual.id() != idPedido) {
                return;   // ya eligieron otra
            }
            tablaInsumos.setDatos(l);
            lblTotal.setText("Costo: " + dinero.format(a.costo())
                    + (a.sinPrecio() > 0 ? "  (sin contar " + a.sinPrecio()
                    + (a.sinPrecio() == 1 ? " insumo sin precio)" : " insumos sin precio)") : ""));
        }, error -> DialogosFX.fallo(selector, "cargar los insumos de la aplicación", error));
    }

    private void elegirUna(AplicacionElegible a) {
        if (a != null && consulta != null && consulta.elegible(a)) {
            VentanaFX.de(selector).ifPresent(w -> w.cerrarCon(a));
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
