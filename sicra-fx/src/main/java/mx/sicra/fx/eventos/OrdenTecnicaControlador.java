package mx.sicra.fx.eventos;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import mx.sicra.core.aplicaciones.AplicacionElegible;
import mx.sicra.core.aplicaciones.AplicacionesSeleccionServicio;
import mx.sicra.core.aplicaciones.PedidoAplicacion;
import mx.sicra.core.eventos.LoteCampo;
import mx.sicra.core.melgas.MelgaElegible;
import mx.sicra.core.ordentecnica.OrdenTecnica;
import mx.sicra.core.ordentecnica.OrdenTecnicaServicio;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;

/**
 * Orden técnica: a la izquierda las órdenes del lote (reimprimir); a la derecha la nueva (aplicación del programa —se
 * propone la de fecha más cercana—, fecha, tanques, observaciones y melgas reales). Reglas en
 * {@link OrdenTecnicaServicio}; la impresión la hace Pineapple ({@link OpcionesEventos.Anfitrion#imprimirOrden}).
 */
public class OrdenTecnicaControlador {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormat DOS = new DecimalFormat("#,##0.00");
    private static final DecimalFormat ENTERO = new DecimalFormat("#,##0");

    static final class FilaMelga {
        final MelgaElegible melga;
        final ObjectProperty<Boolean> marcada = new SimpleObjectProperty<>(false);

        FilaMelga(MelgaElegible m) {
            melga = m;
        }

        boolean marcadaSi() {
            return Boolean.TRUE.equals(marcada.get());
        }
    }

    @FXML private Label lblLote;
    @FXML private Label lblConteo;
    @FXML private TablaFX<OrdenTecnica> tablaOrdenes;
    @FXML private Button btnReimprimir;
    @FXML private Button btnEliminar;
    @FXML private TextField txtBuscar;
    @FXML private Button btnVer;
    @FXML private TablaFX<AplicacionElegible> tablaAplicaciones;
    @FXML private DatePicker dpFecha;
    @FXML private TextField txtTanques;
    @FXML private TextField txtObs;
    @FXML private Label lblMelgas;
    @FXML private Button btnTodas;
    @FXML private Button btnNinguna;
    @FXML private TablaFX<FilaMelga> tablaMelgas;
    @FXML private Label lblResumen;
    @FXML private Button btnCerrar;
    @FXML private Button btnGenerar;

    private final OrdenTecnicaServicio servicio = new OrdenTecnicaServicio();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private OpcionesEventos opciones = OpcionesEventos.minimas(0);
    private LoteCampo lote;

    @FXML
    private void initialize() {
        FormatosFX.aplicar(txtTanques, FormatosFX.decimal(2, false));
        FormatosFX.aplicar(txtObs, FormatosFX.texto(OrdenTecnicaServicio.MAX_TEXTO, true));
        dpFecha.setValue(LocalDate.now());

        fija(tablaOrdenes.columnaEntero("Folio", OrdenTecnica::folio), 60);
        fija(tablaOrdenes.columnaTexto("Fecha", o -> o.fecha() == null ? "" : FECHA.format(o.fecha())), 82);
        tablaOrdenes.columnaTexto("Aplicación", o -> "(" + o.idAplicacion() + ") " + o.aplicacion()).setPrefWidth(200);
        fija(tablaOrdenes.columnaDecimal("Tanques", OrdenTecnica::tanques, 2), 70);
        tablaOrdenes.columnaTexto("Melgas", OrdenTecnica::melgas).setPrefWidth(140);
        tablaOrdenes.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        tablaOrdenes.setMensajeVacio("El lote no tiene órdenes técnicas");
        tablaOrdenes.setAlActivar(o -> reimprimir());

        fija(tablaAplicaciones.columnaTexto("Fecha", a -> a.fecha() == null ? "" : FECHA.format(a.fecha())), 82);
        tablaAplicaciones.columnaTexto("Aplicación", a -> "(" + a.id() + ") " + a.descripcion()).setPrefWidth(260);
        tablaAplicaciones.columnaTexto("Etapa", AplicacionElegible::etapaTexto).setPrefWidth(140);
        tablaAplicaciones.columnaDecimal("Costo unitario", AplicacionElegible::costo, 2).setPrefWidth(100);
        tablaAplicaciones.columnaTexto("Nota", a -> a.insumos() == 0 ? "sin insumos" : a.sinPrecio() > 0
                ? a.sinPrecio() + (a.sinPrecio() == 1 ? " insumo sin precio" : " insumos sin precio") : "")
                .setPrefWidth(130);
        tablaAplicaciones.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tablaAplicaciones.setFilaAtenuada(a -> a.insumos() == 0);
        tablaAplicaciones.filtrarCon(txtBuscar.textProperty(), a -> a.id() + " " + a.descripcion() + " "
                + a.etapaTexto() + " " + (a.fecha() == null ? "" : FECHA.format(a.fecha())));
        tablaAplicaciones.setMensajeVacio("El programa del lote no tiene aplicaciones");
        tablaAplicaciones.seleccionado().addListener((o, a, b) -> revisar());

        fija(tablaMelgas.columnaCasilla("", f -> f.marcada).editableSi(f -> !ocupado.get()).alCambiar(f -> revisar())
                .columna(), 38);
        tablaMelgas.columnaTexto("Melga", f -> f.melga.nombre() + (f.melga.cosechada() ? " · cosechada" : ""))
                .setPrefWidth(160);
        tablaMelgas.columnaDecimal("Sup. (ha)", f -> f.melga.superficie(), 2).setPrefWidth(80);
        tablaMelgas.columnaEntero("Plantas", f -> f.melga.plantas()).setPrefWidth(90);
        tablaMelgas.columnaTexto("Siembra", f -> f.melga.siembra() == null ? "" : FECHA.format(f.melga.siembra()))
                .setPrefWidth(90);
        tablaMelgas.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tablaMelgas.setMensajeVacio("El lote no tiene melgas activas");

        txtTanques.textProperty().addListener((o, a, b) -> revisar());
        for (var n : List.of(dpFecha, txtTanques, txtObs, btnTodas, btnNinguna, txtBuscar)) {
            n.disableProperty().bind(ocupado);
        }
        btnReimprimir.disableProperty().bind(tablaOrdenes.seleccionado().isNull().or(ocupado));
        btnEliminar.disableProperty().bind(tablaOrdenes.seleccionado().isNull().or(ocupado));
        btnVer.disableProperty().bind(tablaAplicaciones.seleccionado().isNull());
        btnGenerar.disableProperty().bind(ocupado.or(tablaAplicaciones.seleccionado().isNull()));
        btnCerrar.disableProperty().bind(ocupado);
    }

