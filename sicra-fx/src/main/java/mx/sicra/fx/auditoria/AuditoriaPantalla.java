package mx.sicra.fx.auditoria;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import mx.sicra.core.auditoria.AuditoriaServicio;
import mx.sicra.core.auditoria.AuditoriaServicio.Filtro;
import mx.sicra.core.auditoria.AuditoriaServicio.Movimiento;
import mx.sicra.core.auditoria.AuditoriaServicio.Usuario;
import mx.sicra.core.auditoria.Operacion;
import mx.sicra.core.auditoria.TablaAuditada;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Auditoría de operaciones (núcleo {@link AuditoriaServicio}): quién dio de alta, cambió o borró qué registro y cuándo.
 * Periodo rápido o desde-hasta, tabla, operación y usuario (consultan la base); búsqueda por palabras sobre lo traído;
 * conteo por operación, aviso del tope y PDF de lo que se ve. Solo consulta.
 */
final class AuditoriaPantalla {

    /** Periodos rápidos; PERSONALIZADO = las fechas elegidas a mano. */
    enum Periodo {
        HOY("Hoy", 0), SIETE("7 días", 6), TREINTA("30 días", 29), TODO("Todo", -1);

        final String texto;
        final int diasAtras;

        Periodo(String t, int d) {
            texto = t;
            diasAtras = d;
        }
    }

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final OpcionesAuditoria opciones;
    private final AuditoriaServicio servicio = new AuditoriaServicio();
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();
    /** Mientras se ajustan filtros por código no se consulta en cada cambio. */
    private boolean ajustando;
    /** Para descartar respuestas viejas si se cambian filtros seguido. */
    private int consulta;

    private List<Movimiento> todos = List.of();

    private final ToggleGroup grupoPeriodo = new ToggleGroup();
    private final DatePicker dpDesde = new DatePicker();
    private final DatePicker dpHasta = new DatePicker();
    private final ComboBox<TablaAuditada> cmbTabla = new ComboBox<>();
    private final ComboBox<Operacion> cmbOperacion = new ComboBox<>();
    private final ComboBox<Usuario> cmbUsuario = new ComboBox<>();
    private final TextField txtBuscar = new TextField();
    private final Label lblConteo = new Label();
    private final Label lblAltas = new Label();
    private final Label lblCambios = new Label();
    private final Label lblBajas = new Label();
    private final Label lblTope = new Label();
    private final Label lblDetalle = new Label();
    private final Button btPdf = new Button("Exportar PDF", new FontIcon("mdi2f-file-pdf-box"));

    private final TablaFX<Movimiento> tabla = new TablaFX<>();

    AuditoriaPantalla(OpcionesAuditoria opciones) {
        this.opciones = opciones;
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    void iniciar() {
        ejecutar(servicio::usuarios, us -> {
            ajustando = true;
            List<Usuario> l = new ArrayList<>();
            l.add(null);
            l.addAll(us);
            cmbUsuario.setItems(FXCollections.observableArrayList(l));
            cmbUsuario.setValue(null);
            ajustando = false;
        }, "leer los usuarios");
        elegirPeriodo(Periodo.TREINTA);
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1220, 760);

        FontIcon icono = new FontIcon("mdi2c-clipboard-text-clock-outline");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Auditoría de operaciones");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Quién dio de alta, cambió o borró qué registro y cuándo, en los registros principales de "
                + "cada módulo. Solo consulta: aquí no se cambia nada.");
        sub.getStyleClass().add("text-muted");
        sub.setWrapText(true);
        VBox textos = new VBox(titulo, sub);
        HBox.setHgrow(textos, Priority.ALWAYS);
        Button actualizar = new Button("Actualizar", new FontIcon("mdi2r-refresh"));
        actualizar.setOnAction(e -> consultar());
        actualizar.disableProperty().bind(ocupado);
        HBox cabeza = new HBox(10, icono, textos, trabajando, actualizar);
        cabeza.setAlignment(Pos.CENTER_LEFT);

        for (Label l : List.of(lblAltas, lblCambios, lblBajas, lblTope)) {
            l.getStyleClass().add("pildora-mtto");
            l.setMinWidth(Region.USE_PREF_SIZE);
        }
        lblAltas.getStyleClass().add("verde");
        lblCambios.getStyleClass().add("amarillo");
        lblBajas.getStyleClass().add("rojo");
        lblTope.getStyleClass().add("amarillo");
        lblTope.setText("Se muestran los " + String.format("%,d", AuditoriaServicio.LIMITE)
                + " más recientes: acote el periodo o los filtros para ver el resto");
        lblTope.managedProperty().bind(lblTope.visibleProperty());
        lblTope.setVisible(false);
        HBox resumen = new HBox(8, lblAltas, lblCambios, lblBajas, lblTope);
        resumen.setAlignment(Pos.CENTER_LEFT);

