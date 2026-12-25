package mx.sicra.fx.almacen;

import java.text.DecimalFormat;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;
import java.util.function.Predicate;
import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.almacen.ExistenciasServicio;
import mx.sicra.core.almacen.ExistenciasServicio.Existencia;
import mx.sicra.core.almacen.ExistenciasServicio.Kardex;
import mx.sicra.core.almacen.ExistenciasServicio.Movimiento;
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Existencias» (solo consulta): a la izquierda los insumos del almacén de arriba con su existencia y un valor
 * <b>estimado</b> (existencia × último precio); a la derecha el kardex del insumo elegido por periodo. Doble clic en un
 * movimiento abre su documento en la pestaña que le toca. Fuente única: {@link ExistenciasServicio}.
 */
final class ExistenciasPanel implements AlmacenPantalla.PanelAlmacen {

    private static final DecimalFormat NUM = new DecimalFormat("#,##0.00");
    private static final DecimalFormat PESOS = new DecimalFormat("$#,##0.00");
    private static final String TODAS = "Todas las categorías";

    private final AlmacenPantalla p;
    private final ExistenciasServicio servicio = new ExistenciasServicio();
    private final SplitPane vista = new SplitPane();
    private FichaAlmacen almacen;
    private boolean cargado;

    // ---- existencias
    private final TablaFX<Existencia> lista = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final ComboBox<String> cmbCategoria = new ComboBox<>();
    private final CheckBox chkSoloCon = new CheckBox("Solo con existencia");
    private final Label lblPie = new Label();
    private final MenuButton btnInventario = new MenuButton("Imprimir inventario");

    // ---- kardex
    private Existencia enKardex;
    private final Label lblInsumo = new Label("Elija un insumo para ver sus movimientos.");
    private final DatePicker dpDesde = new DatePicker(LocalDate.now().withDayOfYear(1));
    private final DatePicker dpHasta = new DatePicker(LocalDate.now());
    private final CheckBox chkCancelados = new CheckBox("Ver cancelados");
    private final Button btnKardex = new Button("Imprimir movimientos");
    private final TablaFX<Movimiento> kardex = new TablaFX<>();
    private final Label lblResumen = new Label();
    private final Label lblDescuadre = new Label();

    ExistenciasPanel(AlmacenPantalla p) {
        this.p = p;
        construir();
    }

    @Override
    public Node vista() {
        return vista;
    }

    @Override
    public void alMostrar() {
        if (!cargado && almacen != null) {
            cargar();
        }
    }

    @Override
    public void alCambiarAlmacen(FichaAlmacen a) {
        almacen = a;
        lista.setDatos(List.of());
        lista.setMensajeVacio(a == null ? "Elija el almacén arriba." : "Cargando las existencias…");
        limpiarKardex();
        cargado = false;
        if (a != null && vista.getScene() != null) {
            cargar();
        }
    }

    // =================================================================================== armado

    private void construir() {
        vista.setPadding(new Insets(10, 2, 2, 2));
        vista.getItems().addAll(construirLista(), construirKardex());
        vista.setDividerPositions(0.55);
    }

    private Node construirLista() {
        txtBuscar.setPromptText("Buscar por folio, insumo o marca");
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);
        cmbCategoria.setItems(FXCollections.observableArrayList(TODAS));
        cmbCategoria.setValue(TODAS);
        cmbCategoria.setPrefWidth(190);
        chkSoloCon.setSelected(true);
        chkSoloCon.selectedProperty().addListener((o, a, b) -> cargar());
        HBox busca = new HBox(8, txtBuscar, cmbCategoria, chkSoloCon);
        busca.setAlignment(Pos.CENTER_LEFT);

