package mx.sicra.fx.programas;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.fxml.FXML;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import mx.sicra.core.cultivos.CatalogoCultivos;
import mx.sicra.core.cultivos.Cultivo;
import mx.sicra.core.nutricion.Elementos;
import mx.sicra.core.nutricion.RangosBalance;
import mx.sicra.core.nutricion.Semaforo;
import mx.sicra.core.nutricion.TotalesPrograma;
import mx.sicra.core.programas.DatosPrograma;
import mx.sicra.core.programas.PlantillaProtocolo;
import mx.sicra.core.programas.ProgramaListado;
import mx.sicra.core.programas.ProgramasServicio;
import mx.sicra.core.programas.ZonaProduccion;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.ComboCultivoFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.FormatosFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Pestaña «Programas» de Programas de nutrición (PLAN «Diseño de Programas de nutrición», F2): lista con búsqueda,
 * datos del programa, zona de producción con su banda, aporte total, costo y semáforo; alta (desde cero o desde
 * plantilla), edición, clonar y eliminar. Los totales y el semáforo salen del núcleo ({@link ProgramasServicio}), la
 * misma fuente que ProgNutUI y los reportes.
 */
public class ProgramasControlador {

    private static final String MASCARA_CICLO = "####-####";
    private static final DecimalFormatSymbols MX = DecimalFormatSymbols.getInstance(Locale.of("es", "MX"));
    private static final String[] MACROS = {"N", "P", "K", "Ca", "Mg", "S"};
    private static final String[] MICROS = {"Zn", "B", "Fe", "Cu", "Mn", "Mo", "Co", "Si", "Húm.", "Fúl."};
    private static final String[] RELACIONES = {"K", "N/K", "P/K", "Ca/K", "Mg/K", "S/K"};

    @FXML private TabPane pestanas;
    @FXML private Tab tabAplicaciones;
    @FXML private Tab tabDestino;
    @FXML private SplitPane split;
    @FXML private atlantafx.base.controls.CustomTextField txtBuscar;
    @FXML private Label lblConteo;
    @FXML private TablaFX<ProgramaListado> tabla;
    @FXML private Label lblTitulo;
    @FXML private HBox paneles;
    @FXML private Label lblMensaje;
    @FXML private MenuButton btnReportes;
    @FXML private MenuButton btnMas;
    @FXML private Button btnRequisiciones;
    @FXML private Button btnAplicacionesReporte;
    @FXML private BarraAccionesFX barra;
    @FXML private HBox barraProgramas;

    // Datos del programa
    private final ComboCultivoFX cmbCultivo = new ComboCultivoFX();
    private final TextField txtNombre = new TextField();
    private final TextField txtVariedad = new TextField();
    private final TextField txtCiclo = new TextField();
    private final TextField txtDestino = new TextField();
    private final TextField txtDensidad = new TextField();
    // Zona
    private final ComboBox<ZonaProduccion> cmbZona = new ComboBox<>();
    private final Label[] zonaMin = new Label[6];
    private final Label[] zonaMax = new Label[6];
    private final Button btnBalance = new Button("Balance nutricional…", new FontIcon("mdi2s-scale-balance"));
    // Totales y semáforo
    private final Label[] totMacros = new Label[6];
    private final Label[] totMicros = new Label[10];
    private final Label lblCosto = new Label();
    private final Label[] semaforo = new Label[6];

    private final ProgramasServicio servicio = new ProgramasServicio();
    private final AplicacionesPanel aplicaciones = new AplicacionesPanel(servicio);
    private final DestinoPanel destino = new DestinoPanel(servicio);
    private final CatalogoCultivos cultivos = new CatalogoCultivos();
    private final ObjectProperty<ProgramaListado> seleccionado = new SimpleObjectProperty<>();
    /** Lo guardado del programa seleccionado, normalizado (null = alta). */
    private final ObjectProperty<DatosPrograma> cargado = new SimpleObjectProperty<>();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private final StringProperty mensaje = new SimpleStringProperty("");
    private final BooleanProperty sucio = new SimpleBooleanProperty();
    private OpcionesProgramas opciones = OpcionesProgramas.minimas(0);
    private TotalesPrograma totales;
    private int pedidoZonas;
    private int pedidoTotales;
    /** Mientras se pone un programa en el formulario (no cuenta como cambio del usuario). */
    private boolean cargando;
    /** Regresando la selección de la tabla tras cancelar «descartar cambios». */
    private boolean regresando;

    /** Llamar justo después de cargar el FXML. */
    void configurar(OpcionesProgramas op) {
        this.opciones = op;
        btnReportes.getItems().clear();
        if (op.reporte() != null) {
            for (int i = 0; i < OpcionesProgramas.REPORTES.size(); i++) {
                int indice = i + 1;
                MenuItem m = new MenuItem(OpcionesProgramas.REPORTES.get(i));
                m.setOnAction(e -> reporte(indice));
                btnReportes.getItems().add(m);
            }
        }
        btnReportes.setVisible(op.reporte() != null);
        btnReportes.setManaged(op.reporte() != null);
        btnAplicacionesReporte.setVisible(op.impresion() != null);
        btnAplicacionesReporte.setManaged(op.impresion() != null);
        btnRequisiciones.setVisible(op.requisiciones() != null);
        btnRequisiciones.setManaged(op.requisiciones() != null);
        btnBalance.setVisible(op.balanceNutricional() != null);
        btnBalance.setManaged(op.balanceNutricional() != null);
        aplicaciones.configurar(op);
        menuMas();
        cargarInicial();
    }