        VBox arriba = new VBox(10, cabeza, filaPeriodo(), filaFiltros(), resumen);
        arriba.setPadding(new Insets(0, 0, 10, 0));
        raiz.setTop(arriba);
        raiz.setCenter(panelTabla());

        lblDetalle.getStyleClass().add("text-muted");
        lblDetalle.setWrapText(true);
        HBox pie = new HBox(lblDetalle);
        pie.setPadding(new Insets(8, 0, 0, 0));
        raiz.setBottom(pie);
        trabajando.ocupadoProperty().bind(ocupado);
    }

    private Node filaPeriodo() {
        HBox fila = new HBox(6, etiqueta("Periodo"));
        for (Periodo p : Periodo.values()) {
            ToggleButton t = new ToggleButton(p.texto);
            t.getStyleClass().add("small");
            t.setUserData(p);
            t.setToggleGroup(grupoPeriodo);
            t.setOnAction(e -> {
                if (t.isSelected()) {
                    elegirPeriodo(p);
                } else {
                    t.setSelected(true);
                }
            });
            fila.getChildren().add(t);
        }
        dpDesde.setPromptText("dd/mm/aaaa");
        dpHasta.setPromptText("dd/mm/aaaa");
        dpDesde.setPrefWidth(140);
        dpHasta.setPrefWidth(140);
        dpDesde.valueProperty().addListener((o, a, b) -> fechasAMano());
        dpHasta.valueProperty().addListener((o, a, b) -> fechasAMano());
        Region sep = new Region();
        sep.setMinWidth(12);
        fila.getChildren().addAll(sep, etiqueta("Desde"), dpDesde, etiqueta("Hasta"), dpHasta);
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    private Node filaFiltros() {
        List<TablaAuditada> tablas = new ArrayList<>();
        tablas.add(null);
        tablas.addAll(TablaAuditada.TODAS);
        cmbTabla.setItems(FXCollections.observableArrayList(tablas));
        cmbTabla.setConverter(convertidor("Todas", TablaAuditada::nombreConModulo));
        cmbTabla.setVisibleRowCount(16);
        List<Operacion> ops = new ArrayList<>();
        ops.add(null);
        ops.addAll(List.of(Operacion.values()));
        cmbOperacion.setItems(FXCollections.observableArrayList(ops));
        cmbOperacion.setConverter(convertidor("Todas", Operacion::nombre));
        cmbUsuario.setConverter(convertidor("Todos", Usuario::nombre));
        cmbUsuario.setVisibleRowCount(14);
        for (ComboBox<?> c : List.of(cmbTabla, cmbOperacion, cmbUsuario)) {
            c.valueProperty().addListener((o, a, b) -> {
                if (!ajustando) {
                    consultar();
                }
            });
        }
        cmbTabla.setPrefWidth(300);
        cmbUsuario.setPrefWidth(220);

        txtBuscar.setPromptText("Buscar: folio, usuario, qué, operación o id del registro");
        txtBuscar.setPrefColumnCount(26);
        lblConteo.getStyleClass().add("text-muted");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> String.format("%,d de %,d movimiento(s)",
                tabla.filasVisibles().get(), todos.size()), tabla.filasVisibles(), tabla.getDatos()));
        btPdf.setOnAction(e -> exportar());
        btPdf.disableProperty().bind(tabla.filasVisibles().isEqualTo(0).or(ocupado));
        btPdf.setVisible(opciones.anfitrion() != null);
        btPdf.managedProperty().bind(btPdf.visibleProperty());
        Button limpiar = new Button("Limpiar filtros");
        limpiar.setOnAction(e -> limpiar());
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox fila = new HBox(8, etiqueta("Qué"), cmbTabla, etiqueta("Operación"), cmbOperacion, etiqueta("Usuario"),
                cmbUsuario, limpiar, hueco);
        fila.setAlignment(Pos.CENTER_LEFT);
        HBox fila2 = new HBox(8, etiqueta("Buscar"), txtBuscar, lblConteo, new Region(), btPdf);
        HBox.setHgrow(fila2.getChildren().get(3), Priority.ALWAYS);
        fila2.setAlignment(Pos.CENTER_LEFT);
        return new VBox(8, fila, fila2);
    }

    private Node panelTabla() {
        tabla.columnaId("Folio", Movimiento::id);
        TableColumn<Movimiento, String> fecha = tabla.columnaTexto("Fecha y hora",
                m -> m.fechaHora() == null ? "" : HORA.format(m.fechaHora()));
        fecha.setComparator((a, b) -> comparar(a, b));
        fecha.setPrefWidth(135);
        fecha.setMaxWidth(150);
        tabla.columnaTexto("Usuario", Movimiento::usuario).setPrefWidth(230);
        TableColumn<Movimiento, String> que = tabla.columnaTexto("Qué", m -> m.tablaAuditada().nombreConModulo());
        que.setPrefWidth(340);
        TableColumn<Movimiento, String> op = tabla.columnaTexto("Operación", Movimiento::operacionNombre);
        pildora(op);
        op.setPrefWidth(95);
        op.setMaxWidth(110);
        TableColumn<Movimiento, String> reg = tabla.columnaTexto("ID del registro", m -> m.idRegistro() == null ? "" : m.idRegistro());
        reg.setStyle("-fx-alignment: CENTER;");
        reg.setPrefWidth(140);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        tabla.filtrarCon(txtBuscar.textProperty(), m -> m.id() + " " + m.usuario() + " " + m.tablaAuditada().nombreConModulo()
                + " " + m.tabla() + " " + m.operacionNombre() + " " + (m.idRegistro() == null ? "" : m.idRegistro()));
        tabla.seleccionado().addListener((o, a, m) -> mostrarDetalle(m));
        tabla.getItems().addListener((javafx.collections.ListChangeListener<Movimiento>) c -> resumir());
        mostrarDetalle(null);
        return tabla;
    }

    // =================================================================================== filtros

    private void elegirPeriodo(Periodo p) {
        ajustando = true;
        LocalDate hoy = LocalDate.now();
        dpDesde.setValue(p.diasAtras < 0 ? null : hoy.minusDays(p.diasAtras));
        dpHasta.setValue(p.diasAtras < 0 ? null : hoy);
        marcarPeriodo(p);
        ajustando = false;
        consultar();
    }

    private void marcarPeriodo(Periodo p) {
        grupoPeriodo.getToggles().forEach(t -> t.setSelected(t.getUserData() == p));
    }

    /** Fechas elegidas a mano: se marca el periodo que coincida (o ninguno) y se consulta. */
    private void fechasAMano() {
        if (ajustando) {
            return;
        }
        LocalDate d = dpDesde.getValue();
        LocalDate h = dpHasta.getValue();
        LocalDate hoy = LocalDate.now();
        Periodo coincide = null;
        for (Periodo p : Periodo.values()) {
            boolean ok = p.diasAtras < 0 ? d == null && h == null
                    : hoy.equals(h) && hoy.minusDays(p.diasAtras).equals(d);
            if (ok) {
                coincide = p;
            }
        }
        marcarPeriodo(coincide);
        consultar();
    }

    private void limpiar() {
        ajustando = true;
        cmbTabla.setValue(null);
        cmbOperacion.setValue(null);
        cmbUsuario.setValue(null);
        txtBuscar.clear();
        ajustando = false;
        elegirPeriodo(Periodo.TREINTA);
    }

    private Filtro filtro() {
        Usuario u = cmbUsuario.getValue();
        TablaAuditada t = cmbTabla.getValue();
        return new Filtro(dpDesde.getValue(), dpHasta.getValue(), t == null ? null : t.clave(), cmbOperacion.getValue(),
                u == null ? null : u.id());
    }

    /** «30 días (24/11/2026 a 24/12/2026) · Lotes · Cambio · usuario X · búsqueda "…"». */
    private String descripcionFiltros() {
        List<String> l = new ArrayList<>();
        LocalDate d = dpDesde.getValue();
        LocalDate h = dpHasta.getValue();
        if (d == null && h == null) {
            l.add("Todo el periodo");
        } else {
            l.add((d == null ? "desde el inicio" : "del " + DIA.format(d)) + (h == null ? " a la fecha" : " al " + DIA.format(h)));
        }
        if (cmbTabla.getValue() != null) {
            l.add(cmbTabla.getValue().nombreConModulo());
        }
        if (cmbOperacion.getValue() != null) {
            l.add(cmbOperacion.getValue().nombre());
        }
        if (cmbUsuario.getValue() != null) {
            l.add("usuario " + cmbUsuario.getValue().nombre());
        }
        if (!txtBuscar.getText().isBlank()) {
            l.add("búsqueda «" + txtBuscar.getText().trim() + "»");
        }
        return String.join(" · ", l);
    }

    // =================================================================================== datos

    private void consultar() {
        LocalDate d = dpDesde.getValue();
        LocalDate h = dpHasta.getValue();
        if (d != null && h != null && d.isAfter(h)) {
            todos = List.of();
            tabla.setMensajeVacio("La fecha «Desde» es posterior a «Hasta».");
            tabla.setDatos(todos);
            lblTope.setVisible(false);
            return;
        }
        Filtro f = filtro();
        int esta = ++consulta;
        ejecutar(() -> servicio.consultar(f), l -> {
            if (esta == consulta) {
                cargar(l);
            }
        }, "consultar la bitácora");
    }

    private void cargar(List<Movimiento> l) {
        Movimiento antes = tabla.seleccionado().get();
        todos = List.copyOf(l);
        lblTope.setVisible(AuditoriaServicio.llegoAlLimite(todos));
        tabla.setMensajeVacio("Sin movimientos con estos filtros.");
        tabla.setDatos(todos);
        if (antes != null) {
            tabla.seleccionar(m -> m.id() == antes.id());
        }
        resumir();
    }

    /** Altas, cambios y bajas de lo que se ve. */
    private void resumir() {
        int a = 0;
        int c = 0;
        int b = 0;
        for (Movimiento m : tabla.getItems()) {
            Operacion o = m.tipo();
            if (o == Operacion.ALTA) {
                a++;
            } else if (o == Operacion.CAMBIO) {
                c++;
            } else if (o == Operacion.BAJA) {
                b++;
            }
        }
        lblAltas.setText(String.format("%,d %s", a, a == 1 ? "alta" : "altas"));
        lblCambios.setText(String.format("%,d %s", c, c == 1 ? "cambio" : "cambios"));
        lblBajas.setText(String.format("%,d %s", b, b == 1 ? "baja" : "bajas"));
    }

    private void mostrarDetalle(Movimiento m) {
        if (m == null) {
            lblDetalle.setText("Cada renglón es una operación guardada. «ID del registro» es el folio del registro "
                    + "afectado en su módulo (la actividad, la aplicación, el lote…).");
            return;
        }
        TablaAuditada t = m.tablaAuditada();
        lblDetalle.setText("Folio " + m.id() + ": " + m.usuario() + " — " + m.operacionNombre().toLowerCase() + " en «"
                + t.nombre() + "»" + (t.modulo().isBlank() ? "" : " (módulo " + t.modulo() + ")") + ", registro "
                + (m.idRegistro() == null ? "sin id" : m.idRegistro()) + ", el "
                + (m.fechaHora() == null ? "—" : HORA.format(m.fechaHora())) + ". Tabla en la base: " + m.tabla() + ".");
    }

    private void exportar() {
        OpcionesAuditoria.Anfitrion an = opciones.anfitrion();
        if (an == null || tabla.getItems().isEmpty()) {
            return;
        }
        List<Movimiento> visibles = List.copyOf(tabla.getItems());
        String filtros = descripcionFiltros();
        java.awt.Window w = VentanaFX.de(raiz).orElse(null);
        javax.swing.SwingUtilities.invokeLater(() -> an.exportarPdf(w, visibles, filtros));
    }

    // =================================================================================== utilidades

    private static int comparar(String a, String b) {
        LocalDateTime x = leer(a);
        LocalDateTime y = leer(b);
        if (x == null || y == null) {
            return x == null ? (y == null ? 0 : -1) : 1;
        }
        return x.compareTo(y);
    }

    private static LocalDateTime leer(String s) {
        try {
            return s == null || s.isBlank() ? null : LocalDateTime.parse(s, HORA);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static <T> StringConverter<T> convertidor(String nulo, java.util.function.Function<T, String> texto) {
        return new StringConverter<>() {
            @Override
            public String toString(T t) {
                return t == null ? nulo : texto.apply(t);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        };
    }

    private static void pildora(TableColumn<Movimiento, String> col) {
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
                Movimiento m = vacio || getTableRow() == null ? null : getTableRow().getItem();
                if (vacio || m == null) {
                    setGraphic(null);
                    setTooltip(null);
                    return;
                }
                lbl.getStyleClass().removeAll("verde", "amarillo", "rojo", "sin-datos");
                Operacion o = m.tipo();
                lbl.getStyleClass().add(o == null ? "sin-datos" : switch (o) {
                    case ALTA -> "verde";
                    case CAMBIO -> "amarillo";
                    case BAJA -> "rojo";
                });
                lbl.setText(m.operacionNombre());
                setGraphic(lbl);
                setTooltip(new Tooltip(m.operacion()));
            }
        });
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