        fija(lista.columnaId("Folio", Existencia::idInsumo), 52);
        lista.columnaTexto("Insumo", Existencia::insumo).setPrefWidth(200);
        fija(lista.columnaTexto("Categoría", Existencia::categoria), 105);
        fija(lista.columnaDecimal("Existencia", Existencia::existencia, 2), 88);
        fija(lista.columnaTexto("Unid.", Existencia::unidad), 52);
        TableColumn<Existencia, String> um = lista.columnaTexto("Últ. mov.",
                e -> e.ultimoMovimiento() == null ? "" : AjustesPanel.FECHA.format(e.ultimoMovimiento()));
        um.setComparator((x, y) -> fecha(x).compareTo(fecha(y)));
        fija(um, 88);
        fija(lista.columnaTexto("Últ. precio",
                e -> e.precio() == null ? "Sin precio" : PESOS.format(e.precio())), 85);
        TableColumn<Existencia, Number> val = lista.columnaDecimal("Valor est.",
                e -> e.valor() == null ? null : e.valor(), 2);
        fija(val, 95);
        lista.columnaTexto("Marca", Existencia::marca).setPrefWidth(110);
        lista.filtrarCon(txtBuscar.textProperty(), e -> e.idInsumo() + " " + e.insumo() + " " + e.marca());
        lista.filtrarTambien(Bindings.createObjectBinding(() -> {
            String c = cmbCategoria.getValue();
            Predicate<Existencia> pr = c == null || TODAS.equals(c) ? e -> true : e -> c.equals(e.categoria());
            return pr;
        }, cmbCategoria.valueProperty()));
        lista.setFilaAtenuada(e -> e.existencia() <= 0.0001);
        lista.setMensajeVacio("Elija el almacén arriba.");
        lista.seleccionado().addListener((o, a, b) -> elegir(b));
        lista.filasVisibles().addListener((o, a, b) -> actualizarPie());

        lblPie.getStyleClass().add("text-muted");
        lblPie.setWrapText(true);
        btnInventario.setGraphic(new FontIcon("mdi2p-printer-outline"));
        btnInventario.getItems().addAll(
                opcion("Inventario completo", "Todos los insumos, también los que están en cero.",
                        OpcionesAlmacen.ReporteInventario.COMPLETO),
                opcion("Solo con existencia", "Solo los insumos que tienen existencia.",
                        OpcionesAlmacen.ReporteInventario.CON_EXISTENCIA),
                opcion("Valor del inventario", "Con existencia, por categoría, con último precio y valor estimado.",
                        OpcionesAlmacen.ReporteInventario.VALOR));
        btnInventario.setVisible(p.opciones().anfitrion() != null);
        btnInventario.managedProperty().bind(btnInventario.visibleProperty());
        btnInventario.disableProperty().bind(p.ocupado.or(p.almacen().isNull()));
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox pie = new HBox(10, lblPie, esp, btnInventario);
        pie.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(lblPie, Priority.SOMETIMES);

