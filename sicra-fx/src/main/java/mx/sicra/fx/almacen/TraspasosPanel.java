package mx.sicra.fx.almacen;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.core.almacen.Inventario;
import mx.sicra.core.almacen.TraspasosServicio;
import mx.sicra.core.almacen.TraspasosServicio.Captura;
import mx.sicra.core.almacen.TraspasosServicio.Linea;
import mx.sicra.core.almacen.TraspasosServicio.Regreso;
import mx.sicra.core.almacen.TraspasosServicio.Renglon;
import mx.sicra.core.almacen.TraspasosServicio.Traspaso;
import mx.sicra.core.insumos.InsumoElegible;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.insumos.OpcionesSelectorInsumos;
import mx.sicra.fx.insumos.SelectorInsumosFX;
import mx.sicra.fx.tema.TemaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Traspasos»: mercancía que pasa de un almacén a otro. Un traspaso nuevo sale del almacén elegido arriba; la
 * lista muestra los dos sentidos (lo que sale y lo que entra). Las reglas (todo o nada, existencia del origen para lo
 * que sale y del destino para lo que regresa, destino fijo) son del núcleo {@link TraspasosServicio}.
 */
final class TraspasosPanel implements AlmacenPantalla.PanelAlmacen {

    /** Un insumo en la ficha: capturada, guardada (0 = nuevo) y existencia en origen y destino. */
    static final class FilaInsumo {
        final int idInsumo;
        final String insumo, categoria;
        final double guardada;
        double enOrigen, enDestino;
        final ObjectProperty<Number> cantidad = new SimpleObjectProperty<>(this, "cantidad");

        FilaInsumo(int idInsumo, String insumo, String categoria, double guardada, double enOrigen, double enDestino) {
            this.idInsumo = idInsumo;
            this.insumo = insumo;
            this.categoria = categoria;
            this.guardada = guardada;
            this.enOrigen = enOrigen;
            this.enDestino = enDestino;
            cantidad.set(guardada > 0 ? guardada : null);
        }

        double valor() {
            return cantidad.get() == null ? 0 : cantidad.get().doubleValue();
        }

        /** Qué impide la cantidad capturada; null = se puede. */
        String problema(double v) {
            if (v > guardada + enOrigen + Inventario.TOLERANCIA) {
                return "No alcanza: en el origen hay " + AjustesPanel.formato(enOrigen)
                        + (guardada > 0 ? " además de las " + AjustesPanel.formato(guardada) + " ya traspasadas" : "")
                        + ".";
            }
            if (guardada > 0 && guardada - v > enDestino + Inventario.TOLERANCIA) {
                return "Del destino solo pueden regresar " + AjustesPanel.formato(enDestino)
                        + ": lo demás ya se usó ahí.";
            }
            return null;
        }
    }

    private final AlmacenPantalla p;
    private final SplitPane vista = new SplitPane();
    private FichaAlmacen almacen;
    private boolean cargado;

    // ---- lista
    private final TablaFX<Traspaso> lista = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final DatePicker dpDesde = new DatePicker(LocalDate.now().minusMonths(6));
    private final DatePicker dpHasta = new DatePicker(LocalDate.now());
    private final CheckBox chkCanceladas = new CheckBox("Ver cancelados");
    /** Documento a mostrar en cuanto llegue la lista (doble clic en el kardex de Existencias). */
    private int folioPendiente;
    private final Label lblConteo = new Label();
    private final Button btnInventario = new Button("Inventario del almacén");

    // ---- ficha
    private final Label lblFicha = new Label();
    private final Label lblEstado = new Label();
    private final ComboBox<FichaAlmacen> cmbDestino = new ComboBox<>();
    private final DatePicker dpFecha = new DatePicker(LocalDate.now());
    private final TextField txtReferencia = new TextField();
    private final TextField txtObs = new TextField();
    private final TablaFX<FilaInsumo> insumos = new TablaFX<>();
    private final ObservableList<FilaInsumo> filas = insumos.getDatos();
    private final Label lblInsumos = new Label();
    private final Button btnAgregar = new Button("Agregar insumos…");
    private final Button btnQuitar = new Button("Quitar");
    private final Button btnNuevo = new Button("Nuevo traspaso");
    private final Button btnGuardar = new Button("Guardar");
    private final Button btnCancelar = new Button("Cancelar traspaso");
    private final Button btnRegreso = new Button("Traspaso de regreso…");
    private final Button btnImprimir = new Button("Imprimir");

