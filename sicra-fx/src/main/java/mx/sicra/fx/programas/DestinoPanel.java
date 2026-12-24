package mx.sicra.fx.programas;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.programas.AreaAplicacion;
import mx.sicra.core.programas.DestinoAplicacion;
import mx.sicra.core.programas.LotePrograma;
import mx.sicra.core.programas.MelgaDestino;
import mx.sicra.core.programas.ProgramaListado;
import mx.sicra.core.programas.ProgramasServicio;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Melgas destino» (F4, como la de ProgNutUI): el lote del programa, sus aplicaciones con el área de cada una
 * y, para la elegida, «Todo el lote» o «Algunas melgas» con las melgas del lote para marcar. Con «Todo el lote» las
 * melgas marcadas antes se conservan como memoria (no se borran), igual que ProgNutUI.
 */
final class DestinoPanel {

    private static final DateTimeFormatter DMA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DecimalFormat F2 = new DecimalFormat("#,##0.00",
            DecimalFormatSymbols.getInstance(Locale.of("es", "MX")));
    private static final DecimalFormat F0 = new DecimalFormat("#,##0",
            DecimalFormatSymbols.getInstance(Locale.of("es", "MX")));

    /** Una melga del lote con su casilla. */
    static final class Fila {
        final MelgaDestino melga;
        final BooleanProperty marcada = new SimpleBooleanProperty();
        /** Lo marcado mientras se eligió «Todo el lote» (se restaura al volver a «Algunas melgas»). */
        boolean recordada;

        Fila(MelgaDestino m) {
            melga = m;
        }
    }

    /** Lo elegido, para saber si hay cambios. */
    private record Estado(DestinoAplicacion modo, Set<Integer> melgas) {
    }

    private final ProgramasServicio servicio;

    private final Label lblLote = new Label();
    private final TextField txtBuscar = new TextField();
    private final TablaFX<AreaAplicacion> lista = new TablaFX<>();
    private final Label lblAplicacion = new Label();
    private final RadioButton rbTodo = new RadioButton("Aplicar a todo el lote");
    private final RadioButton rbAlgunas = new RadioButton("Aplicar solo a las melgas marcadas");
    private final ToggleGroup grupo = new ToggleGroup();
    private final TablaFX<Fila> melgas = new TablaFX<>();
    private final Button btnTodas = new Button("Marcar todas", new FontIcon("mdi2c-checkbox-multiple-marked-outline"));
    private final Button btnNinguna = new Button("Desmarcar", new FontIcon("mdi2c-checkbox-multiple-blank-outline"));
    private final Label lblResumen = new Label();
    private final BarraAccionesFX barra = new BarraAccionesFX();
    private final BorderPane vista = new BorderPane();
    private final SplitPane split = new SplitPane();

    private final ObjectProperty<ProgramaListado> programa = new SimpleObjectProperty<>();
    private final ObjectProperty<LotePrograma> lote = new SimpleObjectProperty<>();
    private final ObjectProperty<AreaAplicacion> actual = new SimpleObjectProperty<>();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private Estado cargado;
    private boolean cargando;
    private boolean regresando;
    private int pedido;

    DestinoPanel(ProgramasServicio servicio) {
        this.servicio = servicio;
        construir();
    }

    Node vista() {
        return vista;
    }

    ReadOnlyBooleanProperty sucioProperty() {
        return sucio;
    }

