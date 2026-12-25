package mx.sicra.fx.salud;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import mx.sicra.core.salud.Hallazgo;
import mx.sicra.core.salud.Hallazgo.Destino;
import mx.sicra.core.salud.Hallazgo.Severidad;
import mx.sicra.core.salud.SaludDatosServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Salud de datos: los datos incompletos o contradictorios de la empresa (núcleo {@link SaludDatosServicio}), con
 * resumen por gravedad, filtro por gravedad / área (fichas con su conteo) / palabras, detalle, «Ir a corregir» (doble
 * clic o Enter) y «Copiar» de la lista a la vista para mandarla a quien captura. Solo lee.
 */
final class SaludPantalla {

    /** Qué gravedades se muestran (como la versión Swing: de inicio, críticos y avisos). */
    enum FiltroGravedad {
        CRITICOS_Y_AVISOS("Críticos y avisos"), SOLO_CRITICOS("Solo críticos"), TODOS("Todos (incluye informativos)");

        final String texto;

        FiltroGravedad(String t) {
            texto = t;
        }

        boolean deja(Hallazgo h) {
            return switch (this) {
                case SOLO_CRITICOS -> h.severidad() == Severidad.CRITICO;
                case CRITICOS_Y_AVISOS -> h.severidad() != Severidad.INFO;
                case TODOS -> true;
            };
        }
    }

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String TODAS = "";

    private final OpcionesSalud opciones;
    private final SaludDatosServicio servicio = new SaludDatosServicio();
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();

    private List<Hallazgo> todos = List.of();
    private LocalDateTime revisado;

    private final TablaFX<Hallazgo> tabla = new TablaFX<>();
    private final ComboBox<FiltroGravedad> cmbGravedad = new ComboBox<>(
            FXCollections.observableArrayList(FiltroGravedad.values()));
    private final ObjectProperty<String> area = new SimpleObjectProperty<>(TODAS);
    private final FlowPane fichasArea = new FlowPane(6, 6);
    private final ToggleGroup grupoArea = new ToggleGroup();
    private final TextField txtBuscar = new TextField();
    private final Label lblConteo = new Label();
    private final Label lblCriticos = new Label();
    private final Label lblAvisos = new Label();
    private final Label lblInfo = new Label();
    private final Label lblRevisado = new Label();

    private final Label lblRegistro = new Label();
    private final Label lblUbicacion = new Label();
    private final Label lblDescripcion = new Label();
    private final Label lblDestino = new Label();
    private final Button btIr = new Button("Ir a corregir", new FontIcon("mdi2p-pencil-outline"));

    SaludPantalla(OpcionesSalud opciones) {
        this.opciones = opciones;
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    void iniciar() {
        revisar();
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1280, 800);

        FontIcon icono = new FontIcon("mdi2s-stethoscope");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Salud de datos");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Datos incompletos o contradictorios que pueden alterar el pronóstico, los cálculos de "
                + "nutrición, los reportes o la IA. Solo se revisa: nada se cambia aquí.");
        sub.getStyleClass().add("text-muted");
        sub.setWrapText(true);
        VBox textos = new VBox(titulo, sub);
        HBox.setHgrow(textos, Priority.ALWAYS);
        Button revisar = new Button("Volver a revisar", new FontIcon("mdi2r-refresh"));
        revisar.setOnAction(e -> revisar());
        revisar.disableProperty().bind(ocupado);
        HBox cabeza = new HBox(10, icono, textos, trabajando, revisar);
        cabeza.setAlignment(Pos.CENTER_LEFT);

        for (Label l : List.of(lblCriticos, lblAvisos, lblInfo)) {
            l.getStyleClass().add("pildora-mtto");
            l.setMinWidth(Region.USE_PREF_SIZE);
        }
        lblCriticos.getStyleClass().add("rojo");
        lblAvisos.getStyleClass().add("amarillo");
        lblInfo.getStyleClass().add("sin-datos");
        lblRevisado.getStyleClass().add("text-muted");
        HBox resumen = new HBox(8, lblCriticos, lblAvisos, lblInfo, lblRevisado);
        resumen.setAlignment(Pos.CENTER_LEFT);