    /** Lo que muestra la ficha: null = traspaso nuevo. */
    private Traspaso enFicha;
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private final BooleanProperty esGuardado = new SimpleBooleanProperty();
    private boolean llenando;
    private boolean regresando;

    TraspasosPanel(AlmacenPantalla p) {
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
            cargado = true;
            recargar(0);
        }
    }

    @Override
    public void alCambiarAlmacen(FichaAlmacen a) {
        almacen = a;
        nuevo();
        lista.setDatos(List.of());
        lista.setMensajeVacio(a == null ? "Elija el almacén arriba." : "Cargando los traspasos…");
        cargado = false;
        if (a != null && vista.getScene() != null) {
            cargado = true;
            recargar(0);
        }
    }

    // =================================================================================== armado

    private void construir() {
        vista.setPadding(new Insets(10, 2, 2, 2));
        vista.getItems().addAll(construirLista(), construirFicha());
        vista.setDividerPositions(0.47);
        p.fijarAlmacenMientras(sucio);
    }

    private Node construirLista() {
        txtBuscar.setPromptText("Buscar por folio, almacén o referencia");
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);
        FormatosFX.hastaHoy(dpDesde);
        FormatosFX.hastaHoy(dpHasta);
        dpDesde.setPrefWidth(130);
        dpHasta.setPrefWidth(130);
        dpDesde.setPromptText("Sin límite");
        dpHasta.setPromptText("Sin límite");
        Button btnTodo = new Button("Todo");
        btnTodo.setOnAction(e -> {
            dpDesde.setValue(null);
            dpHasta.setValue(null);
        });
        HBox periodo = new HBox(8, AlmacenPantalla.etiqueta("Desde"), dpDesde, AlmacenPantalla.etiqueta("Hasta"),
                dpHasta, btnTodo, chkCanceladas);
        periodo.setAlignment(Pos.CENTER_LEFT);
        lblConteo.getStyleClass().add("text-muted");
        HBox busca = new HBox(8, txtBuscar, lblConteo);
        busca.setAlignment(Pos.CENTER_LEFT);

        lista.columnaId("Folio", Traspaso::id);
        TableColumn<Traspaso, String> f = lista.columnaTexto("Fecha", e -> AjustesPanel.FECHA.format(e.fecha()));
        f.setComparator((x, y) -> LocalDate.parse(x, AjustesPanel.FECHA).compareTo(LocalDate.parse(y, AjustesPanel.FECHA)));
        f.setPrefWidth(92);
        TableColumn<Traspaso, String> sentido = lista.columnaTexto("Sentido", this::sentido);
        sentido.setPrefWidth(90);
        sentido.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.getStyleClass().add("pildora-mtto");
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                if (vacio || s == null) {
                    setGraphic(null);
                    return;
                }
                lbl.setText(s);
                lbl.getStyleClass().removeAll("amarillo", "verde");
                lbl.getStyleClass().add(s.startsWith("Sale") ? "amarillo" : "verde");
                setGraphic(lbl);
            }
        });
        lista.columnaTexto("Almacén", this::otroAlmacen).setPrefWidth(150);
        lista.columnaTexto("Referencia", Traspaso::referencia).setPrefWidth(110);
        lista.columnaEntero("Insumos", Traspaso::insumos).setPrefWidth(70);
        TableColumn<Traspaso, String> est = lista.columnaTexto("Estado", e -> e.activo() ? "Activo" : "Cancelado");
        est.setPrefWidth(95);
        est.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.getStyleClass().add("pildora-mtto");
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                if (vacio || s == null) {
                    setGraphic(null);
                    return;
                }
                lbl.setText(s);
                lbl.getStyleClass().removeAll("verde", "rojo");
                lbl.getStyleClass().add("Activo".equals(s) ? "verde" : "rojo");
                setGraphic(lbl);
            }
        });
        est.visibleProperty().bind(chkCanceladas.selectedProperty());
        lista.filtrarCon(txtBuscar.textProperty(), e -> e.id() + " " + e.origen() + " " + e.destino() + " "
                + e.referencia());
        lista.setFilaAtenuada(e -> !e.activo());
        lista.setMensajeVacio("Elija el almacén arriba.");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int n = lista.filasVisibles().get();
            return n + (n == 1 ? " traspaso" : " traspasos");
        }, lista.filasVisibles()));
        lista.seleccionado().addListener((o, a, b) -> alElegir(a, b));

        btnInventario.setGraphic(new FontIcon("mdi2f-file-document-outline"));
        btnInventario.setVisible(p.opciones().anfitrion() != null);
        btnInventario.managedProperty().bind(btnInventario.visibleProperty());
        btnInventario.setOnAction(e -> {
            FichaAlmacen a = almacen;
            if (a != null) {
                p.enSwing(w -> p.opciones().anfitrion().reporteInventario(w, a.id(), a.nombre()));
            }
        });
        HBox pie = new HBox(btnInventario);
        dpDesde.valueProperty().addListener((o, a, b) -> recargar(0));
        dpHasta.valueProperty().addListener((o, a, b) -> recargar(0));
        chkCanceladas.selectedProperty().addListener((o, a, b) -> recargar(0));

        VBox caja = new VBox(8, periodo, busca, lista, pie);
        VBox.setVgrow(lista, Priority.ALWAYS);
        caja.setPadding(new Insets(0, 10, 0, 0));
        return caja;
    }

    private String sentido(Traspaso t) {
        return almacen != null && t.saleDe(almacen.id()) ? "Sale a" : "Entra de";
    }

    private String otroAlmacen(Traspaso t) {
        return almacen != null && t.saleDe(almacen.id()) ? t.destino() : t.origen();
    }

    private Node construirFicha() {
        lblFicha.getStyleClass().add("title-4");
        lblEstado.getStyleClass().add("text-muted");
        lblEstado.setWrapText(true);
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        btnNuevo.setGraphic(new FontIcon("mdi2p-plus"));
        HBox cabeza = new HBox(8, lblFicha, esp, btnNuevo);
        cabeza.setAlignment(Pos.CENTER_LEFT);

        cmbDestino.setPromptText("Almacén al que entra");
        cmbDestino.setMaxWidth(Double.MAX_VALUE);
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        txtReferencia.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= TraspasosServicio.MAX_REFERENCIA ? c : null));
        txtReferencia.setPromptText("Opcional (vale, orden, nota…)");
        txtObs.setTextFormatter(new TextFormatter<String>(c ->
                c.getControlNewText().length() <= TraspasosServicio.MAX_OBSERVACIONES ? c : null));
        txtObs.setPromptText("Opcional");
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        g.addRow(0, AlmacenPantalla.etiqueta("Destino"), cmbDestino);
        g.addRow(1, AlmacenPantalla.etiqueta("Fecha"), dpFecha);
        g.addRow(2, AlmacenPantalla.etiqueta("Referencia"), txtReferencia);
        g.addRow(3, AlmacenPantalla.etiqueta("Observaciones"), txtObs);
        GridPane.setHgrow(cmbDestino, Priority.ALWAYS);
        GridPane.setHgrow(txtReferencia, Priority.ALWAYS);
        GridPane.setHgrow(txtObs, Priority.ALWAYS);

        insumos.columnaId("Folio", x -> x.idInsumo);
        insumos.columnaTexto("Insumo", x -> x.insumo).setPrefWidth(200);
        insumos.columnaTexto("Categoría", x -> x.categoria).setPrefWidth(110);
        var cant = insumos.columnaEditableDecimalOpcional("Cantidad", x -> x.cantidad, 2);
        cant.validar((x, v) -> {
            if (v == null) {
                return null;
            }
            if (v.doubleValue() <= 0) {
                return "La cantidad debe ser mayor que cero.";
            }
            return x.problema(v.doubleValue());
        });
        cant.editableSi(x -> editable());
        cant.columna().setPrefWidth(105);
        TableColumn<FilaInsumo, String> enOri = insumos.columnaTexto("En origen", x -> AjustesPanel.formato(x.enOrigen));
        enOri.setPrefWidth(90);
        enOri.getStyleClass().add("alinear-derecha");
        TableColumn<FilaInsumo, String> antes = insumos.columnaTexto("Guardada", x -> x.guardada > 0
                ? AjustesPanel.formato(x.guardada) : "nuevo");
        antes.setPrefWidth(90);
        antes.getStyleClass().add("alinear-derecha");
        antes.visibleProperty().bind(esGuardado);
        TableColumn<FilaInsumo, String> enDes = insumos.columnaTexto("En destino", x -> AjustesPanel.formato(x.enDestino));
        enDes.setPrefWidth(90);
        enDes.getStyleClass().add("alinear-derecha");
        enDes.visibleProperty().bind(esGuardado);
        insumos.setMensajeVacio("Agregue los insumos que se traspasan.");
        insumos.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        lblInsumos.getStyleClass().add("text-muted");
        btnAgregar.setGraphic(new FontIcon("mdi2p-package-variant-plus"));
        btnQuitar.setGraphic(new FontIcon("mdi2d-delete-outline"));
        Region esp2 = new Region();
        HBox.setHgrow(esp2, Priority.ALWAYS);
        HBox barraIns = new HBox(8, AlmacenPantalla.etiqueta("Insumos"), lblInsumos, esp2, btnAgregar, btnQuitar);
        barraIns.setAlignment(Pos.CENTER_LEFT);

        btnGuardar.setGraphic(new FontIcon("mdi2c-content-save-outline"));
        btnGuardar.getStyleClass().add("accent");
        btnCancelar.setGraphic(new FontIcon("mdi2c-cancel"));
        btnCancelar.getStyleClass().add("danger");
        btnRegreso.setGraphic(new FontIcon("mdi2s-swap-horizontal"));
        btnImprimir.setGraphic(new FontIcon("mdi2p-printer-outline"));
        btnImprimir.setVisible(p.opciones().anfitrion() != null);
        btnImprimir.managedProperty().bind(btnImprimir.visibleProperty());
        Region esp3 = new Region();
        HBox.setHgrow(esp3, Priority.ALWAYS);
        HBox botones = new HBox(8, btnCancelar, btnRegreso, btnImprimir, esp3, btnGuardar);
        botones.setAlignment(Pos.CENTER_LEFT);

        VBox ficha = new VBox(10, cabeza, lblEstado, g, barraIns, insumos, botones);
        VBox.setVgrow(insumos, Priority.ALWAYS);
        ficha.setPadding(new Insets(0, 0, 0, 10));

        Runnable marcar = () -> {
            if (!llenando) {
                sucio.set(true);
            }
            actualizar();
        };
        txtReferencia.textProperty().addListener((o, a, b) -> marcar.run());
        txtObs.textProperty().addListener((o, a, b) -> marcar.run());
        dpFecha.valueProperty().addListener((o, a, b) -> marcar.run());
        cmbDestino.valueProperty().addListener((o, a, b) -> marcar.run());
        javafx.beans.value.ChangeListener<Number> alCapturar = (o, a, b) -> marcar.run();
        filas.addListener((ListChangeListener<FilaInsumo>) c -> {
            while (c.next()) {
                c.getRemoved().forEach(x -> x.cantidad.removeListener(alCapturar));
                c.getAddedSubList().forEach(x -> x.cantidad.addListener(alCapturar));
            }
            marcar.run();
        });
        insumos.getSelectionModel().getSelectedItems().addListener((ListChangeListener<FilaInsumo>) c -> actualizar());
        p.ocupado.addListener((o, a, b) -> actualizar());

        btnAgregar.setOnAction(e -> agregar());
        btnQuitar.setOnAction(e -> quitar());
        btnNuevo.setOnAction(e -> pedirDescartar(this::nuevo, null));
        btnGuardar.setOnAction(e -> guardar());
        btnCancelar.setOnAction(e -> cancelar());
        btnRegreso.setOnAction(e -> regreso());
        btnImprimir.setOnAction(e -> {
            Traspaso x = enFicha;
            if (x != null) {
                p.enSwing(w -> p.opciones().anfitrion().imprimirTraspaso(w, x.id()));
            }
        });
        nuevo();
        return ficha;
    }

    // =================================================================================== estado

    private boolean editable() {
        return !p.ocupado.get() && almacen != null && (enFicha == null || enFicha.activo());
    }

    /** Almacén del que sale la ficha: el de arriba si es nuevo; el origen guardado si no. */
    private int origenFicha() {
        return enFicha != null ? enFicha.idOrigen() : almacen == null ? 0 : almacen.id();
    }

    private void actualizar() {
        boolean ed = editable();
        boolean ocupado = p.ocupado.get();
        cmbDestino.setDisable(!ed || enFicha != null);
        dpFecha.setDisable(!ed);
        txtReferencia.setEditable(ed);
        txtObs.setEditable(ed);
        btnAgregar.setDisable(!ed);
        btnQuitar.setDisable(!ed || insumos.getSelectionModel().getSelectedItems().isEmpty());
        btnGuardar.setDisable(!ed || !sucio.get() || filas.isEmpty());
        btnGuardar.setText(enFicha == null ? "Guardar traspaso" : "Guardar cambios");
        boolean consulta = ocupado || enFicha == null || !enFicha.activo() || sucio.get();
        btnCancelar.setDisable(consulta);
        btnRegreso.setDisable(consulta);
        btnImprimir.setDisable(ocupado || enFicha == null || sucio.get());
        btnNuevo.setDisable(ocupado || almacen == null);
        int n = 0;
        for (FilaInsumo x : filas) {
            if (x.valor() > 0) {
                n++;
            }
        }
        lblInsumos.setText(filas.isEmpty() ? "" : filas.size() + (filas.size() == 1 ? " insumo" : " insumos")
                + (n < filas.size() ? " · " + (filas.size() - n) + " sin cantidad" : ""));
        insumos.refresh();
    }

    private void llenarDestinos(int incluir) {
        List<FichaAlmacen> l = new ArrayList<>();
        int origen = origenFicha();
        for (FichaAlmacen a : p.almacenesActivos()) {
            if (a.id() != origen) {
                l.add(a);
            }
        }
        cmbDestino.getItems().setAll(l);
        if (incluir > 0 && l.stream().noneMatch(a -> a.id() == incluir) && enFicha != null) {
            cmbDestino.getItems().add(new FichaAlmacen(incluir, enFicha.destino(), "", false, 0));
        }
    }

    private void nuevo() {
        llenando = true;
        enFicha = null;
        esGuardado.set(false);
        lista.getSelectionModel().clearSelection();
        lblFicha.setText("Nuevo traspaso");
        lblEstado.setText(almacen == null ? "Elija el almacén arriba."
                : "Sale de «" + almacen.nombre() + "». Elija el almacén de destino y los insumos.");
        llenarDestinos(0);
        cmbDestino.setValue(cmbDestino.getItems().size() == 1 ? cmbDestino.getItems().get(0) : null);
        dpFecha.setValue(LocalDate.now());
        txtReferencia.setText("");
        txtObs.setText("");
        filas.clear();
        llenando = false;
        sucio.set(false);
        actualizar();
    }

    private void alElegir(Traspaso antes, Traspaso e) {
        if (regresando || e == null) {
            return;
        }
        if (sucio.get() && (enFicha == null || enFicha.id() != e.id())) {
            pedirDescartar(() -> mostrar(e), () -> {
                regresando = true;
                if (antes == null || !lista.seleccionar(x -> x.id() == antes.id())) {
                    lista.getSelectionModel().clearSelection();
                }
                regresando = false;
            });
            return;
        }
        mostrar(e);
    }

    private void pedirDescartar(Runnable seguir, Runnable regresar) {
        if (!sucio.get()) {
            seguir.run();
            return;
        }
        DialogosFX.confirmar(vista, "Cambios sin guardar", "El traspaso en pantalla tiene cambios que no se han "
                + "guardado. ¿Descartarlos?", "Descartar", true, seguir, regresar);
    }

    private record Carga(List<Linea> lineas, Map<Integer, Double> enOrigen, Map<Integer, Double> enDestino) {
    }

    private void mostrar(Traspaso e) {
        p.ejecutar(() -> {
            List<Linea> l = p.traspasos.detalle(e.id());
            List<Integer> ids = new ArrayList<>();
            l.forEach(x -> ids.add(x.idInsumo()));
            return new Carga(l, p.traspasos.existencias(e.idOrigen(), ids), p.traspasos.existencias(e.idDestino(), ids));
        }, k -> {
            llenando = true;
            enFicha = e;
            esGuardado.set(true);
            lblFicha.setText("Traspaso " + e.id());
            String reg = e.registrado() == null ? "" : AjustesPanel.FECHA_HORA.format(e.registrado());
            String ruta = "De «" + e.origen() + "» a «" + e.destino() + "». ";
            lblEstado.setText(ruta + (e.activo()
                    ? "Registrado " + reg + ". Puede corregirlo: lo que suba sale del origen y lo que baje regresa "
                    + "del destino, si todavía está."
                    : "Cancelado el " + (e.fechaCancelado() == null ? "" : AjustesPanel.FECHA.format(e.fechaCancelado()))
                    + ". Solo consulta."));
            llenarDestinos(e.idDestino());
            cmbDestino.getItems().stream().filter(a -> a.id() == e.idDestino()).findFirst().ifPresent(cmbDestino::setValue);
            dpFecha.setValue(e.fecha());
            txtReferencia.setText(e.referencia());
            txtObs.setText(e.observaciones());
            List<FilaInsumo> l = new ArrayList<>();
            for (Linea x : k.lineas()) {
                l.add(new FilaInsumo(x.idInsumo(), x.insumo(), x.categoria(), x.cantidad(),
                        k.enOrigen().getOrDefault(x.idInsumo(), 0.0), k.enDestino().getOrDefault(x.idInsumo(), 0.0)));
            }
            filas.setAll(l);
            llenando = false;
            sucio.set(false);
            actualizar();
        }, "leer el traspaso");
    }

    /**
     * Muestra ese documento del almacén de arriba (doble clic en el kardex de Existencias): amplía el periodo y enciende
     * «Ver cancelad…» si hace falta.
     */
    void irA(int folio, LocalDate fecha, boolean activo) {
        pedirDescartar(() -> {
            folioPendiente = folio;
            if (dpDesde.getValue() != null && fecha.isBefore(dpDesde.getValue())) {
                dpDesde.setValue(fecha);
            }
            if (dpHasta.getValue() != null && fecha.isAfter(dpHasta.getValue())) {
                dpHasta.setValue(fecha);
            }
            if (!activo && !chkCanceladas.isSelected()) {
                chkCanceladas.setSelected(true);
            }
            recargar(folio);
        }, null);
    }

    private void recargar(int seleccionar) {
        FichaAlmacen a = almacen;
        if (a == null) {
            return;
        }
        LocalDate desde = dpDesde.getValue(), hasta = dpHasta.getValue();
        boolean can = chkCanceladas.isSelected();
        p.ejecutar(() -> p.traspasos.listar(p.opciones().idEmpresa(), a.id(), desde, hasta, can), l -> {
            if (almacen == null || almacen.id() != a.id()) {
                return;
            }
            int mantener = seleccionar > 0 ? seleccionar : folioPendiente > 0 ? folioPendiente
                    : enFicha != null ? enFicha.id() : 0;
            regresando = true;
            lista.setDatos(l);
            lista.setMensajeVacio("Sin traspasos en el periodo.");
            regresando = false;
            if (mantener > 0) {
                Traspaso e = l.stream().filter(x -> x.id() == mantener).findFirst().orElse(null);
                if (e != null) {
                    if (mantener == folioPendiente) {
                        folioPendiente = 0;
                    }
                    regresando = true;
                    lista.seleccionar(x -> x.id() == mantener);
                    regresando = false;
                    if (!sucio.get()) {
                        mostrar(e);
                    }
                }
            }
        }, "leer los traspasos");
    }

    // =================================================================================== insumos

    private void agregar() {
        int origen = origenFicha();
        if (origen <= 0) {
            return;
        }
        Set<Integer> ya = new HashSet<>();
        filas.forEach(x -> ya.add(x.idInsumo));
        var op = new OpcionesSelectorInsumos(List.of(), p.opciones().idEmpresa(), origen, true, true, true, true,
                false, ya, "TraspasosAlmacen", p.opciones().idUsuario());
        p.enSwing(w -> {
            var r = SelectorInsumosFX.seleccionar(w, TemaFX.tema(), "Agregar insumos al traspaso", op);
            Platform.runLater(() -> r.ifPresent(this::anadir));
        });
    }

    private void anadir(List<InsumoElegible> elegidos) {
        Set<Integer> ya = new HashSet<>();
        filas.forEach(x -> ya.add(x.idInsumo));
        List<FilaInsumo> nuevas = new ArrayList<>();
        for (InsumoElegible e : elegidos) {
            if (ya.add(e.id())) {
                nuevas.add(new FilaInsumo(e.id(), e.nombre(), e.categoria(), 0, e.existencia(), 0));
            }
        }
        filas.addAll(nuevas);
        if (!nuevas.isEmpty()) {
            insumos.getSelectionModel().clearSelection();
            insumos.getSelectionModel().select(nuevas.get(0));
            insumos.scrollTo(nuevas.get(0));
        }
    }

    private void quitar() {
        List<FilaInsumo> sel = new ArrayList<>(insumos.getSelectionModel().getSelectedItems());
        List<String> usados = new ArrayList<>();
        for (FilaInsumo x : sel) {
            if (x.guardada > x.enDestino + Inventario.TOLERANCIA) {
                usados.add(x.insumo + " (en destino hay " + AjustesPanel.formato(x.enDestino) + ")");
            }
        }
        if (!usados.isEmpty()) {
            DialogosFX.avisar(vista, "No se puede quitar", "Parte ya se usó en el almacén destino: "
                    + String.join(", ", usados) + ". Deje la cantidad que sí está en el destino.");
            return;
        }
        filas.removeAll(sel);
    }

    // =================================================================================== acciones

    private Captura captura() {
        List<Renglon> r = new ArrayList<>();
        for (FilaInsumo x : filas) {
            r.add(new Renglon(x.idInsumo, x.valor()));
        }
        int destino = enFicha != null ? enFicha.idDestino() : cmbDestino.getValue() == null ? 0
                : cmbDestino.getValue().id();
        return new Captura(destino, dpFecha.getValue(), txtReferencia.getText(), txtObs.getText(), r);
    }

    private void guardar() {
        if (!insumos.confirmarEdicion() || almacen == null) {
            return;
        }
        Captura k = captura();
        try {
            TraspasosServicio.validar(k);
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(vista, "Revise el traspaso", e.getMessage());
            return;
        }
        List<String> problemas = new ArrayList<>();
        for (FilaInsumo x : filas) {
            String pr = x.problema(x.valor());
            if (pr != null) {
                problemas.add("• " + x.insumo + ": " + pr);
            }
        }
        if (!problemas.isEmpty()) {
            DialogosFX.avisar(vista, "Revise las cantidades", String.join("\n", problemas));
            return;
        }
        Traspaso e = enFicha;
        int origen = origenFicha();
        if (e == null) {
            p.ejecutar(() -> p.traspasos.guardar(p.opciones().idEmpresa(), origen, k), id -> {
                sucio.set(false);
                DialogosFX.notificar(vista, "Traspaso " + id + " registrado.");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar el traspaso");
        } else {
            int id = e.id();
            p.ejecutar(() -> p.traspasos.modificar(id, k), c -> {
                sucio.set(false);
                if (!c.hubo()) {
                    DialogosFX.notificar(vista, "No había cambios que guardar.");
                    recargar(id);
                    return;
                }
                List<String> partes = new ArrayList<>();
                if (c.agregados() > 0) {
                    partes.add(c.agregados() + (c.agregados() == 1 ? " insumo agregado" : " insumos agregados"));
                }
                if (c.modificados() > 0) {
                    partes.add(c.modificados() + (c.modificados() == 1 ? " cantidad cambiada" : " cantidades cambiadas"));
                }
                if (c.quitados() > 0) {
                    partes.add(c.quitados() + (c.quitados() == 1 ? " insumo quitado" : " insumos quitados"));
                }
                if (c.datos()) {
                    partes.add("datos actualizados");
                }
                DialogosFX.notificar(vista, "Traspaso " + id + ": " + String.join(", ", partes) + ".");
                recargar(id);
                imprimirTrasGuardar(id);
            }, "guardar los cambios");
        }
    }

    private void imprimirTrasGuardar(int id) {
        if (p.opciones().anfitrion() != null) {
            p.enSwing(w -> p.opciones().anfitrion().imprimirTraspaso(w, id));
        }
    }

    private void cancelar() {
        Traspaso e = enFicha;
        if (e == null || !e.activo()) {
            return;
        }
        DialogosFX.confirmar(vista, "Cancelar traspaso " + e.id(), "Se cancela el traspaso de «" + e.origen()
                + "» a «" + e.destino() + "» y la mercancía regresa al origen. El registro se conserva como cancelado.",
                "Cancelar traspaso", true, () -> p.ejecutar(() -> {
                    p.traspasos.cancelar(e.id());
                    return e.id();
                }, id -> {
                    DialogosFX.notificar(vista, "Traspaso " + id + " cancelado.");
                    if (chkCanceladas.isSelected()) {
                        recargar(id);
                    } else {
                        chkCanceladas.setSelected(true);
                    }
                }, "cancelar el traspaso"));
    }

    /** Prepara (sin guardar) el traspaso de regreso: del destino al origen, con lo que todavía hay. */
    private void regreso() {
        Traspaso e = enFicha;
        if (e == null || !e.activo()) {
            return;
        }
        p.ejecutar(() -> {
            Regreso r = p.traspasos.regreso(e.id());
            List<Integer> ids = new ArrayList<>();
            r.renglones().forEach(x -> ids.add(x.idInsumo()));
            return new Object[] {r, p.traspasos.detalle(e.id()), p.traspasos.existencias(r.idOrigen(), ids)};
        }, k -> {
            Regreso r = (Regreso) k[0];
            @SuppressWarnings("unchecked")
            List<Linea> lineas = (List<Linea>) k[1];
            @SuppressWarnings("unchecked")
            Map<Integer, Double> hay = (Map<Integer, Double>) k[2];
            if (p.almacenesActivos().stream().noneMatch(a -> a.id() == r.idDestino())) {
                DialogosFX.avisar(vista, "Origen inactivo", "El almacén «" + e.origen() + "» está inactivo: "
                        + "actívelo para poder regresarle la mercancía.");
                return;
            }
            if (!p.elegirAlmacen(r.idOrigen())) {
                DialogosFX.avisar(vista, "Destino inactivo", "El almacén «" + e.destino() + "» está inactivo.");
                return;
            }
            // el cambio de almacén dejó la ficha en «nuevo»: se llena con la propuesta
            llenando = true;
            lblFicha.setText("Traspaso de regreso");
            lblEstado.setText("Regresa a «" + e.origen() + "» lo que todavía hay en «" + e.destino() + "» del traspaso "
                    + e.id() + ". Revise las cantidades y guarde.");
            cmbDestino.getItems().stream().filter(a -> a.id() == r.idDestino()).findFirst()
                    .ifPresent(cmbDestino::setValue);
            txtReferencia.setText(r.referencia());
            List<FilaInsumo> l = new ArrayList<>();
            for (Renglon x : r.renglones()) {
                Linea li = lineas.stream().filter(y -> y.idInsumo() == x.idInsumo()).findFirst().orElse(null);
                FilaInsumo f = new FilaInsumo(x.idInsumo(), li == null ? "Insumo " + x.idInsumo() : li.insumo(),
                        li == null ? "" : li.categoria(), 0, hay.getOrDefault(x.idInsumo(), 0.0), 0);
                f.cantidad.set(x.cantidad());
                l.add(f);
            }
            filas.setAll(l);
            llenando = false;
            sucio.set(true);
            actualizar();
        }, "preparar el regreso");
    }
}