    /**
     * Muestra el programa (o lo vuelve a leer: pudieron cambiar sus aplicaciones en la otra pestaña) y deja elegida
     * {@code idPreferida} si está en la lista. Con cambios sin guardar del mismo programa no se toca nada.
     */
    void mostrar(ProgramaListado p, int idPreferida) {
        ProgramaListado antes = programa.get();
        boolean mismo = antes != null && p != null && antes.id() == p.id();
        if (mismo && sucio.get()) {
            return;
        }
        programa.set(p);
        sucio.set(false);
        int elegir = idPreferida > 0 ? idPreferida : mismo && actual.get() != null ? actual.get().idAplicacion() : -1;
        limpiarEditor();
        if (p == null) {
            pedido++;
            lote.set(null);
            lista.setDatos(List.of());
            return;
        }
        int miPedido = ++pedido;
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.loteDelPrograma(p.id()).orElse(null),
            servicio.areasDelPrograma(p.id())}, r -> {
            if (miPedido != pedido) {
                return;
            }
            ocupado.set(false);
            lote.set((LotePrograma) r[0]);
            @SuppressWarnings("unchecked")
            List<AreaAplicacion> areas = (List<AreaAplicacion>) r[1];
            regresando = true;
            lista.setDatos(areas);
            regresando = false;
            if (elegir > 0 && lista.seleccionar(a -> a.idAplicacion() == elegir)) {
                return;   // el listener de selección carga sus melgas
            }
            lista.getSelectionModel().clearSelection();
        }, error -> {
            if (miPedido == pedido) {
                ocupado.set(false);
                lista.setMensajeVacio("No se pudieron cargar las aplicaciones");
                DialogosFX.fallo(lista, "cargar las áreas de aplicación", error);
            }
        });
    }

    /** Olvida lo capturado (al descartar cambios desde la ventana). */
    void descartar() {
        ProgramaListado p = programa.get();
        sucio.set(false);
        programa.set(null);
        mostrar(p, actual.get() == null ? -1 : actual.get().idAplicacion());
    }

    // ------------------------------------------------------------------ construir

    private void construir() {
        lblLote.getStyleClass().add("title-4");
        lblLote.textProperty().bind(Bindings.createStringBinding(() -> {
            ProgramaListado p = programa.get();
            LotePrograma l = lote.get();
            if (p == null) {
                return "";
            }
            return l == null ? "Lote: — (el programa aún no está asignado a un lote; no hay melgas que asignar)"
                    : "Lote: " + l.nombre() + (l.ciclo().isBlank() ? "" : "  ·  Ciclo " + l.ciclo());
        }, programa, lote));

        // Lista de aplicaciones con su área
        var fecha = lista.columnaTexto("Fecha", a -> a.fecha() == null ? "" : a.fecha().toString());
        fecha.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String iso, boolean vacia) {
                super.updateItem(iso, vacia);
                setText(vacia || iso == null || iso.isEmpty() ? null : DMA.format(LocalDate.parse(iso)));
            }
        });
        fecha.setPrefWidth(90);
        lista.columnaId("ID", AreaAplicacion::idAplicacion);
        lista.columnaTexto("Descripción", AreaAplicacion::descripcion).setPrefWidth(200);
        var area = lista.columnaTexto("Área", AreaAplicacion::texto);
        area.setPrefWidth(110);
        area.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String t, boolean vacia) {
                super.updateItem(t, vacia);
                setText(vacia ? null : t);
                getStyleClass().remove("area-sin-definir");
                if (!vacia && "Sin definir".equals(t)) {
                    getStyleClass().add("area-sin-definir");
                }
            }
        });
        lista.filtrarCon(txtBuscar.textProperty(), a -> a.descripcion() + " " + a.texto() + " "
                + (a.fecha() == null ? "" : DMA.format(a.fecha())));
        lista.setMensajeVacio("El programa no tiene aplicaciones");
        lista.seleccionado().addListener((o, a, b) -> alCambiarSeleccion(a, b));
        txtBuscar.setPromptText("Buscar aplicación…");
        HBox.setHgrow(txtBuscar, Priority.ALWAYS);
        Label conteo = new Label();
        conteo.getStyleClass().add("text-muted");
        conteo.setMinWidth(Region.USE_PREF_SIZE);
        conteo.textProperty().bind(Bindings.createStringBinding(() -> {
            long sin = lista.getDatos().stream().filter(a -> !a.definida()).count();
            return sin == 0 ? "" : sin + " sin definir";
        }, lista.getDatos()));
        HBox buscar = new HBox(8, txtBuscar, conteo);
        buscar.setAlignment(Pos.CENTER_LEFT);
        VBox izquierda = new VBox(8, buscar, lista);
        VBox.setVgrow(lista, Priority.ALWAYS);
        izquierda.setPadding(new Insets(10, 8, 0, 0));
        izquierda.setMinWidth(260);

        // Editor del área
        rbTodo.setToggleGroup(grupo);
        rbAlgunas.setToggleGroup(grupo);
        grupo.selectedToggleProperty().addListener((o, a, b) -> alCambiarModo(a, b));
        HBox opciones = new HBox(18, rbTodo, rbAlgunas);
        opciones.setAlignment(Pos.CENTER_LEFT);
        lblAplicacion.getStyleClass().add("title-4");
        lblAplicacion.setWrapText(true);

        melgas.columnaCasilla("", f -> f.marcada)
                .editableSi(f -> rbAlgunas.isSelected())
                .alCambiar(f -> revisar())
                .columna().setPrefWidth(40);
        melgas.columnaTexto("Melga", f -> f.melga.identificacion()).setPrefWidth(140);
        melgas.columnaDecimal("Superficie (ha)", f -> f.melga.superficie(), 2).setPrefWidth(120);
        melgas.columnaEntero("Plantas", f -> f.melga.plantas()).setPrefWidth(110);
        melgas.setMensajeVacio("Elija una aplicación de la lista");
        btnTodas.setOnAction(e -> marcarTodas(true));
        btnNinguna.setOnAction(e -> marcarTodas(false));
        var sinAlgunas = rbAlgunas.selectedProperty().not().or(ocupado);
        btnTodas.disableProperty().bind(sinAlgunas);
        btnNinguna.disableProperty().bind(sinAlgunas);
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        lblResumen.getStyleClass().add("text-muted");
        HBox pie = new HBox(8, btnTodas, btnNinguna, hueco, lblResumen);
        pie.setAlignment(Pos.CENTER_LEFT);
        VBox derecha = new VBox(10, lblAplicacion, opciones, melgas, pie);
        VBox.setVgrow(melgas, Priority.ALWAYS);
        derecha.setPadding(new Insets(10, 0, 0, 8));
        var sinEditor = actual.isNull().or(lote.isNull()).or(ocupado);
        rbTodo.disableProperty().bind(sinEditor);
        rbAlgunas.disableProperty().bind(sinEditor);

        split.getItems().addAll(izquierda, derecha);
        SplitPane.setResizableWithParent(izquierda, false);
        DivisorFX.recordar(split, "programas-destino", 0.40);

        VBox arriba = new VBox(lblLote);
        arriba.setPadding(new Insets(8, 0, 0, 0));
        vista.setTop(arriba);
        vista.setCenter(split);

        BarraAccionesFX.ocultar(barra.getNuevo());
        BarraAccionesFX.ocultar(barra.getBorrar());
        barra.getGuardar().setText("Guardar área");
        barra.guardarHabilitadoProperty().bind(sucio.and(grupo.selectedToggleProperty().isNotNull())
                .and(ocupado.not()));
        barra.setOnGuardar(this::guardar);
        Button descartar = new Button("Descartar cambios", new FontIcon("mdi2u-undo"));
        descartar.setOnAction(e -> cargarMelgas(actual.get()));
        descartar.disableProperty().bind(sucio.not().or(ocupado));
        Label ayuda = new Label("Si el área cambia (p. ej. se siembra una melga nueva), corríjala aquí.");
        ayuda.getStyleClass().add("text-muted");
        Region hueco2 = new Region();
        HBox.setHgrow(hueco2, Priority.ALWAYS);
        HBox barraInf = new HBox(8, ayuda, hueco2, descartar, barra);
        barraInf.setAlignment(Pos.CENTER_LEFT);
        barraInf.setPadding(new Insets(10, 0, 0, 0));
        vista.setBottom(barraInf);
        split.disableProperty().bind(programa.isNull());
    }

    // ------------------------------------------------------------------ comportamiento

    private void alCambiarSeleccion(AreaAplicacion antes, AreaAplicacion a) {
        if (regresando) {
            return;
        }
        if (sucio.get() && antes != null && (a == null || a.idAplicacion() != antes.idAplicacion())) {
            DialogosFX.confirmar(lista, "Cambios sin guardar", "El área de «" + antes.descripcion() + "» tiene "
                    + "cambios sin guardar. ¿Descartarlos?", "Descartar", true, () -> {
                        sucio.set(false);
                        cargarMelgas(a);
                    }, () -> {
                        regresando = true;
                        lista.seleccionar(x -> x.idAplicacion() == antes.idAplicacion());
                        regresando = false;
                    });
            return;
        }
        cargarMelgas(a);
    }

    private void limpiarEditor() {
        actual.set(null);
        cargado = null;
        cargando = true;
        grupo.selectToggle(null);
        cargando = false;
        melgas.setDatos(List.of());
        lblAplicacion.setText("");
        resumen();
    }

    /** Pone el área guardada de la aplicación: su modo y sus melgas (marcadas solo con «Algunas melgas»). */
    private void cargarMelgas(AreaAplicacion a) {
        limpiarEditor();
        sucio.set(false);
        if (a == null) {
            return;
        }
        actual.set(a);
        lblAplicacion.setText(a.descripcion() + (a.fecha() == null ? "" : "  ·  " + DMA.format(a.fecha())));
        LotePrograma l = lote.get();
        if (l == null) {
            melgas.setMensajeVacio("El programa no está asignado a un lote");
            resumen();
            return;
        }
        int miPedido = ++pedido;
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.melgasDestino(l.id(), a.idAplicacion()), lista2 -> {
            if (miPedido != pedido) {
                return;
            }
            ocupado.set(false);
            boolean algunas = a.modo() == DestinoAplicacion.ALGUNAS_MELGAS;
            List<Fila> filas = lista2.stream().map(m -> {
                Fila f = new Fila(m);
                f.recordada = m.seleccionada();
                f.marcada.set(algunas && m.seleccionada());
                return f;
            }).toList();
            cargando = true;
            melgas.setMensajeVacio("El lote no tiene melgas activas registradas");
            melgas.setDatos(filas);
            grupo.selectToggle(a.modo() == DestinoAplicacion.TODO_LOTE ? rbTodo : algunas ? rbAlgunas : null);
            cargando = false;
            cargado = estado();
            revisar();
        }, error -> {
            if (miPedido == pedido) {
                ocupado.set(false);
                DialogosFX.fallo(lista, "cargar las melgas del lote", error);
            }
        });
    }

    /** «Todo el lote» oculta las marcas (se recuerdan); «Algunas melgas» las devuelve. */
    private void alCambiarModo(javafx.scene.control.Toggle antes, javafx.scene.control.Toggle ahora) {
        if (cargando) {
            return;
        }
        if (ahora == rbTodo) {
            for (Fila f : melgas.getDatos()) {
                f.recordada = f.marcada.get();
                f.marcada.set(false);
            }
        } else if (ahora == rbAlgunas && antes != null) {
            for (Fila f : melgas.getDatos()) {
                f.marcada.set(f.recordada);
            }
        }
        melgas.refresh();
        revisar();
    }

    private void marcarTodas(boolean si) {
        for (Fila f : melgas.getDatos()) {
            f.marcada.set(si);
        }
        revisar();
    }

    private Estado estado() {
        DestinoAplicacion modo = rbTodo.isSelected() ? DestinoAplicacion.TODO_LOTE
                : rbAlgunas.isSelected() ? DestinoAplicacion.ALGUNAS_MELGAS : DestinoAplicacion.SIN_DEFINIR;
        Set<Integer> ids = modo != DestinoAplicacion.ALGUNAS_MELGAS ? Set.of() : melgas.getDatos().stream()
                .filter(f -> f.marcada.get()).map(f -> f.melga.id()).collect(Collectors.toSet());
        return new Estado(modo, ids);
    }

    private void revisar() {
        if (cargando) {
            return;
        }
        sucio.set(actual.get() != null && cargado != null && !Objects.equals(estado(), cargado));
        resumen();
    }

    private void resumen() {
        List<Fila> filas = melgas.getDatos();
        if (actual.get() == null) {
            lblResumen.setText("");
        } else if (rbTodo.isSelected()) {
            lblResumen.setText("Todo el lote: " + filas.size() + (filas.size() == 1 ? " melga" : " melgas") + "  ·  "
                    + F2.format(filas.stream().mapToDouble(f -> f.melga.superficie()).sum()) + " ha  ·  "
                    + F0.format(filas.stream().mapToLong(f -> f.melga.plantas()).sum()) + " plantas");
        } else if (rbAlgunas.isSelected()) {
            List<Fila> m = filas.stream().filter(f -> f.marcada.get()).toList();
            lblResumen.setText(m.size() + " de " + filas.size() + " melgas  ·  "
                    + F2.format(m.stream().mapToDouble(f -> f.melga.superficie()).sum()) + " ha  ·  "
                    + F0.format(m.stream().mapToLong(f -> f.melga.plantas()).sum()) + " plantas");
        } else {
            lblResumen.setText(lote.get() == null ? "" : "Sin definir: elija el área de aplicación");
        }
    }

    private void guardar() {
        AreaAplicacion a = actual.get();
        if (a == null || !melgas.confirmarEdicion()) {
            return;
        }
        Estado e = estado();
        List<Integer> ids = List.copyOf(e.melgas());
        ejecutar(() -> {
            servicio.guardarDestino(a.idAplicacion(), e.modo(), ids);
            return null;
        }, r -> {
            DialogosFX.notificar(lista, "Área de aplicación guardada");
            sucio.set(false);
            ProgramaListado p = programa.get();
            programa.set(null);
            mostrar(p, a.idAplicacion());
        }, "guardar el área de aplicación");
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        ocupado.set(true);
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(false);
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(lista, "Melgas destino", n.getMessage());
            } else {
                DialogosFX.fallo(lista, accion, error);
            }
        });
    }
}
