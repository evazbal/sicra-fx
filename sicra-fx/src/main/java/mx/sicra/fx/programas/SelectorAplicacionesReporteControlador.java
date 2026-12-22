package mx.sicra.fx.programas;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import mx.sicra.core.programas.AplicacionParaReporte;
import mx.sicra.core.programas.ProgramasServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.SelectorFX;
import mx.sicra.fx.componentes.SeleccionMultiple;

/**
 * Selector global de aplicaciones para reporte (botón «Aplicaciones…» de la pestaña Programas): todas las de la
 * empresa, de la más reciente a la más antigua, con búsqueda, filtro por programa y casillas; el reporte sale de lo
 * guardado por {@link OpcionesProgramas.ImpresionAplicaciones} (lo mismo que Imprimir en la pestaña Aplicaciones).
 * Reemplaza a SelectorAplicacionesReporte (Swing) de ProgNutUI.
 */
public class SelectorAplicacionesReporteControlador {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Opción del filtro por programa. */
    private record Programa(int id, String texto) {
        @Override
        public String toString() {
            return texto;
        }
    }

    @FXML private SelectorFX<AplicacionParaReporte> selector;
    @FXML private ToggleGroup formato;
    @FXML private RadioButton rbEstandar;
    @FXML private RadioButton rbCompacto;
    @FXML private RadioButton rbMovil;
    @FXML private Button btnGenerar;

    private final ProgramasServicio servicio = new ProgramasServicio();
    private SeleccionMultiple<AplicacionParaReporte> seleccion;
    private List<AplicacionParaReporte> todas = List.of();
    private OpcionesProgramas.ImpresionAplicaciones impresion;

    /** Llamar justo después de cargar el FXML. */
    void configurar(int idEmpresa, int idProgramaPreferido, OpcionesProgramas.ImpresionAplicaciones impresion) {
        this.impresion = impresion;
        TareaFX.ejecutar(() -> servicio.aplicacionesParaReporte(idEmpresa), l -> {
            todas = l;
            Map<Integer, Programa> programas = new LinkedHashMap<>();
            l.stream().sorted(Comparator.comparing(AplicacionParaReporte::programaYCiclo, String.CASE_INSENSITIVE_ORDER))
                    .forEach(a -> programas.putIfAbsent(a.idPrograma(), new Programa(a.idPrograma(),
                            a.programaYCiclo() + (a.lote().isBlank() || a.lote().equalsIgnoreCase(a.programa()) ? ""
                                    : "  —  Lote " + a.lote()))));
            selector.setFiltro("Todos los programas", new ArrayList<>(programas.values()),
                    (p, a) -> p.id() == a.idPrograma());
            if (idProgramaPreferido > 0 && programas.containsKey(idProgramaPreferido)) {
                selector.elegirFiltro(o -> o instanceof Programa p && p.id() == idProgramaPreferido);
            }
            selector.setDatos(l);
            selector.tabla().setMensajeVacio(l.isEmpty() ? "No hay aplicaciones registradas para la empresa"
                    : "Ninguna aplicación coincide con la búsqueda");
            Platform.runLater(selector.campoBuscar()::requestFocus);
        }, error -> {
            selector.tabla().setMensajeVacio("No se pudieron cargar las aplicaciones");
            DialogosFX.fallo(selector, "cargar las aplicaciones", error);
        });
    }

    @FXML
    private void initialize() {
        selector.configurar(a -> a.id() + " " + a.titulo() + " " + (a.fecha() == null ? "" : FECHA.format(a.fecha()))
                + " " + a.programaYCiclo() + " " + a.lote(), "aplicación", "aplicaciones", true);
        selector.setAnchoFiltro(340);
        selector.campoBuscar().setPromptText("Buscar por título, programa, ciclo, lote, fecha o ID…");
        seleccion = selector.multiple(AplicacionParaReporte::id, "");
        var t = selector.tabla();
        var id = t.columnaTexto("ID", a -> String.valueOf(a.id()));   // sin separador de miles
        id.setComparator(Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(65);
        t.columnaTexto("Título", AplicacionParaReporte::titulo).setPrefWidth(300);
        var fecha = t.columnaTexto("Fecha", a -> a.fecha() == null ? "" : FECHA.format(a.fecha()));
        fecha.setComparator(Comparator.comparing(s -> s.isEmpty() ? "" : s.substring(6) + s.substring(3, 5)
                + s.substring(0, 2)));
        fecha.setPrefWidth(95);
        t.columnaTexto("Programa / Ciclo", AplicacionParaReporte::programaYCiclo).setPrefWidth(230);
        t.columnaTexto("Lote", AplicacionParaReporte::lote).setPrefWidth(130);
        t.columnaDecimal("Costo total ($)", AplicacionParaReporte::costo, 2).setPrefWidth(115);
        t.setMensajeVacio("Cargando aplicaciones…");
        btnGenerar.disableProperty().bind(seleccion.cantidadProperty().isEqualTo(0));
    }

    @FXML
    private void generar() {
        List<Integer> ids = new ArrayList<>(seleccion.marcadas(todas).stream().map(AplicacionParaReporte::id).toList());
        if (ids.isEmpty()) {
            DialogosFX.avisar(selector, "Reporte de aplicaciones", "Marque al menos una aplicación.");
            return;
        }
        ids.sort(Comparator.reverseOrder());   // de mayor a menor id, como el selector de ProgNutUI
        OpcionesProgramas.FormatoImpresion f = rbCompacto.isSelected() ? OpcionesProgramas.FormatoImpresion.COMPACTO
                : rbMovil.isSelected() ? OpcionesProgramas.FormatoImpresion.MOVIL
                : OpcionesProgramas.FormatoImpresion.ESTANDAR;
        // La ventana queda abierta para generar otro reporte con otras aplicaciones.
        VentanaFX.de(selector).ifPresent(w -> javax.swing.SwingUtilities.invokeLater(
                () -> impresion.imprimir(w, List.copyOf(ids), f)));
    }

    @FXML
    private void cerrar() {
        VentanaFX.cerrarVentanaDe(selector);
    }
}