        VBox arriba = new VBox(10, cabeza, resumen, fichasArea, barraFiltros());
        arriba.setPadding(new Insets(0, 0, 10, 0));
        raiz.setTop(arriba);

        SplitPane split = new SplitPane(panelTabla(), panelDetalle());
        split.setOrientation(Orientation.VERTICAL);
        split.setDividerPositions(0.74);
        raiz.setCenter(split);
        trabajando.ocupadoProperty().bind(ocupado);
    }

    private Node barraFiltros() {
        cmbGravedad.setConverter(new StringConverter<>() {
            @Override
            public String toString(FiltroGravedad f) {
                return f == null ? "" : f.texto;
            }

            @Override
            public FiltroGravedad fromString(String s) {
                return null;
            }
        });
        cmbGravedad.setValue(FiltroGravedad.CRITICOS_Y_AVISOS);
        cmbGravedad.valueProperty().addListener((o, a, b) -> armarFichasArea());
        txtBuscar.setPromptText("Buscar: palabras, en cualquier orden (ID, registro, descripción, regla)");
        txtBuscar.setPrefColumnCount(34);
        lblConteo.getStyleClass().add("text-muted");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> tabla.filasVisibles().get() + " de "
                + todos.size() + " hallazgo(s)", tabla.filasVisibles(), tabla.getDatos()));
        Button copiar = new Button("Copiar lista", new FontIcon("mdi2c-content-copy"));
        copiar.setOnAction(e -> copiar());
        copiar.disableProperty().bind(tabla.filasVisibles().isEqualTo(0));
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox barra = new HBox(8, etiqueta("Mostrar"), cmbGravedad, etiqueta("Buscar"), txtBuscar, lblConteo, hueco,
                copiar);
        barra.setAlignment(Pos.CENTER_LEFT);
        return barra;
    }

    private Node panelTabla() {
        TableColumn<Hallazgo, String> grav = tabla.columnaTexto("Gravedad", h -> h.severidad().etiqueta());
        // Id / folio del REGISTRO a corregir (el hallazgo no tiene id propio: se calcula en cada revisión).
        TableColumn<Hallazgo, Number> id = tabla.columnaId("ID", Hallazgo::idRegistro);
        id.setGraphic(null);
        javafx.scene.control.Label encId = new javafx.scene.control.Label("ID");
        encId.setTooltip(new javafx.scene.control.Tooltip("Id (folio) del registro a corregir: la actividad, la melga, "
                + "el lote, el insumo, la aplicación, el gasto o la estación."));
        id.setText(null);
        id.setGraphic(encId);
        pildora(grav);
        grav.setPrefWidth(95);
        grav.setMaxWidth(110);
        tabla.columnaTexto("Área", Hallazgo::area).setPrefWidth(170);
        TableColumn<Hallazgo, String> regla = tabla.columnaTexto("Regla", Hallazgo::regla);
        regla.setPrefWidth(60);
        regla.setMaxWidth(70);
        regla.setStyle("-fx-alignment: CENTER;");
        tabla.columnaTexto("Registro", Hallazgo::registro).setPrefWidth(300);
        tabla.columnaTexto("Descripción", Hallazgo::descripcion).setPrefWidth(620);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabla.filtrarCon(txtBuscar.textProperty(), h -> (h.idRegistro() > 0 ? h.idRegistro() + " " : "") + h.regla() + " " + h.area() + " " + h.registro() + " "
                + h.descripcion() + " " + h.severidad().etiqueta());
        tabla.filtrarTambien(Bindings.createObjectBinding(() -> {
            FiltroGravedad g = cmbGravedad.getValue() == null ? FiltroGravedad.TODOS : cmbGravedad.getValue();
            String a = area.get();
            return (Predicate<Hallazgo>) h -> g.deja(h) && (TODAS.equals(a) || Objects.equals(a, h.area()));
        }, cmbGravedad.valueProperty(), area));
        tabla.seleccionado().addListener((o, a, h) -> mostrarDetalle(h));
        tabla.setAlActivar(this::irA);
        return tabla;
    }

    private Node panelDetalle() {
        lblRegistro.getStyleClass().add("title-4");
        lblRegistro.setWrapText(true);
        lblUbicacion.getStyleClass().add("text-muted");
        lblDescripcion.setWrapText(true);
        lblDestino.getStyleClass().add("text-muted");
        btIr.getStyleClass().add("accent");
        btIr.setOnAction(e -> irA(tabla.seleccionado().get()));
        HBox acciones = new HBox(10, btIr, lblDestino);
        acciones.setAlignment(Pos.CENTER_LEFT);
        VBox caja = new VBox(6, lblRegistro, lblUbicacion, lblDescripcion, acciones);
        caja.setPadding(new Insets(10, 12, 10, 12));
        ScrollPane sp = new ScrollPane(caja);
        sp.setFitToWidth(true);
        mostrarDetalle(null);
        return sp;
    }

    // =================================================================================== datos

    private void revisar() {
        ejecutar(() -> servicio.revisar(opciones.idEmpresa()), this::cargar, "revisar los datos");
    }

    private void cargar(List<Hallazgo> lista) {
        Hallazgo antes = tabla.seleccionado().get();
        todos = List.copyOf(lista);
        revisado = LocalDateTime.now();
        SaludDatosServicio.Resumen r = SaludDatosServicio.resumen(todos);
        lblCriticos.setText(r.criticos() + (r.criticos() == 1 ? " crítico" : " críticos"));
        lblAvisos.setText(r.avisos() + (r.avisos() == 1 ? " aviso" : " avisos"));
        lblInfo.setText(r.info() + (r.info() == 1 ? " informativo" : " informativos"));
        lblRevisado.setText("Revisado el " + HORA.format(revisado));
        tabla.setMensajeVacio(todos.isEmpty() ? "Sin hallazgos: los datos de la empresa están en orden."
                : "Sin hallazgos con este filtro.");
        tabla.setDatos(todos);
        armarFichasArea();
        if (antes == null || !tabla.seleccionar(h -> mismo(h, antes))) {
            mostrarDetalle(tabla.seleccionado().get());
        }
    }

    /** Fichas por área con su conteo, según la gravedad elegida; conserva el área elegida si sigue habiendo. */
    private void armarFichasArea() {
        FiltroGravedad g = cmbGravedad.getValue() == null ? FiltroGravedad.TODOS : cmbGravedad.getValue();
        List<Hallazgo> visibles = new ArrayList<>();
        for (Hallazgo h : todos) {
            if (g.deja(h)) {
                visibles.add(h);
            }
        }
        Map<String, Integer> porArea = SaludDatosServicio.resumen(visibles).porArea();
        String elegida = porArea.containsKey(area.get()) ? area.get() : TODAS;
        fichasArea.getChildren().clear();
        grupoArea.getToggles().clear();
        fichasArea.getChildren().add(ficha("Todas las áreas", visibles.size(), TODAS, elegida));
        porArea.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(e -> fichasArea.getChildren().add(ficha(e.getKey(), e.getValue(), e.getKey(), elegida)));
        area.set(elegida);
    }

    private ToggleButton ficha(String texto, int n, String clave, String elegida) {
        ToggleButton t = new ToggleButton(texto + "  " + n);
        t.getStyleClass().add("small");
        t.setToggleGroup(grupoArea);
        t.setSelected(Objects.equals(clave, elegida));
        t.setOnAction(e -> {
            if (!t.isSelected()) {
                t.setSelected(true);    // una ficha siempre elegida (como un botón de opción)
            }
            area.set(clave);
        });
        return t;
    }

    private void mostrarDetalle(Hallazgo h) {
        if (h == null) {
            lblRegistro.setText(todos.isEmpty() ? "" : "Elija un hallazgo de la lista");
            lblUbicacion.setText("");
            lblDescripcion.setText("");
            lblDestino.setText("");
            btIr.setDisable(true);
            return;
        }
        lblRegistro.setText(h.registro());
        lblUbicacion.setText(h.severidad().etiqueta() + " · " + h.area() + " · regla " + h.regla()
                + (h.idRegistro() > 0 ? " · " + h.tipoRegistro() + " ID " + h.idRegistro() : ""));
        lblDescripcion.setText(h.descripcion());
        boolean puede = h.corregible() && opciones.anfitrion() != null;
        btIr.setDisable(!puede);
        lblDestino.setText(h.corregible() ? destino(h.destino()) : "Se corrige fuera de esta pantalla (ver la descripción).");
    }

    private void irA(Hallazgo h) {
        if (h == null || !h.corregible() || opciones.anfitrion() == null) {
            return;
        }
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(
                () -> opciones.anfitrion().irACorregir(v, h)));
    }

    private void copiar() {
        List<Hallazgo> vis = new ArrayList<>(tabla.getItems());
        StringBuilder sb = new StringBuilder("Salud de datos");
        if (opciones.empresa() != null && !opciones.empresa().isBlank()) {
            sb.append(" — ").append(opciones.empresa());
        }
        if (revisado != null) {
            sb.append(" (").append(HORA.format(revisado)).append(')');
        }
        sb.append('\n').append(vis.size()).append(" hallazgo(s) · ").append(cmbGravedad.getValue().texto);
        if (!TODAS.equals(area.get())) {
            sb.append(" · ").append(area.get());
        }
        if (txtBuscar.getText() != null && !txtBuscar.getText().isBlank()) {
            sb.append(" · búsqueda «").append(txtBuscar.getText().trim()).append('»');
        }
        sb.append("\n\n");
        for (Hallazgo h : vis) {
            sb.append('[').append(h.severidad().etiqueta()).append("] ").append(h.area()).append(" (")
                    .append(h.regla()).append(") — ").append(h.registro())
                    .append(h.idRegistro() > 0 ? " · " + h.tipoRegistro() + " ID " + h.idRegistro() : "").append('\n')
                    .append("    ").append(h.descripcion()).append("\n\n");
        }
        ClipboardContent c = new ClipboardContent();
        c.putString(sb.toString().stripTrailing() + "\n");
        Clipboard.getSystemClipboard().setContent(c);
        DialogosFX.notificar(raiz, vis.size() == 1 ? "1 hallazgo copiado al portapapeles."
                : vis.size() + " hallazgos copiados al portapapeles.");
    }

    // =================================================================================== apoyo

    static String destino(Destino d) {
        return switch (d) {
            case LOTE -> "Abre Lotes en este lote.";
            case MELGA -> "Abre Lotes en esta melga.";
            case ESTACION -> "Abre Estaciones Climáticas en esta estación.";
            case INSUMO -> "Abre Insumos en este insumo.";
            case PRECIO -> "Abre Precios de Insumos en este insumo.";
            case APLICACION -> "Abre Programas Nutricionales en esta aplicación.";
            case ACTIVIDAD -> "Abre Eventos en esta actividad de la melga.";
            case GASTO -> "Abre Gastos Distribuibles en este gasto.";
            case NINGUNO -> "";
        };
    }

    private static boolean mismo(Hallazgo a, Hallazgo b) {
        return a.regla().equals(b.regla()) && Objects.equals(a.registro(), b.registro())
                && Objects.equals(a.descripcion(), b.descripcion());
    }

    private static String clase(Severidad s) {
        return switch (s) {
            case CRITICO -> "rojo";
            case AVISO -> "amarillo";
            case INFO -> "sin-datos";
        };
    }

    private static void pildora(TableColumn<Hallazgo, String> col) {
        col.setCellFactory(c -> new TableCell<>() {
            private final Label lbl = new Label();

            {
                lbl.getStyleClass().add("pildora-mtto");
                setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(String s, boolean vacio) {
                super.updateItem(s, vacio);
                Hallazgo h = vacio || getTableRow() == null ? null : getTableRow().getItem();
                if (vacio || h == null) {
                    setGraphic(null);
                    return;
                }
                lbl.getStyleClass().removeAll("rojo", "amarillo", "sin-datos");
                lbl.getStyleClass().add(clase(h.severidad()));
                lbl.setText(h.severidad().etiqueta());
                setGraphic(lbl);
            }
        });
        col.setStyle("-fx-alignment: CENTER;");
    }

    private static Label etiqueta(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        trabajando.setMensaje(IndicadorTrabajoFX.gerundio(accion) + "…");
        pendientes++;
        ocupado.set(true);
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(--pendientes > 0);
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(--pendientes > 0);
            DialogosFX.fallo(raiz, accion, error);
        });
    }
}
