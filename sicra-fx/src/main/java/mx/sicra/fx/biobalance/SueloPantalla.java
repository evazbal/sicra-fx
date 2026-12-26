package mx.sicra.fx.biobalance;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.biobalance.suelo.AnalisisSuelo;
import mx.sicra.core.biobalance.suelo.CalculoSuelo;
import mx.sicra.core.biobalance.suelo.CampoSuelo;
import mx.sicra.core.biobalance.suelo.SueloServicio;
import mx.sicra.core.biobalance.suelo.SueloServicio.LoteCiclo;
import mx.sicra.core.biobalance.suelo.SueloServicio.Resumen;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.ComboBuscableFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * «Análisis de suelo»: a la izquierda los análisis de la empresa (buscador); a la derecha la ficha por bloques —
 * propiedades físicas, pH y salinidad, fertilidad, cationes (meq/100g → % y CIC), relaciones— con los derivados en
 * vivo (los calcula el núcleo) y el aviso de congruencia ppm↔meq, que no impide guardar. Lo vacío vale 0.
 */
final class SueloPantalla {

    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final OpcionesSuelo opciones;
    private final SueloServicio servicio;
    private final BorderPane raiz = new BorderPane();
    private final TablaFX<Resumen> tabla = new TablaFX<>();
    private final TextField txtBuscar = new TextField();
    private final Label lblCuenta = new Label();

    private final Label lblFicha = new Label();
    private final ComboBuscableFX<LoteCiclo> cmbLote = new ComboBuscableFX<>();
    private final Label lblCultivo = new Label();
    private final DatePicker dpFecha = new DatePicker();
    private final ComboBox<String> cmbTextura = new ComboBox<>();
    private final TextArea txtObs = new TextArea();
    private final Map<CampoSuelo, TextField> campos = new EnumMap<>(CampoSuelo.class);
    private final Map<CampoSuelo, Label> derivados = new EnumMap<>(CampoSuelo.class);
    private final Label lblCongruencia = new Label();

    private final BarraAccionesFX barra = new BarraAccionesFX();
    private final Button btnImprimir = new Button("Imprimir", new FontIcon("mdi2p-printer-outline"));
    private final Button btnIA = new Button("Interpretar IA", new FontIcon("mdi2r-robot-outline"));
    private final MenuButton btnReferencias = new MenuButton("Referencias", new FontIcon("mdi2t-table-cog"));
    private final IndicadorTrabajoFX indicador = new IndicadorTrabajoFX();

    /** El análisis en la ficha tal como se cargó (id 0 = nuevo); null = ficha vacía. */
    private final ObjectProperty<AnalisisSuelo> enFicha = new SimpleObjectProperty<>();
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private String firmaCargada = "";
    private boolean ajustando;
    private Resumen anterior;

    SueloPantalla(OpcionesSuelo opciones, SueloServicio servicio) {
        this.opciones = opciones;
        this.servicio = servicio;
        construir();
    }

    Node raizNodo() {
        return raiz;
    }

    BorderPane raiz() {
        return raiz;
    }

    void iniciar() {
        ejecutar(() -> servicio.lotes(opciones.idEmpresa()), l -> {
            cmbLote.setOpciones(l);
            cargar(0);
        }, "leer los lotes");
    }

    // ------------------------------------------------------------------ construcción