        VBox caja = new VBox(8, busca, lista, pie);
        VBox.setVgrow(lista, Priority.ALWAYS);
        caja.setPadding(new Insets(0, 8, 0, 0));
        return caja;
    }

    private Node construirKardex() {
        lblInsumo.getStyleClass().add("title-4");
        lblInsumo.setWrapText(true);
        FormatosFX.hastaHoy(dpDesde);
        FormatosFX.hastaHoy(dpHasta);
        dpDesde.setPrefWidth(135);
        dpHasta.setPrefWidth(135);
        dpDesde.setPromptText("Sin límite");
        dpHasta.setPromptText("Sin límite");
        Button btnTodo = new Button("Todo");
        btnTodo.setOnAction(e -> {
            dpDesde.setValue(null);
            dpHasta.setValue(null);
        });
        dpDesde.valueProperty().addListener((o, a, b) -> cargarKardex());
        dpHasta.valueProperty().addListener((o, a, b) -> cargarKardex());
        chkCancelados.selectedProperty().addListener((o, a, b) -> cargarKardex());
        HBox periodo = new HBox(8, AlmacenPantalla.etiqueta("Desde"), dpDesde, AlmacenPantalla.etiqueta("Hasta"),
                dpHasta, btnTodo, chkCancelados);
        periodo.setAlignment(Pos.CENTER_LEFT);

        FontIcon alerta = new FontIcon("mdi2a-alert-circle-outline");
        alerta.getStyleClass().add("texto-riesgo");
        lblDescuadre.setGraphic(alerta);
        lblDescuadre.getStyleClass().add("texto-riesgo");
        lblDescuadre.setWrapText(true);
        lblDescuadre.setVisible(false);
        lblDescuadre.managedProperty().bind(lblDescuadre.visibleProperty());

        fija(kardex.columnaTexto("Folio", Movimiento::folioTexto), 62);
        TableColumn<Movimiento, String> f = kardex.columnaTexto("Fecha", m -> AjustesPanel.FECHA.format(m.fecha()));
        f.setSortable(false);
        fija(f, 88);
        kardex.columnaTexto("Movimiento", m -> m.clase().rotulo() + (m.detalle().isBlank() ? "" : ": " + m.detalle())
                + (m.activo() ? "" : " (cancelado)")).setPrefWidth(150);
        kardex.columnaTexto("Proveedor / destino", Movimiento::contraparte).setPrefWidth(170);
        fija(kardex.columnaTexto("Doc.", Movimiento::documento), 55);
        fija(kardex.columnaDecimal("Entra", m -> m.entra() == 0 ? null : m.entra(), 2), 80);
        fija(kardex.columnaDecimal("Sale", m -> m.sale() == 0 ? null : m.sale(), 2), 80);
        fija(kardex.columnaDecimal("Saldo", Movimiento::saldo, 2), 80);
        kardex.getColumns().forEach(c -> c.setSortable(false));
        kardex.setFilaAtenuada(m -> !m.activo());
        kardex.setMensajeVacio("Elija un insumo a la izquierda.");
        kardex.setAlActivar(m -> p.abrirMovimiento(m));

        lblResumen.getStyleClass().add("text-muted");
        lblResumen.setWrapText(true);
        btnKardex.setGraphic(new FontIcon("mdi2p-printer-outline"));
        btnKardex.setOnAction(e -> imprimirKardex());
        btnKardex.setVisible(p.opciones().anfitrion() != null);
        btnKardex.managedProperty().bind(btnKardex.visibleProperty());
        btnKardex.setDisable(true);
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox pie = new HBox(10, lblResumen, esp, btnKardex);
        pie.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(lblResumen, Priority.SOMETIMES);
        Label ayuda = new Label("Doble clic en un movimiento abre su documento. Los cancelados no mueven el saldo.");
        ayuda.getStyleClass().add("text-muted");

        VBox caja = new VBox(8, lblInsumo, periodo, lblDescuadre, kardex, pie, ayuda);
        VBox.setVgrow(kardex, Priority.ALWAYS);
        caja.setPadding(new Insets(0, 0, 0, 8));
        return caja;
    }

    // =================================================================================== existencias

    private void cargar() {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        cargado = true;
        boolean solo = chkSoloCon.isSelected();
        int mantener = enKardex != null ? enKardex.idInsumo() : 0;
        p.ejecutar(() -> servicio.existencias(p.opciones().idEmpresa(), a.id(), solo), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            String cat = cmbCategoria.getValue();
            TreeSet<String> cats = new TreeSet<>();
            l.forEach(e -> {
                if (!e.categoria().isBlank()) {
                    cats.add(e.categoria());
                }
            });
            List<String> opciones = new java.util.ArrayList<>();
            opciones.add(TODAS);
            opciones.addAll(cats);
            cmbCategoria.setItems(FXCollections.observableArrayList(opciones));
            cmbCategoria.setValue(opciones.contains(cat) ? cat : TODAS);
            lista.setDatos(l);
            lista.setMensajeVacio(solo ? "El almacén no tiene existencias." : "El almacén no tiene insumos.");
            if (mantener > 0 && !lista.seleccionar(e -> e.idInsumo() == mantener)) {
                limpiarKardex();
            }
            actualizarPie();
        }, "leer las existencias");
    }

    private void actualizarPie() {
        List<Existencia> visibles = lista.getItems();
        double valor = 0;
        int sinPrecio = 0;
        for (Existencia e : visibles) {
            if (e.valor() == null) {
                if (e.existencia() > 0.0001) {
                    sinPrecio++;
                }
            } else {
                valor += e.valor();
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(visibles.size()).append(visibles.size() == 1 ? " insumo" : " insumos");
        sb.append(" · valor estimado ").append(PESOS.format(valor));
        if (sinPrecio > 0) {
            sb.append(" · ").append(sinPrecio).append(sinPrecio == 1 ? " sin precio" : " sin precio capturado");
        }
        sb.append("\nEstimado = existencia × último precio del módulo de Precios; no es costo contable.");
        lblPie.setText(sb.toString());
    }

    private MenuItem opcion(String texto, String detalle, OpcionesAlmacen.ReporteInventario cual) {
        MenuItem m = new MenuItem(texto + "  ·  " + detalle);
        m.setOnAction(e -> imprimirInventario(cual));
        return m;
    }

    private void imprimirInventario(OpcionesAlmacen.ReporteInventario cual) {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        p.enSwing(w -> p.opciones().anfitrion().reporteInventario(w, a.id(), a.nombre(), cual));
    }

    // =================================================================================== kardex

    private void elegir(Existencia e) {
        if (e == null) {
            return;
        }
        enKardex = e;
        lblInsumo.setText(e.insumo() + (e.unidad().isBlank() ? "" : " (" + e.unidad() + ")"));
        btnKardex.setDisable(false);
        cargarKardex();
    }

    private void limpiarKardex() {
        enKardex = null;
        kardex.setDatos(List.of());
        kardex.setMensajeVacio("Elija un insumo a la izquierda.");
        lblInsumo.setText("Elija un insumo para ver sus movimientos.");
        lblResumen.setText("");
        lblDescuadre.setVisible(false);
        btnKardex.setDisable(true);
    }

    private void cargarKardex() {
        FichaAlmacen a = almacen;
        Existencia e = enKardex;
        if (a == null || e == null) {
            return;
        }
        LocalDate desde = dpDesde.getValue(), hasta = dpHasta.getValue();
        boolean can = chkCancelados.isSelected();
        p.ejecutar(() -> servicio.kardex(p.opciones().idEmpresa(), a.id(), e.idInsumo(), desde, hasta, can), k -> {
            if (enKardex == null || enKardex.idInsumo() != e.idInsumo() || almacen == null || almacen.id() != a.id()) {
                return;
            }
            mostrarKardex(k, e);
        }, "leer los movimientos");
    }

    private void mostrarKardex(Kardex k, Existencia e) {
        kardex.setDatos(k.movimientos());
        kardex.setMensajeVacio("Sin movimientos en el periodo.");
        String u = e.unidad().isBlank() ? "" : " " + e.unidad();
        lblResumen.setText("Saldo inicial " + NUM.format(k.saldoInicial()) + u + " · entró " + NUM.format(k.entro())
                + " · salió " + NUM.format(k.salio()) + " · saldo final " + NUM.format(k.saldoFinal()) + u
                + "\nExistencia hoy: " + NUM.format(k.existencia()) + u);
        if (k.descuadre()) {
            lblDescuadre.setText("La existencia guardada (" + NUM.format(k.existencia()) + u + ") no cuadra con sus "
                    + "movimientos: " + (k.sinExplicar() > 0 ? "sobran " : "faltan ") + NUM.format(Math.abs(k.sinExplicar())) + u
                    + " sin documento que los explique. Revise la captura "
                    + "o corrija con un ajuste de inventario.");
            lblDescuadre.setVisible(true);
        } else {
            lblDescuadre.setVisible(false);
        }
    }

    private void imprimirKardex() {
        FichaAlmacen a = almacen;
        Existencia e = enKardex;
        if (a == null || e == null) {
            return;
        }
        LocalDate desde = dpDesde.getValue(), hasta = dpHasta.getValue();
        p.enSwing(w -> p.opciones().anfitrion().reporteKardex(w, a.id(), a.nombre(), e.idInsumo(), desde, hasta));
    }

    /** Columna de ancho fijo (números, fechas): el espacio que sobra va a las de nombre. */
    private static void fija(TableColumn<?, ?> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    private static LocalDate fecha(String s) {
        return s == null || s.isBlank() ? LocalDate.MIN : LocalDate.parse(s, AjustesPanel.FECHA);
    }
}