    private static void fija(javafx.scene.control.TableColumn<?, ?> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    void configurar(OpcionesEventos op, LoteCampo lote) {
        this.opciones = op;
        this.lote = lote;
        lblLote.setText("Lote " + lote.nombre() + (lote.programa().isBlank() ? " · sin programa de nutrición"
                : " · programa " + lote.programa()));
        boolean imprime = op.anfitrion() != null;
        btnReimprimir.setVisible(imprime);
        btnReimprimir.setManaged(imprime);
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.ordenes(lote.id()), servicio.melgas(lote.id()),
            lote.idPrograma() > 0 ? new AplicacionesSeleccionServicio().consultar(
                    PedidoAplicacion.delPrograma(lote.idPrograma()), LocalDate.now()) : null}, r -> {
            ocupado.set(false);
            mostrarOrdenes(cast(r[0]));
            List<MelgaElegible> ms = cast(r[1]);
            tablaMelgas.setDatos(ms.stream().map(FilaMelga::new).toList());
            var q = (mx.sicra.core.aplicaciones.ConsultaAplicaciones) r[2];
            if (q != null) {
                tablaAplicaciones.setDatos(q.aplicaciones());
                if (q.sugerida() > 0) {
                    tablaAplicaciones.seleccionar(a -> a.id() == q.sugerida());
                }
            }
            revisar();
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tablaMelgas, "leer las órdenes del lote", error);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T cast(Object o) {
        return (T) o;
    }

    private void mostrarOrdenes(List<OrdenTecnica> l) {
        tablaOrdenes.setDatos(l);
        lblConteo.setText(l.size() + (l.size() == 1 ? " orden" : " órdenes"));
    }

    @FXML
    private void marcarTodas() {
        tablaMelgas.getDatos().forEach(f -> f.marcada.set(true));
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

    private void revisar() {
        List<FilaMelga> m = marcadas();
        int plantas = m.stream().mapToInt(f -> f.melga.plantas()).sum();
        lblMelgas.setText(m.isEmpty() ? "ninguna marcada"
                : m.size() + (m.size() == 1 ? " marcada · " : " marcadas · ") + ENTERO.format(plantas) + " plantas");
        tablaMelgas.refresh();
        AplicacionElegible a = tablaAplicaciones.seleccionado().get();
        var t = FormatosFX.leerDecimal(txtTanques.getText());
        lblResumen.setText(a == null ? "Elija la aplicación del programa."
                : "«" + a.descripcion() + "»" + (t == null || t.signum() <= 0 ? " · indique los tanques"
                : " · " + DOS.format(t) + " tanques") + (m.isEmpty() ? " · marque las melgas" : " · " + m.size()
                + (m.size() == 1 ? " melga" : " melgas")));
    }

    @FXML
    private void generar() {
        AplicacionElegible a = tablaAplicaciones.seleccionado().get();
        if (a == null || !tablaMelgas.confirmarEdicion()) {
            return;
        }
        var tq = FormatosFX.leerDecimal(txtTanques.getText());
        if (tq == null || !(tq.doubleValue() > 0)) {   // primero los tanques: no ofrecer «todo el lote» para luego fallar
            DialogosFX.avisar(tablaMelgas, "Orden técnica", "Indique el número de tanques que se van a aplicar.");
            return;
        }
        if (marcadas().isEmpty()) {
            // sin melgas marcadas: advertir y ofrecer la orden para TODO el lote (no se asume en silencio)
            int n = tablaMelgas.getDatos().size();
            if (n == 0) {
                DialogosFX.avisar(tablaMelgas, "Orden técnica", "El lote no tiene melgas activas.");
                return;
            }
            DialogosFX.confirmar(tablaMelgas, "No marcó ninguna melga",
                    "La orden técnica debe indicar en qué melgas se aplica.\n\n¿Generarla para TODO el lote ("
                    + n + (n == 1 ? " melga" : " melgas") + ", " + ENTERO.format(tablaMelgas.getDatos().stream()
                    .mapToInt(f -> f.melga.plantas()).sum()) + " plantas)? Si no, cancele y marque las melgas.",
                    "Sí, todo el lote", false, () -> {
                        marcarTodas();
                        generar();
                    });
            return;
        }
        var t = FormatosFX.leerDecimal(txtTanques.getText());
        double tanques = t == null ? 0 : t.doubleValue();
        List<Integer> ids = marcadas().stream().map(f -> f.melga.id()).toList();
        LocalDate fecha = dpFecha.getValue();
        String obs = txtObs.getText();
        ocupado.set(true);
        TareaFX.ejecutar(() -> {
            OrdenTecnica o = servicio.crear(lote.id(), fecha, a.id(), tanques, obs, ids);
            if (opciones.auditar() != null) {
                opciones.auditar().registrar("ordentecnica", "INSERT", o.folio());
            }
            return new Object[]{o, servicio.ordenes(lote.id())};
        }, r -> {
            ocupado.set(false);
            OrdenTecnica o = (OrdenTecnica) r[0];
            mostrarOrdenes(cast(r[1]));
            tablaOrdenes.seleccionar(x -> x.folio() == o.folio());
            DialogosFX.notificar(tablaMelgas, "Orden técnica " + o.folio() + " generada");
            txtTanques.clear();
            txtObs.clear();
            marcarNinguna();
            imprimir(o);
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tablaMelgas, "Orden técnica", n.getMessage());
            } else {
                DialogosFX.fallo(tablaMelgas, "generar la orden técnica", error);
            }
        });
    }