    private void construir() {
        raiz.setPadding(new Insets(12, 14, 12, 14));
        raiz.setPrefSize(1180, 760);
        FontIcon icono = new FontIcon("mdi2s-shovel");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Análisis de suelo");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Resultados de laboratorio por lote; la CIC, las saturaciones y las relaciones se "
                + "calculan de los cationes en meq/100g.");
        sub.getStyleClass().add("text-muted");
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);
        cabeza.setPadding(new Insets(0, 0, 10, 0));
        raiz.setTop(cabeza);

        SplitPane split = new SplitPane(construirLista(), construirFicha());
        split.setOrientation(Orientation.HORIZONTAL);
        split.setDividerPositions(0.44);
        raiz.setCenter(split);

        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox pie = new HBox(8, btnImprimir, btnIA, btnReferencias, indicador, esp, barra);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(10, 0, 0, 0));
        raiz.setBottom(pie);
        indicador.ocupadoProperty().bind(ocupado);

        barra.setOnNuevo(() -> revisarAntes(this::nuevo, () -> { }));
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::borrar);
        barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.guardarHabilitadoProperty().bind(ocupado.not().and(sucio));
        barra.borrarHabilitadoProperty().bind(ocupado.not().and(Bindings.createBooleanBinding(
                () -> enFicha.get() != null && enFicha.get().id() > 0, enFicha)));

        var guardadoLimpio = Bindings.createBooleanBinding(() -> enFicha.get() != null && enFicha.get().id() > 0
                && !sucio.get() && !ocupado.get(), enFicha, sucio, ocupado);
        btnImprimir.disableProperty().bind(guardadoLimpio.not());
        btnIA.disableProperty().bind(guardadoLimpio.not());
        btnImprimir.setTooltip(new javafx.scene.control.Tooltip("Reporte PDF del análisis con su diagnóstico"));
        btnIA.setTooltip(new javafx.scene.control.Tooltip("Interpretación de IA pre-siembra del análisis"));
        MenuItem macros = new MenuItem("Niveles de referencia de macros…");
        MenuItem micros = new MenuItem("Niveles de referencia de micros…");
        btnReferencias.getItems().addAll(macros, micros);
        if (opciones.anfitrion() == null) {
            BarraAccionesFX.ocultar(btnImprimir);
            BarraAccionesFX.ocultar(btnIA);
            btnReferencias.setVisible(false);
            btnReferencias.setManaged(false);
        } else {
            btnImprimir.setOnAction(e -> enSwing(w -> opciones.anfitrion().imprimir(w, enFicha.get().id())));
            btnIA.setOnAction(e -> enSwing(w -> opciones.anfitrion().interpretar(w, enFicha.get().id())));
            macros.setOnAction(e -> enSwing(w -> opciones.anfitrion().referenciaMacros(w)));
            micros.setOnAction(e -> enSwing(w -> opciones.anfitrion().referenciaMicros(w)));
        }
    }

    private Node construirLista() {
        txtBuscar.setPromptText("Buscar por folio, lote, ciclo, cultivo o textura…");
        tabla.columnaId("Folio", Resumen::id);
        fija(tabla.columnaTexto("Fecha", r -> r.fecha() == null ? "" : FECHA.format(r.fecha())), 92);
        tabla.columnaTexto("Lote (ciclo)", r -> r.lote() + (r.ciclo().isBlank() ? "" : " (" + r.ciclo() + ")"))
                .setPrefWidth(180);
        tabla.columnaTexto("Cultivo", Resumen::cultivo).setPrefWidth(90);
        fija(tabla.columnaDecimal("pH", Resumen::ph, 2), 58);
        fija(tabla.columnaDecimal("P Bray", Resumen::pBray, 2), 70);
        fija(tabla.columnaDecimal("M.O. %", Resumen::mo, 2), 66);
        tabla.columnaTexto("Textura", Resumen::textura).setPrefWidth(110);
        tabla.filtrarCon(txtBuscar.textProperty(), r -> r.id() + " " + r.lote() + " " + r.ciclo() + " "
                + r.cultivo() + " " + r.textura() + " " + (r.fecha() == null ? "" : FECHA.format(r.fecha())));
        tabla.setMensajeVacio("Sin análisis de suelo. Use «Nuevo» para capturar el primero.");
        lblCuenta.getStyleClass().add("text-muted");
        lblCuenta.textProperty().bind(Bindings.createStringBinding(() -> tabla.filasVisibles().get() == 1
                ? "1 análisis" : tabla.filasVisibles().get() + " análisis", tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, r) -> alElegir(antes, r));
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox v = new VBox(8, txtBuscar, tabla, lblCuenta);
        v.setPadding(new Insets(0, 8, 0, 0));
        return v;
    }

    private Node construirFicha() {
        lblFicha.getStyleClass().add("title-4");
        cmbLote.setTexto(LoteCiclo::etiqueta);
        cmbLote.setBuscarEn(l -> l.etiqueta() + " " + l.cultivo());
        cmbLote.setPromptText("Elija el lote (y su ciclo)");
        cmbLote.setPrefWidth(300);
        lblCultivo.getStyleClass().addAll("pildora-mtto", "sin-datos");
        lblCultivo.setMinWidth(Region.USE_PREF_SIZE);
        lblCultivo.visibleProperty().bind(lblCultivo.textProperty().isNotEmpty());
        lblCultivo.managedProperty().bind(lblCultivo.visibleProperty());
        cmbLote.valueProperty().addListener((o, a, l) -> {
            lblCultivo.setText(l == null ? "" : l.cultivo());
            revisarSucio();
        });
        FormatosFX.hastaHoy(dpFecha);
        dpFecha.setPrefWidth(140);
        dpFecha.valueProperty().addListener((o, a, b) -> revisarSucio());
        cmbTextura.getItems().add("");
        cmbTextura.getItems().addAll(SueloServicio.TEXTURAS);
        cmbTextura.setPrefWidth(200);
        cmbTextura.valueProperty().addListener((o, a, b) -> revisarSucio());
        txtObs.setPrefRowCount(3);
        txtObs.setWrapText(true);
        txtObs.setPromptText("Laboratorio, profundidad del muestreo, notas…");
        txtObs.textProperty().addListener((o, a, b) -> revisarSucio());

        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(8);
        HBox lote = new HBox(6, cmbLote, lblCultivo);
        lote.setAlignment(Pos.CENTER_LEFT);
        g.addRow(0, etiqueta("Lote"), lote);
        g.addRow(1, etiqueta("Fecha"), dpFecha);
        g.addRow(2, etiqueta("Clase textural"), cmbTextura);

        VBox ficha = new VBox(10, lblFicha, g);
        ficha.getChildren().addAll(bloque(CampoSuelo.Bloque.FISICAS), bloque(CampoSuelo.Bloque.PH),
                bloque(CampoSuelo.Bloque.FERTILIDAD), bloqueCationes(), bloque(CampoSuelo.Bloque.RELACIONES));
        lblCongruencia.getStyleClass().add("aviso-bloqueo");
        lblCongruencia.setWrapText(true);
        lblCongruencia.setMaxWidth(Double.MAX_VALUE);
        lblCongruencia.visibleProperty().bind(lblCongruencia.textProperty().isNotEmpty());
        lblCongruencia.managedProperty().bind(lblCongruencia.visibleProperty());
        ficha.getChildren().addAll(lblCongruencia, titulo("Observaciones"), txtObs);
        ficha.setPadding(new Insets(0, 14, 10, 8));
        ficha.disableProperty().bind(enFicha.isNull());

        ScrollPane sp = new ScrollPane(ficha);
        sp.setFitToWidth(true);
        return sp;
    }

    /** Un bloque de valores sueltos: pares rótulo/valor (2, 3 o 4 por renglón según lo largo de los rótulos). */
    private Node bloque(CampoSuelo.Bloque b) {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        int i = 0, porFila = b == CampoSuelo.Bloque.FISICAS ? 2 : b == CampoSuelo.Bloque.RELACIONES ? 4 : 3;
        for (CampoSuelo c : CampoSuelo.de(b)) {
            g.add(etiqueta(c.rotulo()), (i % porFila) * 2, i / porFila);
            g.add(c.derivado() ? derivado(c) : campo(c), (i % porFila) * 2 + 1, i / porFila);
            i++;
        }
        return new VBox(6, titulo(b.titulo()), g);
    }

    /** Cationes: por renglón el catión, su meq/100g (capturado) y su % de saturación (calculado); al final la CIC. */
    private Node bloqueCationes() {
        GridPane g = new GridPane();
        g.setHgap(10);
        g.setVgap(6);
        g.addRow(0, new Label(), encabezado("meq/100g"), encabezado("% saturación"));
        CampoSuelo[][] filas = {{CampoSuelo.CA_MEQ, CampoSuelo.CA_PORC}, {CampoSuelo.MG_MEQ, CampoSuelo.MG_PORC},
            {CampoSuelo.K_MEQ, CampoSuelo.K_PORC}, {CampoSuelo.NA_MEQ, CampoSuelo.NA_PORC},
            {CampoSuelo.AL_MEQ, CampoSuelo.AL_PORC}, {CampoSuelo.H_MEQ, CampoSuelo.H_PORC},
            {CampoSuelo.CIC_MEQ, CampoSuelo.CIC_PORC}};
        int r = 1;
        for (CampoSuelo[] f : filas) {
            g.addRow(r++, etiqueta(f[0].etiqueta()), f[0].derivado() ? derivado(f[0]) : campo(f[0]), derivado(f[1]));
        }
        return new VBox(6, titulo(CampoSuelo.Bloque.CATIONES.titulo()), g);
    }

    private TextField campo(CampoSuelo c) {
        TextField t = new TextField();
        t.setTextFormatter(FormatosFX.decimal(2, false));
        t.setPrefWidth(110);
        t.setMinWidth(95);
        t.getStyleClass().addAll("alinear-derecha", "valor-suelo");
        t.textProperty().addListener((o, a, b) -> {
            recalcular();
            revisarSucio();
        });
        campos.put(c, t);
        return t;
    }

    private Label derivado(CampoSuelo c) {
        Label l = new Label();
        l.getStyleClass().addAll("valor-contenido", "con-valor");
        l.setPrefWidth(110);
        l.setMinWidth(95);
        l.setAlignment(Pos.CENTER_RIGHT);
        derivados.put(c, l);
        return l;
    }

    static Label etiqueta(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("text-muted");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static Label encabezado(String t) {
        Label l = etiqueta(t);
        l.getStyleClass().add("text-bold");
        return l;
    }

    private static Label titulo(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("text-bold");
        l.setPadding(new Insets(6, 0, 0, 0));
        return l;
    }

    private static <S, T> void fija(TableColumn<S, T> c, double ancho) {
        c.setMinWidth(ancho);
        c.setPrefWidth(ancho);
        c.setMaxWidth(ancho);
    }

    // ------------------------------------------------------------------ formulario

    private Map<CampoSuelo, Double> valores() {
        Map<CampoSuelo, Double> v = new EnumMap<>(CampoSuelo.class);
        campos.forEach((c, t) -> {
            BigDecimal d = FormatosFX.leerDecimal(t.getText());
            v.put(c, d == null ? 0d : d.doubleValue());
        });
        return v;
    }

    /** El análisis tal como está en la ficha. */
    AnalisisSuelo leerFicha() {
        AnalisisSuelo base = enFicha.get();
        LoteCiclo l = cmbLote.getValue();
        return new AnalisisSuelo(base == null ? 0 : base.id(), l == null ? 0 : l.idLote(), l == null ? 0 : l.idCiclo(),
                dpFecha.getValue(), cmbTextura.getValue(), txtObs.getText(), valores());
    }

    private static String firma(AnalisisSuelo a) {
        StringBuilder sb = new StringBuilder();
        sb.append(a.idLote()).append('|').append(a.fecha()).append('|').append(a.claseTextural().trim()).append('|')
                .append(a.observaciones().trim());
        for (CampoSuelo c : CampoSuelo.values()) {
            if (!c.derivado()) {
                sb.append('|').append(String.format(Locale.US, "%.2f", a.valor(c)));
            }
        }
        return sb.toString();
    }

    private void revisarSucio() {
        if (ajustando) {
            return;
        }
        sucio.set(enFicha.get() != null && !firma(leerFicha()).equals(firmaCargada));
    }

    private void recalcular() {
        Map<CampoSuelo, Double> v = valores();
        CalculoSuelo.derivados(v).forEach((c, d) -> {
            Label l = derivados.get(c);
            if (l != null) {
                l.setText(String.format(Locale.US, "%,.2f", d));
            }
        });
        List<String> inc = CalculoSuelo.congruenciaBases(v);
        lblCongruencia.setText(inc.isEmpty() ? "" : "Revise las bases: las lecturas en ppm y en meq/100g no "
                + "concuerdan (tolerancia 25 %). Puede guardar igual si así vienen del laboratorio.\n• "
                + String.join("\n• ", inc));
    }

    private void mostrar(AnalisisSuelo a) {
        ajustando = true;
        try {
            enFicha.set(a);
            if (a == null) {
                lblFicha.setText("Elija un análisis o use «Nuevo»");
                cmbLote.setValue(null);
                dpFecha.setValue(null);
                cmbTextura.setValue(null);
                txtObs.clear();
                campos.values().forEach(TextField::clear);
            } else {
                lblFicha.setText(a.id() > 0 ? "Análisis " + a.id() : "Nuevo análisis");
                cmbLote.setValue(cmbLote.getOpciones().stream().filter(l -> l.idLote() == a.idLote()).findFirst()
                        .orElse(null));
                dpFecha.setValue(a.fecha());
                cmbTextura.setValue(a.claseTextural().isBlank() ? null : a.claseTextural());
                txtObs.setText(a.observaciones());
                campos.forEach((c, t) -> {
                    double d = a.valor(c);
                    t.setText(d == 0 ? "" : BigDecimal.valueOf(d).setScale(2, java.math.RoundingMode.HALF_UP)
                            .toPlainString());
                });
            }
            recalcular();
        } finally {
            ajustando = false;
        }
        firmaCargada = a == null ? "" : firma(leerFicha());
        sucio.set(false);
    }

    // ------------------------------------------------------------------ acciones

    private void cargar(int elegir) {
        ejecutar(() -> servicio.listar(opciones.idEmpresa()), l -> {
            ajustando = true;
            try {
                tabla.setDatos(l);
                if (elegir > 0) {
                    tabla.seleccionar(x -> x.id() == elegir);
                } else {
                    tabla.getSelectionModel().clearSelection();
                }
            } finally {
                ajustando = false;
            }
            // la fila elegida puede ser la que ya estaba seleccionada (no dispara el cambio): se abre aquí
            Resumen sel = tabla.seleccionado().get();
            if (elegir > 0 && sel != null && sel.id() == elegir) {
                abrir(sel);
            } else {
                anterior = null;
                mostrar(null);
            }
        }, "leer los análisis");
    }

    private void alElegir(Resumen antes, Resumen r) {
        if (ajustando) {
            return;
        }
        if (r == null) {
            return;
        }
        if (enFicha.get() != null && enFicha.get().id() == r.id()) {
            anterior = r;
            return;
        }
        revisarAntes(() -> abrir(r), () -> {
            ajustando = true;
            try {
                if (anterior == null) {
                    tabla.getSelectionModel().clearSelection();
                } else {
                    Resumen a = anterior;
                    tabla.seleccionar(x -> x.id() == a.id());
                }
            } finally {
                ajustando = false;
            }
        });
    }

    private void abrir(Resumen r) {
        anterior = r;
        ejecutar(() -> servicio.leer(r.id()), a -> {
            if (a == null) {
                DialogosFX.avisar(raiz, "Análisis no encontrado", "El análisis " + r.id()
                        + " ya no existe (¿lo eliminó otra persona?).");
                cargar(0);
            } else {
                mostrar(a);
            }
        }, "leer el análisis");
    }

    private void nuevo() {
        ajustando = true;
        try {
            tabla.getSelectionModel().clearSelection();
        } finally {
            ajustando = false;
        }
        anterior = null;
        LoteCiclo l = cmbLote.getValue();
        mostrar(AnalisisSuelo.nuevo(l == null ? 0 : l.idLote(), LocalDate.now()));
        cmbLote.requestFocus();
    }

    private void guardar() {
        guardarY(id -> {
            DialogosFX.notificar(raiz, "Análisis guardado");
            cargar(id);
        });
    }

    private void guardarY(Consumer<Integer> despues) {
        AnalisisSuelo a = leerFicha();
        ejecutar(() -> servicio.guardar(a).id(), despues, "guardar el análisis");
    }

    private void borrar() {
        AnalisisSuelo a = enFicha.get();
        LoteCiclo l = cmbLote.getValue();
        DialogosFX.confirmar(raiz, "Eliminar análisis", "¿Eliminar el análisis " + a.id() + " del "
                + (a.fecha() == null ? "" : FECHA.format(a.fecha())) + (l == null ? "" : " (" + l.etiqueta() + ")")
                + "? No se puede deshacer.", "Eliminar", true, () -> ejecutar(() -> {
                    servicio.eliminar(a.id());
                    return 0;
                }, x -> {
                    DialogosFX.notificar(raiz, "Análisis eliminado");
                    cargar(0);
                }, "eliminar el análisis"));
    }

    /** Si la ficha tiene cambios, pregunta Guardar / Descartar antes de {@code seguir}; Esc corre {@code alEsc}. */
    private void revisarAntes(Runnable seguir, Runnable alEsc) {
        if (!sucio.get()) {
            seguir.run();
            return;
        }
        DialogosFX.decidir(raiz, "Cambios sin guardar", "El análisis en la ficha tiene cambios sin guardar. "
                + "«Guardar» los graba y continúa; «Descartar» continúa sin guardarlos. Esc regresa.", "Guardar",
                () -> guardarY(id -> {
                    sucio.set(false);
                    seguir.run();
                    refrescarLista(id);
                }), "Descartar", true, () -> {
                    sucio.set(false);
                    seguir.run();
                }, alEsc);
    }

    /** Recarga la lista sin tocar la ficha (tras guardar al cambiar de análisis). */
    private void refrescarLista(int id) {
        ejecutar(() -> servicio.listar(opciones.idEmpresa()), l -> {
            Resumen sel = tabla.seleccionado().get();
            ajustando = true;
            try {
                tabla.setDatos(l);
                if (sel != null) {
                    tabla.seleccionar(r -> r.id() == sel.id());
                }
            } finally {
                ajustando = false;
            }
        }, "leer los análisis");
    }

    void antesDeCerrar(Runnable cerrar) {
        revisarAntes(cerrar, () -> { });
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        ocupado.set(true);
        indicador.setMensaje(IndicadorTrabajoFX.gerundio(accion));
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(false);
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio e) {
                DialogosFX.avisar(raiz, "No se puede " + accion, e.getMessage());
            } else {
                DialogosFX.fallo(raiz, accion, error);
            }
        });
    }
}