    @FXML
    private void initialize() {
        var id = tabla.columnaTexto("No.", p -> String.valueOf(p.id()));
        id.setComparator(Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(55);
        tabla.columnaTexto("Nombre del programa", ProgramaListado::nombre).setPrefWidth(300);
        tabla.columnaTexto("Cultivo", ProgramaListado::cultivo).setPrefWidth(110);
        tabla.columnaTexto("Ciclo", ProgramaListado::ciclo).setPrefWidth(90);
        tabla.columnaTexto("Zona de producción", ProgramaListado::zona).setPrefWidth(200);
        tabla.columnaTexto("Variedad", ProgramaListado::variedad).setPrefWidth(120);
        tabla.columnaTexto("Destino", ProgramaListado::destino).setPrefWidth(160);
        tabla.columnaEntero("Densidad (pl/ha)", ProgramaListado::densidad).setPrefWidth(120);
        FontIcon limpiar = new FontIcon("mdi2c-close-circle");
        limpiar.getStyleClass().add("icono-limpiar");
        limpiar.setCursor(javafx.scene.Cursor.HAND);
        limpiar.visibleProperty().bind(txtBuscar.textProperty().isNotEmpty());
        limpiar.setOnMouseClicked(e -> {
            txtBuscar.clear();
            txtBuscar.requestFocus();
        });
        txtBuscar.setRight(limpiar);
        tabla.filtrarCon(txtBuscar.textProperty(), p -> p.id() + " " + p.nombre() + " " + p.cultivo() + " "
                + p.ciclo() + " " + p.zona() + " " + p.variedad() + " " + p.destino());
        tabla.setMensajeVacio("Cargando programas…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int k = tabla.filasVisibles().get();
            return k + (k == 1 ? " programa" : " programas");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, p) -> alCambiarSeleccion(antes, p));
        ContextMenu menu = new ContextMenu(item("Clonar programa y sus aplicaciones", "mdi2c-content-copy",
                this::clonar), item("Eliminar programa", "mdi2d-delete-outline", this::eliminar));
        tabla.setContextMenu(menu);

        paneles.getChildren().setAll(panelDatos(), panelZona(), panelTotales());
        HBox.setHgrow(paneles.getChildren().get(2), Priority.ALWAYS);
        DivisorFX.recordar(split, "programas-nutricion", 0.45);

        // Cambios del usuario → validar y marcar sucio
        for (var p : List.of(txtNombre.textProperty(), txtVariedad.textProperty(), txtCiclo.textProperty(),
                txtDestino.textProperty(), txtDensidad.textProperty())) {
            p.addListener((o, a, b) -> revisar());
        }
        cmbZona.valueProperty().addListener((o, a, z) -> {
            mostrarRangos(z);
            pintarSemaforo();
            revisar();
        });
        cmbCultivo.valueProperty().addListener((o, a, c) -> {
            if (!cargando && c != null) {
                cargarZonas(c.id(), cmbZona.getValue() == null ? 0 : cmbZona.getValue().id());
            }
            revisar();
        });
        lblMensaje.textProperty().bind(mensaje);
        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> {
            ProgramaListado p = seleccionado.get();
            return p == null ? "Nuevo programa" : p.titulo() + "  ·  No. " + p.id();
        }, seleccionado));

        BooleanBinding puedeGuardar = sucio.and(mensaje.isEmpty()).and(ocupado.not());
        barra.getBorrar().setText("Eliminar");
        barra.guardarHabilitadoProperty().bind(puedeGuardar);
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.borrarHabilitadoProperty().bind(seleccionado.isNotNull().and(ocupado.not()));
        barra.setOnNuevo(() -> descartarSiHayCambios(this::nuevo));
        barra.setOnGuardar(this::guardar);
        barra.setOnBorrar(this::eliminar);
        btnReportes.disableProperty().bind(seleccionado.isNull().or(ocupado));
        btnRequisiciones.setOnAction(e -> enSwing(w -> opciones.requisiciones().accept(w)));
        btnBalance.setOnAction(e -> enSwing(w -> opciones.balanceNutricional().accept(w,
                () -> Platform.runLater(this::recargarZonas))));
        btnBalance.disableProperty().bind(ocupado);
        btnAplicacionesReporte.setTooltip(new javafx.scene.control.Tooltip(
                "Reporte de aplicaciones de cualquier programa o lote (selección múltiple; estándar, compacto o móvil)"));

        tabAplicaciones.setContent(aplicaciones.vista());
        tabAplicaciones.disableProperty().bind(seleccionado.isNull());
        tabDestino.setContent(destino.vista());
        tabDestino.disableProperty().bind(seleccionado.isNull());
        // La barra de abajo es de la pestaña Programas; Aplicaciones y Melgas destino tienen la suya.
        barraProgramas.visibleProperty().bind(pestanas.getSelectionModel().selectedIndexProperty().isEqualTo(0));
        barraProgramas.managedProperty().bind(barraProgramas.visibleProperty());
        // Melgas destino se vuelve a leer al entrar (pudieron cambiar las aplicaciones) y elige la de la otra pestaña.
        pestanas.getSelectionModel().selectedItemProperty().addListener((o, a, t) -> {
            if (t == tabDestino) {
                destino.mostrar(seleccionado.get(), aplicaciones.idActual());
            }
        });
    }

    // ------------------------------------------------------------------ paneles

    private VBox panelDatos() {
        FormatosFX.aplicar(txtNombre, FormatosFX.texto(80, true));
        FormatosFX.aplicar(txtVariedad, FormatosFX.texto(50, true));
        FormatosFX.aplicar(txtDestino, FormatosFX.texto(80, true));
        txtCiclo.setTextFormatter(FormatosFX.mascara(MASCARA_CICLO));
        txtCiclo.setPromptText("AAAA-AAAA");
        txtCiclo.setAlignment(Pos.CENTER);
        FormatosFX.aplicar(txtDensidad, FormatosFX.entero(7));
        txtDensidad.setPromptText("plantas/ha");
        txtDensidad.setAlignment(Pos.CENTER_RIGHT);
        GridPane g = rejilla();
        fila(g, 0, "Cultivo", cmbCultivo);
        fila(g, 1, "Nombre", txtNombre);
        fila(g, 2, "Variedad", txtVariedad);
        fila(g, 3, "Ciclo", txtCiclo);
        fila(g, 4, "Destino", txtDestino);
        fila(g, 5, "Densidad (pl/ha)", txtDensidad);
        g.getColumnConstraints().setAll(new ColumnConstraints(), crece());
        return seccion("Datos del programa", g, 330);
    }

    private VBox panelZona() {
        cmbZona.setPromptText("Elija la zona de producción");
        cmbZona.setMaxWidth(Double.MAX_VALUE);
        GridPane g = rejilla();
        g.add(encabezado("Relación"), 0, 0);
        g.add(encabezado("Mín"), 1, 0);
        g.add(encabezado("Máx"), 2, 0);
        for (int i = 0; i < 6; i++) {
            g.add(etiqueta(i == 2 ? "K" : MACROS[i] + "/K"), 0, i + 1);
            zonaMin[i] = valor("valor-zona");
            zonaMax[i] = valor("valor-zona");
            g.add(zonaMin[i], 1, i + 1);
            g.add(zonaMax[i], 2, i + 1);
        }
        g.getColumnConstraints().setAll(new ColumnConstraints(), crece(), crece());
        VBox caja = new VBox(8, cmbZona, g, btnBalance);
        return seccion("Zona de producción", caja, 260);
    }

    private VBox panelTotales() {
        GridPane g = rejilla();
        for (int i = 0; i < 6; i++) {
            g.add(encabezado(MACROS[i]), i, 0);
            totMacros[i] = valor("valor-total");
            g.add(totMacros[i], i, 1);
        }
        for (int i = 0; i < 10; i++) {
            int f = 2 + (i / 6) * 2, c = i % 6;
            g.add(encabezado(MICROS[i]), c, f);
            totMicros[i] = valor("valor-total");
            g.add(totMicros[i], c, f + 1);
        }
        for (int i = 0; i < 6; i++) {
            g.getColumnConstraints().add(crece());
        }
        Label tCosto = etiqueta("Costo total del programa");
        lblCosto.getStyleClass().add("valor-costo");
        lblCosto.setMaxWidth(Double.MAX_VALUE);
        lblCosto.setAlignment(Pos.CENTER);
        HBox costo = new HBox(10, tCosto, lblCosto);
        costo.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(lblCosto, Priority.ALWAYS);

        GridPane s = rejilla();
        for (int i = 0; i < 6; i++) {
            s.add(encabezado(RELACIONES[i]), i, 0);
            semaforo[i] = valor("semaforo-celda");
            s.add(semaforo[i], i, 1);
            s.getColumnConstraints().add(crece());
        }
        Label tSem = new Label("Semáforo de balance del programa");
        tSem.getStyleClass().add("etiqueta-campo");
        Label tUnidad = new Label("Programa completo, por hectárea: N, P, K, Ca, Mg y S en kg; micros, Si y ácidos en g.");
        tUnidad.getStyleClass().add("text-muted");
        VBox caja = new VBox(8, tUnidad, g, costo, tSem, s);
        return seccion("Aporte total de nutrientes", caja, 420);
    }

    private static VBox seccion(String titulo, javafx.scene.Node contenido, double ancho) {
        Label l = new Label(titulo);
        l.getStyleClass().add("title-4");
        VBox v = new VBox(8, l, contenido);
        v.getStyleClass().add("seccion-programa");
        v.setMinWidth(ancho);
        v.setPrefWidth(ancho);
        return v;
    }

    private static GridPane rejilla() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(6);
        return g;
    }

    private static ColumnConstraints crece() {
        ColumnConstraints c = new ColumnConstraints();
        c.setHgrow(Priority.ALWAYS);
        c.setFillWidth(true);
        c.setHalignment(HPos.CENTER);
        return c;
    }

    /**
     * Etiqueta + campo. La etiqueta nunca se recorta (ancho mínimo = el de su texto); el campo toma el resto y puede
     * encogerse (un combo con un elemento largo no le quita espacio a la etiqueta).
     */
    private static void fila(GridPane g, int f, String texto, javafx.scene.control.Control campo) {
        Label l = etiqueta(texto);
        l.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        campo.setMinWidth(120);
        campo.setPrefWidth(220);
        campo.setMaxWidth(Double.MAX_VALUE);
        g.add(l, 0, f);
        g.add(campo, 1, f);
    }

    private static Label etiqueta(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("etiqueta-campo");
        return l;
    }

    private static Label encabezado(String texto) {
        Label l = etiqueta(texto);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setAlignment(Pos.CENTER);
        return l;
    }

    private static Label valor(String clase) {
        Label l = new Label();
        l.getStyleClass().add(clase);
        l.setMaxWidth(Double.MAX_VALUE);
        l.setAlignment(Pos.CENTER);
        return l;
    }

    private static MenuItem item(String texto, String icono, Runnable accion) {
        MenuItem m = new MenuItem(texto, new FontIcon(icono));
        m.setOnAction(e -> accion.run());
        return m;
    }

    private void menuMas() {
        btnMas.getItems().clear();
        if (opciones.desdePlantilla() != null) {
            btnMas.getItems().add(item("Nuevo programa desde plantilla…", "mdi2f-file-document-outline",
                    () -> descartarSiHayCambios(this::desdePlantilla)));
        }
        MenuItem clonar = item("Clonar programa y sus aplicaciones", "mdi2c-content-copy", this::clonar);
        clonar.disableProperty().bind(seleccionado.isNull().or(ocupado));
        btnMas.getItems().add(clonar);
    }

    // ------------------------------------------------------------------ cargar

    // «Ir a corregir» pendiente (se aplica al terminar de cargar la lista de programas).
    private int irAPrograma;
    private int irAAplicacion;
    private int aplicacionPreferida = -1;

    /**
     * «Ir a corregir» (Salud de datos): selecciona el programa y, en la pestaña Aplicaciones, la aplicación. Si la
     * lista aún se está cargando, se hace al terminar. Con cambios sin guardar no se mueve (se avisa).
     */
    void irA(int idPrograma, int idAplicacion) {
        if (idPrograma <= 0) {
            return;
        }
        if (hayCambios()) {
            DialogosFX.avisar(tabla, "Programas de nutrición", "Hay cambios sin guardar. Guárdelos o descártelos y "
                    + "vuelva a usar «Ir a corregir».");
            return;
        }
        irAPrograma = idPrograma;
        irAAplicacion = idAplicacion;
        if (!tabla.getItems().isEmpty() && !ocupado.get()) {
            aplicarIrA();
        }
    }

    private void aplicarIrA() {
        int prog = irAPrograma;
        int apl = irAAplicacion;
        irAPrograma = 0;
        irAAplicacion = 0;
        ProgramaListado actualSel = seleccionado.get();
        if (actualSel != null && actualSel.id() == prog) {
            if (apl > 0) {
                aplicaciones.setPrograma(actualSel, apl);
            }
        } else {
            aplicacionPreferida = apl;
            if (!tabla.seleccionar(p -> p.id() == prog)) {
                aplicacionPreferida = -1;
                DialogosFX.avisar(tabla, "Programas de nutrición", "No se encontró el programa " + prog + ".");
                return;
            }
            aplicacionPreferida = -1;
        }
        if (apl > 0) {
            pestanas.getSelectionModel().select(tabAplicaciones);
        }
    }

    private void cargarInicial() {
        ocupado.set(true);
        TareaFX.ejecutar(cultivos::activos, l -> {
            cargando = true;
            cmbCultivo.setCultivos(l);
            cargando = false;
            cargar(0);
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar los cultivos", error);
        });
    }

    private void cargar(int idSeleccionar) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.programas(opciones.idEmpresa()), lista -> {
            ocupado.set(false);
            regresando = true;   // la recarga no debe preguntar por cambios
            tabla.setDatos(lista);
            regresando = false;
            tabla.setMensajeVacio(lista.isEmpty() ? "Aún no hay programas: capture uno y pulse Guardar"
                    : "Ningún programa coincide con la búsqueda");
            if (irAPrograma > 0) {
                aplicarIrA();
            } else if (idSeleccionar == 0 || !tabla.seleccionar(p -> p.id() == idSeleccionar)) {
                nuevo();
            } else if (seleccionado.get() == null && tabla.seleccionado().get() != null) {
                mostrar(tabla.seleccionado().get());   // ya estaba seleccionado: el listener no se disparó
            }
        }, error -> {
            ocupado.set(false);
            tabla.setMensajeVacio("No se pudieron cargar los programas");
            DialogosFX.fallo(tabla, "cargar los programas", error);
        });
    }

    private void alCambiarSeleccion(ProgramaListado antes, ProgramaListado p) {
        if (regresando) {
            if (p != null) {
                mostrar(p);
            }
            return;
        }
        if (p == null || (seleccionado.get() != null && p.id() == seleccionado.get().id() && !hayCambios())) {
            if (p != null) {
                mostrar(p);
            }
            return;
        }
        if (hayCambios()) {
            DialogosFX.confirmar(tabla, "Cambios sin guardar", textoCambios(), "Descartar", true, () -> {
                        sucio.set(false);
                        aplicaciones.setPrograma(null);
                        destino.mostrar(null, -1);
                        mostrar(p);
                    }, () -> {
                        regresando = true;
                        ProgramaListado volver = seleccionado.get();
                        if (volver == null) {
                            tabla.getSelectionModel().clearSelection();
                        } else {
                            tabla.seleccionar(x -> x.id() == volver.id());
                        }
                        regresando = false;
                    });
            return;
        }
        mostrar(p);
    }

    /** Pone el programa en el formulario y calcula sus totales. */
    private void mostrar(ProgramaListado p) {
        seleccionado.set(p);
        cargando = true;
        if (!cmbCultivo.seleccionarId(p.idCultivo())) {
            cmbCultivo.setValue(null);
        }
        txtNombre.setText(p.nombre());
        txtVariedad.setText(p.variedad());
        txtCiclo.setText(p.ciclo());
        txtDestino.setText(p.destino());
        txtDensidad.setText(p.densidad() > 0 ? String.valueOf(p.densidad()) : "");
        cargando = false;
        cargado.set(normalizado(new DatosPrograma(p.nombre(), p.idCultivo(), p.idZona(), p.variedad(), p.ciclo(),
                p.destino(), p.densidad())));
        cargarZonas(p.idCultivo(), p.idZona());
        calcularTotales(p.id());
        revisar();
        aplicaciones.setPrograma(p, aplicacionPreferida);
        destino.mostrar(p, -1);
    }

    private void nuevo() {
        pedidoTotales++;
        regresando = true;
        tabla.getSelectionModel().clearSelection();
        regresando = false;
        seleccionado.set(null);
        cargado.set(null);
        aplicaciones.setPrograma(null);
        destino.mostrar(null, -1);
        if (pestanas.getSelectionModel().getSelectedIndex() != 0) {
            pestanas.getSelectionModel().select(0);
        }
        cargando = true;
        Cultivo actual = cmbCultivo.getValue();
        if (actual == null && !cmbCultivo.getItems().isEmpty()) {
            // Piña (id 1) si existe; si no, el primero.
            if (!cmbCultivo.seleccionarId(1)) {
                cmbCultivo.setValue(cmbCultivo.getItems().get(0));
            }
        }
        for (TextField t : List.of(txtNombre, txtVariedad, txtCiclo, txtDestino, txtDensidad)) {
            t.clear();
        }
        cargando = false;
        totales = null;
        mostrarTotales();
        Cultivo c = cmbCultivo.getValue();
        if (c != null) {
            cargarZonas(c.id(), 0);
        }
        revisar();
        Platform.runLater(txtNombre::requestFocus);
    }

    private void cargarZonas(int idCultivo, int idZonaSeleccionar) {
        int pedido = ++pedidoZonas;
        TareaFX.ejecutar(() -> servicio.zonas(idCultivo), zonas -> {
            if (pedido != pedidoZonas) {
                return;
            }
            boolean antes = cargando;
            cargando = true;
            cmbZona.getItems().setAll(zonas);
            cmbZona.setValue(zonas.stream().filter(z -> z.id() == idZonaSeleccionar).findFirst().orElse(null));
            cargando = antes;
            mostrarRangos(cmbZona.getValue());
            pintarSemaforo();
            revisar();
        }, error -> DialogosFX.fallo(tabla, "cargar las zonas de producción", error));
    }

    private void recargarZonas() {
        Cultivo c = cmbCultivo.getValue();
        if (c != null) {
            cargarZonas(c.id(), cmbZona.getValue() == null ? 0 : cmbZona.getValue().id());
        }
    }

    private void calcularTotales(int idPrograma) {
        int pedido = ++pedidoTotales;
        totales = null;
        mostrarTotales();
        TareaFX.ejecutar(() -> servicio.totalesPrograma(idPrograma), t -> {
            if (pedido != pedidoTotales) {
                return;
            }
            totales = t;
            mostrarTotales();
        }, error -> DialogosFX.fallo(tabla, "calcular los totales del programa", error));
    }

    // ------------------------------------------------------------------ mostrar

    /** Solo en el hilo de JavaFX. */
    private final DecimalFormat f2 = new DecimalFormat("#,##0.00", MX);

    private void mostrarTotales() {
        Elementos a = totales == null ? null : totales.aporte();
        double[] macros = a == null ? null : new double[]{a.n(), a.p(), a.k(), a.ca(), a.mg(), a.s()};
        double[] micros = a == null ? null : new double[]{a.zn(), a.b(), a.fe(), a.cu(), a.mn(), a.mo(), a.co(),
            a.si(), a.hum(), a.ful()};
        for (int i = 0; i < 6; i++) {
            totMacros[i].setText(a == null ? "" : f2.format(macros[i]));
        }
        for (int i = 0; i < 10; i++) {
            totMicros[i].setText(a == null ? "" : f2.format(micros[i]));
        }
        lblCosto.setText(a == null ? "" : "$" + f2.format(totales.costo()));
        pintarSemaforo();
    }

    private void mostrarRangos(ZonaProduccion z) {
        RangosBalance r = z == null ? null : z.rangos();
        float[] min = r == null ? null : new float[]{r.nMin(), r.pMin(), 1, r.caMin(), r.mgMin(), r.sMin()};
        float[] max = r == null ? null : new float[]{r.nMax(), r.pMax(), 1, r.caMax(), r.mgMax(), r.sMax()};
        for (int i = 0; i < 6; i++) {
            zonaMin[i].setText(r == null ? "" : f2.format(min[i]));
            zonaMax[i].setText(r == null ? "" : f2.format(max[i]));
        }
    }

    /** Semáforo con la zona elegida en el combo (si aún no se guarda, es la vista previa con la zona nueva). */
    private void pintarSemaforo() {
        Semaforo s = ProgramasServicio.semaforo(totales, cmbZona.getValue());
        Semaforo.Celda[] celdas = s == null ? null : new Semaforo.Celda[]{s.k(), s.n(), s.p(), s.ca(), s.mg(), s.s()};
        for (int i = 0; i < 6; i++) {
            Label l = semaforo[i];
            l.getStyleClass().removeAll("verde", "amarillo", "rojo");
            if (celdas == null) {
                l.setText("");
                continue;
            }
            l.setText(celdas[i].texto());
            switch (celdas[i].color()) {
                case VERDE -> l.getStyleClass().add("verde");
                case AMARILLO -> l.getStyleClass().add("amarillo");
                case ROJO -> l.getStyleClass().add("rojo");
                default -> { }
            }
        }
    }

    // ------------------------------------------------------------------ validar

    private DatosPrograma capturados() {
        Cultivo c = cmbCultivo.getValue();
        ZonaProduccion z = cmbZona.getValue();
        int densidad;
        try {
            densidad = txtDensidad.getText().isBlank() ? 0 : Integer.parseInt(txtDensidad.getText().trim());
        } catch (NumberFormatException e) {
            densidad = 0;
        }
        return new DatosPrograma(txtNombre.getText(), c == null ? 0 : c.id(), z == null ? 0 : z.id(),
                txtVariedad.getText(), txtCiclo.getText(), txtDestino.getText(), densidad);
    }

    /** Normaliza sin exigir (para comparar con lo guardado). */
    private static DatosPrograma normalizado(DatosPrograma d) {
        try {
            return ProgramasServicio.validar(d);
        } catch (ErrorNegocio e) {
            return d;
        }
    }

    private void revisar() {
        if (cargando) {
            return;
        }
        DatosPrograma d = capturados();
        try {
            DatosPrograma v = ProgramasServicio.validar(d);
            mensaje.set("");
            sucio.set(!Objects.equals(v, cargado.get()));
        } catch (ErrorNegocio e) {
            boolean vacio = seleccionado.get() == null && txtNombre.getText().isBlank();
            mensaje.set(vacio ? "" : e.getMessage());
            sucio.set(!vacio);
        }
    }

    private boolean hayCambios() {
        return sucio.get() || aplicaciones.sucioProperty().get() || destino.sucioProperty().get();
    }

    private String textoCambios() {
        List<String> que = new java.util.ArrayList<>();
        if (sucio.get()) {
            que.add("el programa");
        }
        if (aplicaciones.sucioProperty().get()) {
            que.add("la aplicación abierta (pestaña Aplicaciones)");
        }
        if (destino.sucioProperty().get()) {
            que.add("el área de aplicación (pestaña Melgas destino)");
        }
        String lista = que.size() == 1 ? que.get(0)
                : String.join(", ", que.subList(0, que.size() - 1)) + " y " + que.get(que.size() - 1);
        return Character.toUpperCase(lista.charAt(0)) + lista.substring(1)
                + (que.size() == 1 ? " tiene" : " tienen") + " cambios sin guardar. ¿Descartarlos?";
    }

    private void descartarSiHayCambios(Runnable accion) {
        if (!hayCambios()) {
            accion.run();
            return;
        }
        DialogosFX.confirmar(tabla, "Cambios sin guardar", textoCambios(), "Descartar", true, () -> {
            if (aplicaciones.sucioProperty().get()) {
                aplicaciones.setPrograma(null);
            }
            if (destino.sucioProperty().get()) {
                destino.descartar();
            }
            accion.run();
        });
    }

    /**
     * Al cerrar la ventana: cambios sin guardar y, como ProgNutUI, aviso si el programa tiene aplicaciones sin área
     * de aplicación (con la opción de ir a Melgas destino).
     */
    void antesDeCerrar(Runnable cerrar) {
        if (hayCambios()) {
            DialogosFX.confirmar(tabla, "Cambios sin guardar", textoCambios(), "Descartar y cerrar", true, () -> {
                sucio.set(false);
                aplicaciones.setPrograma(null);
                destino.mostrar(null, -1);
                revisarAreasYCerrar(cerrar);
            });
            return;
        }
        revisarAreasYCerrar(cerrar);
    }

    private void revisarAreasYCerrar(Runnable cerrar) {
        ProgramaListado p = seleccionado.get();
        if (p == null) {
            cerrar.run();
            return;
        }
        TareaFX.ejecutar(() -> servicio.sinArea(p.id()), sin -> {
            if (sin.isEmpty()) {
                cerrar.run();
                return;
            }
            StringBuilder m = new StringBuilder("El programa tiene ").append(sin.size()).append(sin.size() == 1
                    ? " aplicación sin definir su área de aplicación:\n" : " aplicaciones sin definir su área de "
                    + "aplicación:\n");
            sin.stream().limit(12).forEach(a -> m.append("\n•  ").append(a.descripcion()));
            if (sin.size() > 12) {
                m.append("\n…y ").append(sin.size() - 12).append(" más");
            }
            m.append("\n\nSe definen en la pestaña «Melgas destino». ¿Cerrar de todos modos?");
            DialogosFX.confirmar(tabla, "Áreas de aplicación sin definir", m.toString(), "Cerrar", false, cerrar,
                    () -> pestanas.getSelectionModel().select(tabDestino));
        }, error -> cerrar.run());
    }

    // ------------------------------------------------------------------ guardar

    private void guardar() {
        DatosPrograma d = capturados();
        ProgramaListado antes = seleccionado.get();
        if (antes == null) {
            ejecutar(() -> servicio.crear(opciones.idEmpresa(), d), g -> {
                DialogosFX.notificar(tabla, "Programa registrado");
                sucio.set(false);
                cargar(g.id());
            }, "registrar el programa");
            return;
        }
        boolean cambiaZona = d.idZona() != antes.idZona();
        boolean cambiaDensidad = d.densidad() != antes.densidad();
        if (!cambiaZona && !cambiaDensidad) {
            actualizar(antes, d);
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.usos(antes.id()).aplicaciones(), n -> {
            ocupado.set(false);
            if (n == 0) {
                actualizar(antes, d);
                return;
            }
            ZonaProduccion z = cmbZona.getValue();
            StringBuilder m = new StringBuilder(n == 1 ? "La aplicación del programa tomará:\n"
                    : "Las " + n + " aplicaciones del programa tomarán:\n");
            if (cambiaZona) {
                m.append("\n•  la zona «").append(z == null ? "" : z.region())
                        .append("»: su semáforo se calculará con la banda nueva;");
            }
            if (cambiaDensidad) {
                m.append("\n•  la densidad de ").append(String.format(Locale.of("es", "MX"), "%,d", d.densidad()))
                        .append(" plantas/ha (antes ").append(String.format(Locale.of("es", "MX"), "%,d",
                                antes.densidad())).append("): sus aportes por planta se calcularán con ella;");
            }
            m.append("\n\n¿Guardar el cambio?");
            DialogosFX.confirmar(tabla, cambiaZona && cambiaDensidad ? "Cambiar zona y densidad" : cambiaZona
                    ? "Cambiar la zona de producción" : "Cambiar la densidad de siembra", m.toString(), "Guardar",
                    false, () -> actualizar(antes, d));
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "revisar las aplicaciones del programa", error);
        });
    }

    private void actualizar(ProgramaListado antes, DatosPrograma d) {
        ejecutar(() -> servicio.actualizar(antes, d), g -> {
            int n = g.aplicacionesActualizadas();
            String que = g.zona() && g.densidad() ? " la zona y la densidad nuevas" : g.zona() ? " la zona nueva"
                    : " la densidad nueva";
            DialogosFX.notificar(tabla, n > 0 ? "Programa actualizado · " + n + (n == 1 ? " aplicación tomó"
                    : " aplicaciones tomaron") + que : "Programa actualizado");
            sucio.set(false);
            seleccionado.set(null);   // para que la recarga lo vuelva a mostrar
            cargar(g.id());
        }, "guardar el programa");
    }

    private void clonar() {
        ProgramaListado p = seleccionado.get();
        if (p == null) {
            return;
        }
        DialogosFX.confirmar(tabla, "Clonar programa", "¿Clonar «" + p.titulo() + "» con sus aplicaciones y los "
                + "insumos de cada una?\n\nLa copia se llamará «Clon_" + p.nombre() + "»; no se copia lo de campo "
                + "(lotes, melgas destino, actividades).", "Clonar", false,
                () -> descartarSiHayCambios(() -> ejecutar(() -> servicio.clonar(p.id()), id -> {
                    DialogosFX.notificar(tabla, "Programa clonado");
                    sucio.set(false);
                    seleccionado.set(null);
                    cargar(id);
                }, "clonar el programa")));
    }

    private void eliminar() {
        ProgramaListado p = seleccionado.get();
        if (p == null) {
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.usos(p.id()), u -> {
            ocupado.set(false);
            String msg = "¿Eliminar «" + p.titulo() + "»" + (u.aplicaciones() == 0 ? "?" : " con sus "
                    + u.aplicaciones() + (u.aplicaciones() == 1 ? " aplicación?" : " aplicaciones?"))
                    + "\n\nNo se puede deshacer.";
            if (u.enUso()) {
                DialogosFX.avisar(tabla, "Eliminar programa", ProgramasServicio.motivoEnUso(u));
                return;
            }
            DialogosFX.confirmar(tabla, "Eliminar programa", msg, "Eliminar", true,
                    () -> ejecutar(() -> { servicio.eliminar(p.id()); return 0; }, x -> {
                        DialogosFX.notificar(tabla, "Programa eliminado");
                        sucio.set(false);
                        seleccionado.set(null);
                        cargar(0);
                    }, "eliminar el programa"));
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "revisar dónde se usa el programa", error);
        });
    }

    // ------------------------------------------------------------------ plantilla

    private void desdePlantilla() {
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.plantillas(1), servicio.zonas(1)}, r -> {
            ocupado.set(false);
            @SuppressWarnings("unchecked")
            List<PlantillaProtocolo> plantillas = (List<PlantillaProtocolo>) r[0];
            @SuppressWarnings("unchecked")
            List<ZonaProduccion> zonas = (List<ZonaProduccion>) r[1];
            if (plantillas.isEmpty()) {
                DialogosFX.avisar(tabla, "Plantillas", "No hay plantillas registradas. Créelas en Menú → Plantillas de "
                        + "protocolos.");
                return;
            }
            ComboBox<PlantillaProtocolo> cmbPlantilla = new ComboBox<>();
            cmbPlantilla.getItems().setAll(plantillas);
            cmbPlantilla.setValue(plantillas.get(0));
            TextField nombre = new TextField();
            FormatosFX.aplicar(nombre, FormatosFX.texto(80, true));
            nombre.setPromptText("Nombre del lote o programa");
            ComboBox<ZonaProduccion> cmbZ = new ComboBox<>();
            cmbZ.getItems().setAll(zonas);
            cmbZ.setPromptText("Zona de producción (banda del semáforo)");
            DatePicker siembra = new DatePicker(LocalDate.now());
            GridPane g = rejilla();
            fila(g, 0, "Plantilla", cmbPlantilla);
            fila(g, 1, "Nombre", nombre);
            fila(g, 2, "Zona", cmbZ);
            fila(g, 3, "Siembra", siembra);
            g.getColumnConstraints().setAll(new ColumnConstraints(), crece());
            BooleanBinding listo = Bindings.createBooleanBinding(() -> cmbPlantilla.getValue() != null
                    && !nombre.getText().isBlank() && cmbZ.getValue() != null && siembra.getValue() != null,
                    cmbPlantilla.valueProperty(), nombre.textProperty(), cmbZ.valueProperty(), siembra.valueProperty());
            DialogosFX.formulario(tabla, "Nuevo programa desde plantilla", g, "Generar", listo, () -> {
                int idP = cmbPlantilla.getValue().id();
                String nom = nombre.getText().trim().replaceAll("\\s+", " ");
                int idZ = cmbZ.getValue().id();
                LocalDate fecha = siembra.getValue();
                ejecutar(() -> {
                    int id = opciones.desdePlantilla().generar(idP, nom, fecha, idZ);
                    if (id <= 0) {
                        throw new ErrorNegocio("No se pudo generar el programa desde la plantilla.");
                    }
                    return id;
                }, id -> {
                    DialogosFX.notificar(tabla, "Programa generado: el calendario de aplicaciones quedó proyectado");
                    sucio.set(false);
                    seleccionado.set(null);
                    cargar(id);
                }, "generar el programa desde la plantilla");
            });
            Platform.runLater(nombre::requestFocus);
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar las plantillas", error);
        });
    }

    // ------------------------------------------------------------------ anfitrión

    private void reporte(int indice) {
        ProgramaListado p = seleccionado.get();
        if (p == null) {
            return;
        }
        var pedido = new OpcionesProgramas.ReportePrograma(indice, p.id(), p.nombre(), p.variedad(), p.ciclo(),
                p.densidad());
        enSwing(w -> opciones.reporte().accept(w, pedido));
    }

    /** «Aplicaciones…»: selector global de aplicaciones de la empresa para imprimirlas juntas. */
    @FXML
    private void aplicacionesReporte() {
        ProgramaListado p = seleccionado.get();
        int idPrograma = p == null ? 0 : p.id();
        enSwing(w -> SelectorAplicacionesReporteFX.abrir(w, opciones.idEmpresa(), idPrograma, opciones.impresion()));
    }

    private void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
        ocupado.set(true);
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(false);
            alTerminar.accept(r);
        }, error -> {
            ocupado.set(false);
            if (error instanceof ErrorNegocio n) {
                DialogosFX.avisar(tabla, "Programas de nutrición", n.getMessage());
            } else {
                DialogosFX.fallo(tabla, accion, error);
            }
        });
    }
}