    @FXML
    private void eliminar() {
        OrdenTecnica o = tablaOrdenes.seleccionado().get();
        if (o == null) {
            return;
        }
        DialogosFX.confirmar(tablaOrdenes, "Eliminar orden técnica",
                "¿Eliminar la orden técnica " + o.folio() + " (" + o.aplicacion() + ", " + o.melgas()
                + ")?\n\nNo se puede deshacer.", "Eliminar", true, () -> {
                    ocupado.set(true);
                    TareaFX.ejecutar(() -> {
                        servicio.eliminar(o.folio(), opciones.idEmpresa());
                        if (opciones.auditar() != null) {
                            opciones.auditar().registrar("ordentecnica", "DELETE", o.folio());
                        }
                        return servicio.ordenes(lote.id());
                    }, l -> {
                        ocupado.set(false);
                        mostrarOrdenes(l);
                        DialogosFX.notificar(tablaOrdenes, "Orden técnica " + o.folio() + " eliminada");
                    }, error -> {
                        ocupado.set(false);
                        if (error instanceof ErrorNegocio n) {
                            DialogosFX.avisar(tablaOrdenes, "Orden técnica", n.getMessage());
                        } else {
                            DialogosFX.fallo(tablaOrdenes, "eliminar la orden técnica", error);
                        }
                    });
                });
    }

    @FXML
    private void reimprimir() {
        OrdenTecnica o = tablaOrdenes.seleccionado().get();
        if (o != null) {
            imprimir(o);
        }
    }

    private void imprimir(OrdenTecnica o) {
        if (opciones.anfitrion() != null) {
            enSwing(w -> opciones.anfitrion().imprimirOrden(w, o, lote.nombre()));
        }
    }

    @FXML
    private void verAplicacion() {
        AplicacionElegible a = tablaAplicaciones.seleccionado().get();
        if (a != null && opciones.anfitrion() != null) {
            enSwing(w -> opciones.anfitrion().verAplicacion(w, a.id(), lote.programa(), lote.cicloPrograma()));
        }
    }

    @FXML
    private void cerrar() {
        VentanaFX.cerrarVentanaDe(tablaMelgas);
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(tablaMelgas).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }
}
