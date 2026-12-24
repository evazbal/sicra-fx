package mx.sicra.fx.visor;

import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.ToolBar;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.stage.FileChooser;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.MarcoFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Visor de PDF de SiCRA en JavaFX (sustituye a PDFVisorOptimizado; ese queda de respaldo). Ventana independiente
 * ({@link MarcoFX}) con miniaturas, desplazamiento continuo con dibujo diferido de las páginas visibles, zoom (menú,
 * botones, Ctrl+rueda sobre el punto, Ctrl +/−), ajuste al ancho y a la ventana, rotación de la vista por página, ir
 * a la página, búsqueda sin acentos con resaltado, guardar e imprimir con rangos de páginas, página a PNG, copiar la
 * página (Ctrl+C), correo y Telegram (anfitrión) y guardar/eliminar en la BD (enganches).
 *
 * <p>Las operaciones sobre el documento (rangos, extracción, rotación, búsqueda, impresión) son las implementaciones
 * únicas de {@link DocumentoPdf}, {@link BusquedaPdf} e {@link ImpresionPdf}, compartidas con el visor Swing.</p>
 */
public final class VisorPdfFX {

    /** 100 % = tamaño real en pantalla: 1 punto (1/72") = 96/72 píxeles. */
    private static final double K = 96.0 / 72.0;
    private static final double MARGEN = 16;
    private static final double SEPARACION = 14;
    private static final double ZOOM_MIN = 0.1;
    private static final double ZOOM_MAX = 5.0;
    /** Lado máximo de la imagen de una página (memoria). */
    private static final double LADO_MAX_PX = 7000;
    /** Fondo del área del documento: un tono más profundo que el panel del tema (lo define TemaFX). */
    private static final String FONDO = "-fx-background-color: -sicra-fondo-documento;";

    // Referencias FUERTES a los loggers de PDFBox: java.util.logging solo guarda débiles y el nivel OFF se perdería.
    private static final Logger LOG_PDFBOX = Logger.getLogger("org.apache.pdfbox");
    private static final Logger LOG_FONTBOX = Logger.getLogger("org.apache.fontbox");

    static {
        for (Logger lg : new Logger[]{LOG_PDFBOX, LOG_FONTBOX}) {
            lg.setLevel(Level.OFF);
            lg.setUseParentHandlers(false);
        }
    }

    // Geometría recordada en la sesión (como el visor anterior).
    private static java.awt.Rectangle ultimaGeometria;
    private static boolean ultimoMaximizado;
    private static double ultimoDivisor = 0.14;

    private enum Ajuste { ANCHO, PAGINA, LIBRE }

    // ------------------------------------------------------------------ apertura

    /**
     * Abre el documento en una ventana nueva, sin bloquear. Se llama desde el hilo de Swing.
     *
     * @param pdf      bytes del PDF (null = ventana vacía con «Abrir…» y el mensaje sin documento)
     * @param alFallar si JavaFX no pudo construir la pantalla (el llamador abre el visor Swing); en el hilo de Swing
     */
    public static void abrir(Window origen, TemaVisual tema, byte[] pdf, String nombre, OpcionesVisor opciones,
            Consumer<Throwable> alFallar) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        OpcionesVisor op = opciones == null ? OpcionesVisor.de(null, null) : opciones;
        MarcoFX marco = new MarcoFX(op.titulo());
        if (origen != null && !origen.getIconImages().isEmpty()) {
            marco.setIconImages(origen.getIconImages());
        }
        VisorPdfFX[] visor = new VisorPdfFX[1];
        marco.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                recordarGeometria(marco, visor[0]);
            }

            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (visor[0] != null) {
                    visor[0].liberar();
                }
            }
        });
        marco.mostrar(() -> {
            visor[0] = new VisorPdfFX(marco, op);
            if (pdf != null) {
                visor[0].cargar(pdf, nombre);
            }
            return visor[0].raiz;
        }, () -> aplicarGeometria(marco, origen), alFallar);
    }

    /** Abre un archivo PDF del disco (lo lee aquí; es local). */
    public static void abrirArchivo(Window origen, TemaVisual tema, File archivo, OpcionesVisor opciones,
            Consumer<Throwable> alFallar) throws IOException {
        abrir(origen, tema, Files.readAllBytes(archivo.toPath()), archivo.getName(), opciones, alFallar);
    }

    private static void aplicarGeometria(MarcoFX marco, Window origen) {
        try {
            if (ultimoMaximizado) {
                marco.setSize(1100, 800);
                marco.setLocationRelativeTo(origen);
                marco.setExtendedState(marco.getExtendedState() | java.awt.Frame.MAXIMIZED_BOTH);
                return;
            }
            if (ultimaGeometria != null) {
                java.awt.Rectangle pantalla = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
                if (pantalla.intersects(ultimaGeometria)) {
                    marco.setBounds(ultimaGeometria);
                    return;
                }
            }
        } catch (Exception ignorado) {
            // sin entorno gráfico: tamaño por omisión
        }
        marco.setSize(1100, 800);
        marco.setLocationRelativeTo(origen);
    }

    private static void recordarGeometria(MarcoFX marco, VisorPdfFX visor) {
        try {
            ultimoMaximizado = (marco.getExtendedState() & java.awt.Frame.MAXIMIZED_BOTH) != 0;
            if (!ultimoMaximizado && marco.getWidth() > 200 && marco.getHeight() > 200) {
                ultimaGeometria = marco.getBounds();
            }
            if (visor != null && !visor.division.getDividers().isEmpty()) {
                ultimoDivisor = visor.division.getDividers().get(0).getPosition();
            }
        } catch (Exception ignorado) {
            // no es crítico
        }
    }

    // ------------------------------------------------------------------ estado

    private final MarcoFX marco;
    private final OpcionesVisor opciones;
    final BorderPane raiz = new BorderPane();

    private byte[] pdf;
    private String nombre = "";
    /** Tamaño de cada página en puntos, ya con la rotación PROPIA del PDF (sin la de vista). */
    private final List<double[]> tam = new ArrayList<>();
    /** Rotación de VISTA por página (90/180/270, sentido horario). */
    private final Map<Integer, Integer> rot = new HashMap<>();
    private double zoom = 1;
    /** Al abrir, la primera página completa a la vista (ajustada a la ventana). */
    private Ajuste ajuste = Ajuste.PAGINA;
    private final BooleanProperty hayDocumento = new SimpleBooleanProperty(false);
    private final BooleanProperty enBD;

    // posiciones calculadas (píxeles lógicos, en el contenido)
    private double[] yPag = new double[0];
    private double anchoContenido;
    private double altoContenido;

    // hilos: uno por documento abierto (PDFBox no es seguro entre hilos)
    private final ExecutorService hiloPaginas = hilo("visor-paginas");
    private final ExecutorService hiloMiniaturas = hilo("visor-miniaturas");
    private final ExecutorService hiloTexto = hilo("visor-texto");
    private PDDocument docPaginas;
    private PDFRenderer renderPaginas;
    private PDDocument docMiniaturas;
    private PDFRenderer renderMiniaturas;
    private PDDocument docTexto;
    private final AtomicInteger generacion = new AtomicInteger();
    private final AtomicInteger generacionBusqueda = new AtomicInteger();
    private volatile boolean liberado;

    // vista
    private final Pane contenido = new Pane();
    private final ScrollPane scroll = new ScrollPane();
    private final List<PaginaVista> paginas = new ArrayList<>();
    private final ListView<Integer> miniaturas = new ListView<>();
    private final Map<Integer, Image> imagenesMini = new HashMap<>();
    private final SplitPane division = new SplitPane();
    private final Label lblVacio = new Label();
    private final TextField txtPagina = new TextField();
    private final Label lblTotal = new Label("/ 0");
    private final Label lblEstado = new Label();
    private final MenuButton menuZoom = new MenuButton("100 %");
    private final HBox barraBusqueda = new HBox(6);
    private final TextField txtBuscar = new TextField();
    private final Label lblBusqueda = new Label();
    private final PauseTransition refrescoMini = new PauseTransition(javafx.util.Duration.millis(120));
    private final PauseTransition reajuste = new PauseTransition(javafx.util.Duration.millis(120));
    private List<BusquedaPdf.Coincidencia> coincidencias = List.of();
    private int idxCoincidencia = -1;
    private int paginaActual;
    private boolean sincronizandoMini;

    private VisorPdfFX(MarcoFX marco, OpcionesVisor opciones) {
        this.marco = marco;
        this.opciones = opciones;
        this.enBD = new SimpleBooleanProperty(opciones.existeEnBD());
        construir();
    }

    private static ExecutorService hilo(String nombre) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, nombre);
            t.setDaemon(true);
            return t;
        });
    }

    // ------------------------------------------------------------------ construcción de la vista

    private void construir() {
        raiz.getStyleClass().add("visor-pdf");
        raiz.setPrefSize(1100, 780);

        // barra de herramientas
        Button bAbrir = boton("mdi2f-folder-open-outline", "Abrir archivo PDF", this::abrirArchivo);
        Button bMas = boton("mdi2m-magnify-plus-outline", "Acercar (Ctrl + rueda, Ctrl +)", () -> zoomPaso(true));
        Button bMenos = boton("mdi2m-magnify-minus-outline", "Alejar (Ctrl + rueda, Ctrl −)", () -> zoomPaso(false));
        Button bAncho = boton("mdi2a-arrow-expand-horizontal", "Ajustar al ancho (Ctrl+0)", () -> ajustar(Ajuste.ANCHO));
        Button bPagina = boton("mdi2f-fit-to-page-outline", "Ajustar a la ventana", () -> ajustar(Ajuste.PAGINA));
        Button bRotar = boton("mdi2r-rotate-left", "Rotar la vista de esta página 90° a la izquierda", this::rotar);
        txtPagina.setPrefColumnCount(3);
        txtPagina.setTooltip(new Tooltip("Escriba un número de página y presione Enter"));
        txtPagina.setOnAction(e -> irAPaginaDelCampo());
        Button bBuscar = boton("mdi2m-magnify", "Buscar texto (Ctrl+F · F3 siguiente · Mayús+F3 anterior)",
                this::abrirBusqueda);
        Button bGuardar = boton("mdi2c-content-save-outline", "Guardar el documento en disco", this::guardarEnDisco);
        Button bImprimir = boton("mdi2p-printer-outline", "Imprimir", this::imprimir);
        Button bPng = boton("mdi2f-file-image-outline", "Exportar la página actual a imagen PNG", this::exportarPng);
        Button bCopiar = boton("mdi2c-content-copy", "Copiar la página actual como imagen (Ctrl+C) para pegarla en "
                + "WhatsApp, Telegram o un documento", this::copiarPagina);
        Button bCorreo = boton("mdi2e-email-outline", "Enviar por correo electrónico", this::correo);
        Button bTelegram = boton("mdi2s-send-outline", "Enviar por Telegram", this::telegram);
        Button bGuardarBD = boton("mdi2d-database-arrow-up-outline", "Guardar en la Base de Datos", this::guardarEnBD);
        Button bEliminarBD = boton("mdi2d-database-remove-outline", "Eliminar de la Base de Datos", this::eliminarDeBD);

        for (Node n : List.of(bMas, bMenos, bAncho, bPagina, bRotar, txtPagina, bBuscar, bGuardar, bImprimir, bPng,
                bCopiar, bCorreo, bTelegram, menuZoom)) {
            n.disableProperty().bind(hayDocumento.not());
        }
        boolean envios = opciones.anfitrion() != null;
        bCorreo.setVisible(envios);
        bCorreo.setManaged(envios);
        bTelegram.setVisible(envios);
        bTelegram.setManaged(envios);
        boolean bd = opciones.baseDatos() != null;
        bGuardarBD.setVisible(bd);
        bGuardarBD.setManaged(bd);
        bGuardarBD.disableProperty().bind(hayDocumento.not());
        bEliminarBD.visibleProperty().bind(enBD.and(new SimpleBooleanProperty(bd)));
        bEliminarBD.managedProperty().bind(bEliminarBD.visibleProperty());

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        ToolBar barra = new ToolBar(bAbrir, new Separator(Orientation.VERTICAL), bMas, bMenos, bAncho, bPagina,
                bRotar, new Separator(Orientation.VERTICAL), new Label("Página"), txtPagina, lblTotal, bBuscar,
                espacio, bGuardar, bImprimir, bPng, bCopiar, bCorreo, bTelegram, bGuardarBD, bEliminarBD);

        // barra de búsqueda (oculta hasta Ctrl+F)
        txtBuscar.setPromptText("Buscar en el documento");
        txtBuscar.setPrefColumnCount(24);
        txtBuscar.setOnAction(e -> {
            if (coincidencias.isEmpty() || !txtBuscar.getText().equals(txtBuscar.getUserData())) {
                buscar();
            } else {
                irACoincidencia(idxCoincidencia + 1);
            }
        });
        Button bAnt = boton("mdi2c-chevron-up", "Anterior (Mayús+F3)", () -> irACoincidencia(idxCoincidencia - 1));
        Button bSig = boton("mdi2c-chevron-down", "Siguiente (F3 o Enter)", () -> irACoincidencia(idxCoincidencia + 1));
        Button bCerrarB = boton("mdi2c-close", "Cerrar la búsqueda (Esc)", this::cerrarBusqueda);
        lblBusqueda.getStyleClass().add("text-muted");
        barraBusqueda.getChildren().setAll(new FontIcon("mdi2m-magnify"), txtBuscar, bAnt, bSig, lblBusqueda);
        Region esp2 = new Region();
        HBox.setHgrow(esp2, Priority.ALWAYS);
        barraBusqueda.getChildren().addAll(esp2, bCerrarB);
        barraBusqueda.setAlignment(Pos.CENTER_LEFT);
        barraBusqueda.setPadding(new Insets(4, 8, 4, 8));
        barraBusqueda.setVisible(false);
        barraBusqueda.setManaged(false);
        raiz.setTop(new VBox(barra, barraBusqueda));

        // miniaturas
        miniaturas.setStyle(FONDO);
        miniaturas.setMinWidth(90);
        miniaturas.setCellFactory(l -> new CeldaMiniatura());
        miniaturas.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> {
            if (!sincronizandoMini && b != null && b.intValue() >= 0) {
                irAPagina(b.intValue());
            }
        });
        refrescoMini.setOnFinished(e -> miniaturas.refresh());

        // páginas
        contenido.setStyle(FONDO);
        scroll.setContent(contenido);
        scroll.setPannable(true);
        scroll.setStyle(FONDO + " -fx-background: -sicra-fondo-documento;");
        scroll.vvalueProperty().addListener((o, a, b) -> alDesplazar());
        scroll.hvalueProperty().addListener((o, a, b) -> alDesplazar());
        scroll.viewportBoundsProperty().addListener((o, a, b) -> {
            if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) {
                reajuste.playFromStart();
            }
        });
        reajuste.setOnFinished(e -> alRedimensionar());
        scroll.addEventFilter(ScrollEvent.SCROLL, this::alRueda);
        lblVacio.getStyleClass().add("titulo");
        lblVacio.setStyle("-fx-text-fill: -sicra-texto-documento; -fx-font-size: 18px;");
        StackPane area = new StackPane(scroll, lblVacio);
        lblVacio.visibleProperty().bind(hayDocumento.not());
        lblVacio.setText(opciones.mensajeSinDocumento());

        division.getItems().setAll(miniaturas, area);
        division.setDividerPositions(ultimoDivisor);
        SplitPane.setResizableWithParent(miniaturas, false);
        raiz.setCenter(division);

        // pie: estado y zoom
        for (String[] z : new String[][]{{"Ajustar al ancho", "A"}, {"Ajustar a la ventana", "P"}, {"-", ""},
            {"50 %", "0.5"}, {"75 %", "0.75"}, {"100 %", "1"}, {"125 %", "1.25"}, {"150 %", "1.5"},
            {"200 %", "2"}, {"400 %", "4"}}) {
            if (z[0].equals("-")) {
                menuZoom.getItems().add(new SeparatorMenuItem());
                continue;
            }
            MenuItem it = new MenuItem(z[0]);
            it.setOnAction(e -> {
                switch (z[1]) {
                    case "A" -> ajustar(Ajuste.ANCHO);
                    case "P" -> ajustar(Ajuste.PAGINA);
                    default -> zoomCentrado(Double.parseDouble(z[1]));
                }
            });
            menuZoom.getItems().add(it);
        }
        menuZoom.setTooltip(new Tooltip("Zoom (también Ctrl + rueda, Ctrl + y Ctrl −)"));
        lblEstado.getStyleClass().add("text-muted");
        Region esp3 = new Region();
        HBox.setHgrow(esp3, Priority.ALWAYS);
        HBox pie = new HBox(8, lblEstado, esp3, menuZoom);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(3, 8, 3, 8));
        raiz.setBottom(pie);

        raiz.addEventFilter(KeyEvent.KEY_PRESSED, this::alTeclear);
    }

    private static Button boton(String icono, String ayuda, Runnable accion) {
        Button b = new Button(null, new FontIcon(icono));
        b.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        b.getStyleClass().add("flat");
        b.setTooltip(new Tooltip(ayuda));
        b.setOnAction(e -> accion.run());
        b.setFocusTraversable(false);
        return b;
    }

    // ------------------------------------------------------------------ documento

    /** Carga el PDF (en el hilo de JavaFX: lee tamaños aquí; es rápido). */
    private void cargar(byte[] bytes, String nombreDoc) {
        liberarDocumentos();
        pdf = bytes;
        nombre = nombreDoc == null ? "" : new File(nombreDoc).getName();
        rot.clear();
        tam.clear();
        coincidencias = List.of();
        idxCoincidencia = -1;
        imagenesMini.clear();
        generacion.incrementAndGet();
        try (PDDocument d = Loader.loadPDF(bytes)) {
            for (int i = 0; i < d.getNumberOfPages(); i++) {
                PDRectangle c = d.getPage(i).getCropBox();
                int r = ((d.getPage(i).getRotation() % 360) + 360) % 360;
                tam.add(r == 90 || r == 270 ? new double[]{c.getHeight(), c.getWidth()}
                        : new double[]{c.getWidth(), c.getHeight()});
            }
        } catch (IOException ex) {
            pdf = null;
            hayDocumento.set(false);
            lblVacio.setText("No se pudo abrir el PDF: " + ex.getMessage());
            return;
        }
        hayDocumento.set(!tam.isEmpty());
        lblTotal.setText("/ " + tam.size());
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < tam.size(); i++) {
            idx.add(i);
        }
        miniaturas.getItems().setAll(idx);
        paginas.clear();
        for (int i = 0; i < tam.size(); i++) {
            paginas.add(new PaginaVista(i));
        }
        contenido.getChildren().setAll(paginas);
        lblEstado.setText(nombre + " · " + tam.size() + (tam.size() == 1 ? " página" : " páginas"));
        if (marco != null) {
            marco.titular(opciones.titulo().equals("SiCRA - Visor de PDF") && !nombre.isBlank()
                    ? nombre + " · SiCRA" : opciones.titulo());
        }
        paginaActual = 0;               // un documento nuevo se ajusta a su primera página
        ajuste = Ajuste.PAGINA;
        // el ajuste necesita el tamaño real del área: se hace cuando la escena ya se dibujó
        Platform.runLater(() -> {
            aplicarAjuste();
            scroll.setVvalue(0);
            scroll.setHvalue(0);
            actualizarPaginaActual();
            pedirVisibles();
            scroll.requestFocus();
        });
    }

    /** Cierra los documentos de los hilos de dibujo (en sus hilos). */
    private void liberarDocumentos() {
        generacion.incrementAndGet();
        generacionBusqueda.incrementAndGet();
        hiloPaginas.submit(() -> {
            cerrarSilencioso(docPaginas);
            docPaginas = null;
            renderPaginas = null;
        });
        hiloMiniaturas.submit(() -> {
            cerrarSilencioso(docMiniaturas);
            docMiniaturas = null;
            renderMiniaturas = null;
        });
        hiloTexto.submit(() -> {
            cerrarSilencioso(docTexto);
            docTexto = null;
        });
    }

    /** Al cerrar la ventana. */
    void liberar() {
        liberado = true;
        liberarDocumentos();
        hiloPaginas.shutdown();
        hiloMiniaturas.shutdown();
        hiloTexto.shutdown();
    }

    private static void cerrarSilencioso(PDDocument d) {
        if (d != null) {
            try {
                d.close();
            } catch (IOException ignorado) {
                // nada que hacer
            }
        }
    }

    // ------------------------------------------------------------------ geometría

    private int rotacion(int i) {
        return rot.getOrDefault(i, 0);
    }

    /** Ancho/alto mostrados de la página (puntos), con la rotación de vista. */
    private double anchoPts(int i) {
        return rotacion(i) % 180 == 0 ? tam.get(i)[0] : tam.get(i)[1];
    }

    private double altoPts(int i) {
        return rotacion(i) % 180 == 0 ? tam.get(i)[1] : tam.get(i)[0];
    }

    private double escala() {
        return zoom * K;
    }

    /** Recalcula posiciones y tamaños de todas las páginas para el zoom actual. */
    private void maquetar() {
        double vpW = scroll.getViewportBounds().getWidth();
        double maxW = 0;
        for (int i = 0; i < tam.size(); i++) {
            maxW = Math.max(maxW, anchoPts(i) * escala());
        }
        anchoContenido = Math.max(maxW + 2 * MARGEN, vpW);
        yPag = new double[tam.size()];
        double y = MARGEN;
        for (int i = 0; i < tam.size(); i++) {
            double w = anchoPts(i) * escala();
            double h = altoPts(i) * escala();
            yPag[i] = y;
            PaginaVista p = paginas.get(i);
            p.resizeRelocate(Math.round((anchoContenido - w) / 2), Math.round(y), Math.round(w), Math.round(h));
            p.ajustarImagen(w, h);
            y += h + SEPARACION;
        }
        altoContenido = y - SEPARACION + MARGEN;
        contenido.setMinSize(anchoContenido, altoContenido);
        contenido.setPrefSize(anchoContenido, altoContenido);
        contenido.setMaxSize(anchoContenido, altoContenido);
        menuZoom.setText(Math.round(zoom * 100) + " %");
        redibujarResaltados();
    }

    private double desplazamientoY() {
        double extra = Math.max(0, altoContenido - scroll.getViewportBounds().getHeight());
        return scroll.getVvalue() * extra;
    }

    private double desplazamientoX() {
        double extra = Math.max(0, anchoContenido - scroll.getViewportBounds().getWidth());
        return scroll.getHvalue() * extra;
    }

    private void desplazarA(double x, double y) {
        scroll.layout();
        double extraX = Math.max(0, anchoContenido - scroll.getViewportBounds().getWidth());
        double extraY = Math.max(0, altoContenido - scroll.getViewportBounds().getHeight());
        scroll.setHvalue(extraX <= 0 ? 0 : Math.max(0, Math.min(1, x / extraX)));
        scroll.setVvalue(extraY <= 0 ? 0 : Math.max(0, Math.min(1, y / extraY)));
    }

    /** Página que contiene la línea a un tercio del alto visible. */
    private int paginaEn(double y) {
        for (int i = yPag.length - 1; i >= 0; i--) {
            if (y >= yPag[i] - SEPARACION / 2) {
                return i;
            }
        }
        return 0;
    }

    // ------------------------------------------------------------------ zoom y ajuste

    private void ajustar(Ajuste a) {
        ajuste = a;
        aplicarAjuste();
    }

    private void aplicarAjuste() {
        if (tam.isEmpty()) {
            return;
        }
        double vpW = scroll.getViewportBounds().getWidth();
        double vpH = scroll.getViewportBounds().getHeight();
        if (vpW <= 0 || vpH <= 0) {
            maquetar();
            return;
        }
        int p = Math.max(0, Math.min(paginaActual, tam.size() - 1));
        double nuevo = zoom;
        if (ajuste == Ajuste.ANCHO) {
            double maxW = 0;
            for (int i = 0; i < tam.size(); i++) {
                maxW = Math.max(maxW, anchoPts(i));
            }
            nuevo = (vpW - 2 * MARGEN) / (maxW * K);
        } else if (ajuste == Ajuste.PAGINA) {
            nuevo = Math.min((vpW - 2 * MARGEN) / (anchoPts(p) * K), (vpH - 2 * MARGEN) / (altoPts(p) * K));
        }
        cambiarZoom(nuevo, vpW / 2, ajuste == Ajuste.PAGINA ? -1 : vpH / 3, ajuste == Ajuste.PAGINA ? p : -1);
    }

    private void zoomPaso(boolean acercar) {
        double[] pasos = {0.1, 0.25, 0.33, 0.5, 0.67, 0.75, 0.9, 1, 1.1, 1.25, 1.5, 1.75, 2, 2.5, 3, 4, 5};
        double nuevo = zoom;
        if (acercar) {
            for (double p : pasos) {
                if (p > zoom + 0.001) {
                    nuevo = p;
                    break;
                }
            }
        } else {
            for (int i = pasos.length - 1; i >= 0; i--) {
                if (pasos[i] < zoom - 0.001) {
                    nuevo = pasos[i];
                    break;
                }
            }
        }
        zoomCentrado(nuevo);
    }

    private void zoomCentrado(double nuevo) {
        ajuste = Ajuste.LIBRE;
        cambiarZoom(nuevo, scroll.getViewportBounds().getWidth() / 2, scroll.getViewportBounds().getHeight() / 3, -1);
    }

    /**
     * Cambia el zoom conservando bajo el punto (vx, vy) del área visible el mismo punto del documento. Con
     * {@code paginaArriba} ≥ 0 deja esa página al inicio del área (ajustar a la ventana).
     */
    private void cambiarZoom(double nuevo, double vx, double vy, int paginaArriba) {
        nuevo = Math.max(ZOOM_MIN, Math.min(ZOOM_MAX, nuevo));
        if (tam.isEmpty()) {
            return;
        }
        if (yPag.length != tam.size()) {
            maquetar();   // primera vez: aún no hay posiciones
        }
        // punto del documento bajo el ancla, relativo a su página
        double docY = desplazamientoY() + Math.max(0, vy);
        double docX = desplazamientoX() + vx;
        int p = paginaEn(docY);
        double wAntes = anchoPts(p) * escala();
        double hAntes = altoPts(p) * escala();
        double xAntes = (anchoContenido - wAntes) / 2;
        double rx = wAntes <= 0 ? 0.5 : (docX - xAntes) / wAntes;
        double ry = hAntes <= 0 ? 0 : (docY - yPag[p]) / hAntes;
        boolean cambia = Math.abs(nuevo - zoom) > 1e-6;
        zoom = nuevo;
        generacion.incrementAndGet();
        maquetar();
        if (paginaArriba >= 0) {
            desplazarA(0, yPag[paginaArriba] - MARGEN / 2);
        } else {
            double w = anchoPts(p) * escala();
            double h = altoPts(p) * escala();
            double x = (anchoContenido - w) / 2 + rx * w;
            double y = yPag[p] + ry * h;
            desplazarA(x - vx, y - Math.max(0, vy));
        }
        if (cambia) {
            for (PaginaVista pv : paginas) {
                pv.invalidar();
            }
        }
        pedirVisibles();
    }

    private void alRedimensionar() {
        if (!hayDocumento.get()) {
            return;
        }
        if (ajuste == Ajuste.LIBRE) {
            double y = desplazamientoY();
            maquetar();
            desplazarA(desplazamientoX(), y);
            pedirVisibles();
        } else {
            aplicarAjuste();
        }
    }

    private void alRueda(ScrollEvent e) {
        if (!e.isControlDown() || !hayDocumento.get() || e.getDeltaY() == 0) {
            return;
        }
        e.consume();
        javafx.geometry.Point2D enVista = scroll.lookup(".viewport") == null ? null
                : scroll.lookup(".viewport").sceneToLocal(e.getSceneX(), e.getSceneY());
        double vx = enVista == null ? scroll.getViewportBounds().getWidth() / 2 : enVista.getX();
        double vy = enVista == null ? scroll.getViewportBounds().getHeight() / 3 : enVista.getY();
        ajuste = Ajuste.LIBRE;
        cambiarZoom(zoom * (e.getDeltaY() > 0 ? 1.1 : 1 / 1.1), vx, vy, -1);
    }

    // ------------------------------------------------------------------ desplazamiento y dibujo

    private void alDesplazar() {
        if (!hayDocumento.get()) {
            return;
        }
        actualizarPaginaActual();
        pedirVisibles();
    }

    private void actualizarPaginaActual() {
        double linea = desplazamientoY() + scroll.getViewportBounds().getHeight() / 3;
        int p = paginaEn(linea);
        if (p != paginaActual || !txtPagina.isFocused()) {
            paginaActual = p;
            if (!txtPagina.isFocused()) {
                txtPagina.setText(String.valueOf(p + 1));
            }
            sincronizandoMini = true;
            try {
                miniaturas.getSelectionModel().select(p);
                asegurarMiniaturaVisible(p);
            } finally {
                sincronizandoMini = false;
            }
        }
    }

    private void asegurarMiniaturaVisible(int i) {
        if (miniaturas.lookup(".virtual-flow") instanceof javafx.scene.control.skin.VirtualFlow<?> flujo) {
            var primera = flujo.getFirstVisibleCell();
            var ultima = flujo.getLastVisibleCell();
            if (primera == null || ultima == null || i < primera.getIndex() || i > ultima.getIndex()) {
                miniaturas.scrollTo(Math.max(0, i - 1));
            }
        }
    }

    /** Dibuja las páginas visibles (y una antes y una después); suelta la imagen de las lejanas. */
    private void pedirVisibles() {
        if (yPag.length == 0) {
            return;
        }
        double arriba = desplazamientoY();
        double abajo = arriba + scroll.getViewportBounds().getHeight();
        int primera = -1, ultima = -1;
        for (int i = 0; i < yPag.length; i++) {
            double y0 = yPag[i], y1 = yPag[i] + altoPts(i) * escala();
            if (y1 >= arriba && y0 <= abajo) {
                if (primera < 0) {
                    primera = i;
                }
                ultima = i;
            }
        }
        if (primera < 0) {
            return;
        }
        int desde = Math.max(0, primera - 1), hasta = Math.min(yPag.length - 1, ultima + 1);
        for (int i = desde; i <= hasta; i++) {
            paginas.get(i).pedir();
        }
        for (int i = 0; i < paginas.size(); i++) {
            if (i < desde - 3 || i > hasta + 3) {
                paginas.get(i).soltar();
            }
        }
    }

    private double escalaPantalla() {
        javafx.stage.Window w = raiz.getScene() == null ? null : raiz.getScene().getWindow();
        return w == null ? 1 : Math.max(1, w.getOutputScaleX());
    }

    /** Página como imagen (en el hilo de dibujo de páginas o miniaturas), ya con la rotación de vista. */
    private static BufferedImage dibujar(PDFRenderer r, int i, double escala, int rotacion) throws IOException {
        BufferedImage img = r.renderImage(i, (float) escala, ImageType.RGB);
        return rotacion == 0 ? img : rotar(img, rotacion);
    }

    private static BufferedImage rotar(BufferedImage src, int grados) {
        int g = ((grados % 360) + 360) % 360;
        if (g == 0) {
            return src;
        }
        int w = src.getWidth(), h = src.getHeight();
        boolean cruza = g == 90 || g == 270;
        BufferedImage dst = new BufferedImage(cruza ? h : w, cruza ? w : h, BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D g2 = dst.createGraphics();
        AffineTransform t = new AffineTransform();
        switch (g) {
            case 90 -> {
                t.translate(h, 0);
                t.rotate(Math.PI / 2);
            }
            case 180 -> {
                t.translate(w, h);
                t.rotate(Math.PI);
            }
            default -> {
                t.translate(0, w);
                t.rotate(-Math.PI / 2);
            }
        }
        g2.drawImage(src, t, null);
        g2.dispose();
        return dst;
    }

    /** Una página: hoja blanca con su imagen y la capa de resaltados de la búsqueda. */
    private final class PaginaVista extends StackPane {

        final int i;
        final ImageView img = new ImageView();
        final Pane capa = new Pane();
        double zoomDibujado = -1;
        /**
         * Generación del dibujo en cola (-1 = ninguno). Va por generación y no como «sí/no»: si el zoom se reajusta
         * mientras el dibujo espera, ese dibujo se descarta por viejo y la página debe poder pedirse otra vez (antes
         * quedaba marcada como pedida y en blanco hasta redimensionar la ventana).
         */
        int genPedida = -1;

        PaginaVista(int i) {
            this.i = i;
            setStyle("-fx-background-color: white; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.45), 10, 0, 0, 2);");
            img.setSmooth(true);
            capa.setMouseTransparent(true);
            getChildren().setAll(img, capa);
            setManaged(false);
        }

        void ajustarImagen(double w, double h) {
            img.setFitWidth(w);
            img.setFitHeight(h);
        }

        void invalidar() {
            genPedida = -1;
        }

        void soltar() {
            img.setImage(null);
            zoomDibujado = -1;
            genPedida = -1;
        }

        void pedir() {
            int gen = generacion.get();
            if (genPedida == gen || (img.getImage() != null && Math.abs(zoomDibujado - zoom) < 1e-6)) {
                return;
            }
            genPedida = gen;
            double z = zoom;
            int r = rotacion(i);
            double lado = Math.max(tam.get(i)[0], tam.get(i)[1]);
            double esc = Math.min(z * K * escalaPantalla(), LADO_MAX_PX / lado);
            byte[] bytes = pdf;
            hiloPaginas.submit(() -> {
                if (liberado || gen != generacion.get()) {
                    Platform.runLater(() -> listo(gen));
                    return;
                }
                try {
                    if (docPaginas == null) {
                        docPaginas = Loader.loadPDF(bytes);
                        renderPaginas = new PDFRenderer(docPaginas);
                    }
                    Image fx = SwingFXUtils.toFXImage(dibujar(renderPaginas, i, esc, r), null);
                    Platform.runLater(() -> {
                        if (gen == generacion.get() || img.getImage() == null) {
                            img.setImage(fx);
                            zoomDibujado = z;
                        }
                        listo(gen);
                    });
                } catch (Throwable t) {
                    Platform.runLater(() -> listo(gen));
                }
            });
        }

        /** Terminó (o se descartó) el dibujo de la generación {@code gen}; si quedó viejo, pide el de la actual. */
        private void listo(int gen) {
            if (genPedida == gen) {
                genPedida = -1;
            }
            if (gen != generacion.get() && !liberado && hayDocumento.get()) {
                pedirVisibles();
            }
        }
    }

    // ------------------------------------------------------------------ miniaturas

    private final class CeldaMiniatura extends ListCell<Integer> {

        final ImageView vista = new ImageView();
        final Label numero = new Label();
        final VBox caja = new VBox(4, vista, numero);

        CeldaMiniatura() {
            caja.setAlignment(Pos.CENTER);
            caja.setPadding(new Insets(6));
            vista.setPreserveRatio(true);
            vista.setFitWidth(100);
            numero.setStyle("-fx-text-fill: -sicra-texto-documento;");
            setStyle("-fx-background-color: transparent;");
        }

        @Override
        protected void updateItem(Integer i, boolean vacia) {
            super.updateItem(i, vacia);
            if (vacia || i == null || i >= tam.size()) {
                setGraphic(null);
                return;
            }
            numero.setText(String.valueOf(i + 1));
            Image im = imagenesMini.get(i);
            vista.setImage(im);
            vista.setStyle(isSelected() ? "-fx-effect: dropshadow(gaussian, -color-accent-emphasis, 8, 0.6, 0, 0);"
                    : "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.5), 6, 0, 0, 1);");
            if (im == null) {
                pedirMiniatura(i);
            }
            setGraphic(caja);
        }
    }

    private void pedirMiniatura(int i) {
        if (imagenesMini.containsKey(i)) {
            return;
        }
        imagenesMini.put(i, null);
        byte[] bytes = pdf;
        int r = rotacion(i);
        double esc = 100.0 / Math.max(1, tam.get(i)[0]) * escalaPantalla() * 1.2;
        hiloMiniaturas.submit(() -> {
            if (liberado || bytes != pdf) {
                return;
            }
            try {
                if (docMiniaturas == null) {
                    docMiniaturas = Loader.loadPDF(bytes);
                    renderMiniaturas = new PDFRenderer(docMiniaturas);
                }
                Image fx = SwingFXUtils.toFXImage(dibujar(renderMiniaturas, i, esc, r), null);
                Platform.runLater(() -> {
                    if (bytes == pdf) {
                        imagenesMini.put(i, fx);
                        refrescoMini.playFromStart();
                    }
                });
            } catch (Throwable t) {
                // sin miniatura: la página se sigue viendo
            }
        });
    }

    // ------------------------------------------------------------------ navegación y teclado

    private void irAPagina(int i) {
        if (i < 0 || i >= yPag.length) {
            return;
        }
        desplazarA(desplazamientoX(), yPag[i] - MARGEN / 2);
    }

    private void irAPaginaDelCampo() {
        try {
            int n = Integer.parseInt(txtPagina.getText().trim());
            if (n >= 1 && n <= tam.size()) {
                irAPagina(n - 1);
                scroll.requestFocus();
                return;
            }
        } catch (NumberFormatException ignorado) {
            // aviso abajo
        }
        DialogosFX.notificar(scroll, "Escriba una página entre 1 y " + tam.size());
        txtPagina.setText(String.valueOf(paginaActual + 1));
    }

    private void alTeclear(KeyEvent e) {
        if (!hayDocumento.get()) {
            return;
        }
        boolean ctrl = e.isShortcutDown();
        KeyCode c = e.getCode();
        if (ctrl && c == KeyCode.F) {
            abrirBusqueda();
        } else if (c == KeyCode.F3) {
            if (coincidencias.isEmpty()) {
                abrirBusqueda();
            } else {
                irACoincidencia(idxCoincidencia + (e.isShiftDown() ? -1 : 1));
            }
        } else if (c == KeyCode.ESCAPE && barraBusqueda.isVisible()) {
            cerrarBusqueda();
        } else if (ctrl && c == KeyCode.C && !(e.getTarget() instanceof TextField)) {
            copiarPagina();
        } else if (ctrl && (c == KeyCode.PLUS || c == KeyCode.ADD || c == KeyCode.EQUALS)) {
            zoomPaso(true);
        } else if (ctrl && (c == KeyCode.MINUS || c == KeyCode.SUBTRACT)) {
            zoomPaso(false);
        } else if (ctrl && (c == KeyCode.DIGIT0 || c == KeyCode.NUMPAD0)) {
            ajustar(Ajuste.ANCHO);
        } else if (ctrl && c == KeyCode.HOME) {
            irAPagina(0);
        } else if (ctrl && c == KeyCode.END) {
            irAPagina(tam.size() - 1);
        } else if (c == KeyCode.PAGE_DOWN && !(e.getTarget() instanceof TextField)) {
            irAPagina(Math.min(tam.size() - 1, paginaActual + 1));
        } else if (c == KeyCode.PAGE_UP && !(e.getTarget() instanceof TextField)) {
            irAPagina(Math.max(0, paginaActual - 1));
        } else {
            return;
        }
        e.consume();
    }

    private void rotar() {
        int p = paginaActual;
        int nueva = (rotacion(p) + 270) % 360;
        if (nueva == 0) {
            rot.remove(p);
        } else {
            rot.put(p, nueva);
        }
        paginas.get(p).soltar();
        imagenesMini.remove(p);
        double y = desplazamientoY();
        maquetar();
        desplazarA(desplazamientoX(), Math.min(y, yPag[p] - MARGEN / 2));
        pedirVisibles();
        miniaturas.refresh();
    }

    // ------------------------------------------------------------------ búsqueda

    private void abrirBusqueda() {
        barraBusqueda.setVisible(true);
        barraBusqueda.setManaged(true);
        txtBuscar.requestFocus();
        txtBuscar.selectAll();
    }

    private void cerrarBusqueda() {
        barraBusqueda.setVisible(false);
        barraBusqueda.setManaged(false);
        generacionBusqueda.incrementAndGet();
        coincidencias = List.of();
        idxCoincidencia = -1;
        lblBusqueda.setText("");
        redibujarResaltados();
        scroll.requestFocus();
    }

    private void buscar() {
        String t = txtBuscar.getText() == null ? "" : txtBuscar.getText().trim();
        txtBuscar.setUserData(txtBuscar.getText());
        coincidencias = List.of();
        idxCoincidencia = -1;
        redibujarResaltados();
        if (t.isEmpty() || pdf == null) {
            lblBusqueda.setText("");
            return;
        }
        int gen = generacionBusqueda.incrementAndGet();
        lblBusqueda.setText("Buscando…");
        byte[] bytes = pdf;
        int total = tam.size();
        int desde = paginaActual;
        hiloTexto.submit(() -> {
            List<BusquedaPdf.Coincidencia> encontradas = new ArrayList<>();
            String error = null;
            try {
                if (docTexto == null) {
                    docTexto = Loader.loadPDF(bytes);
                }
                for (int i = 0; i < total; i++) {
                    if (gen != generacionBusqueda.get() || liberado) {
                        return;
                    }
                    encontradas.addAll(BusquedaPdf.enPagina(docTexto, t, i));
                }
            } catch (Exception ex) {
                error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            }
            String err = error;
            Platform.runLater(() -> {
                if (gen != generacionBusqueda.get()) {
                    return;
                }
                coincidencias = encontradas;
                if (err != null) {
                    lblBusqueda.setText("No se pudo leer el texto: " + err);
                } else if (encontradas.isEmpty()) {
                    lblBusqueda.setText("Sin coincidencias");
                } else {
                    int inicial = 0;
                    for (int k = 0; k < encontradas.size(); k++) {
                        if (encontradas.get(k).pagina() >= desde) {
                            inicial = k;
                            break;
                        }
                    }
                    irACoincidencia(inicial);
                }
                redibujarResaltados();
            });
        });
    }

    private void irACoincidencia(int indice) {
        if (coincidencias.isEmpty()) {
            return;
        }
        int n = coincidencias.size();
        idxCoincidencia = ((indice % n) + n) % n;
        BusquedaPdf.Coincidencia c = coincidencias.get(idxCoincidencia);
        lblBusqueda.setText((idxCoincidencia + 1) + " de " + n + " · pág. " + (c.pagina() + 1));
        redibujarResaltados();
        Rectangle2D caja = enHoja(c.pagina(), c.cajas().get(0));
        double y = yPag[c.pagina()] + caja.getY() * escala() - scroll.getViewportBounds().getHeight() / 3;
        double w = anchoPts(c.pagina()) * escala();
        double xPag = (anchoContenido - w) / 2;
        double x = desplazamientoX();
        double vpW = scroll.getViewportBounds().getWidth();
        double cx = xPag + caja.getX() * escala();
        if (cx < x || cx > x + vpW - 40) {
            x = cx - vpW / 4;
        }
        desplazarA(x, y);
    }

    private Rectangle2D enHoja(int pagina, Rectangle2D caja) {
        return BusquedaPdf.enHojaRotada(caja, tam.get(pagina)[0], tam.get(pagina)[1], rotacion(pagina));
    }

    private void redibujarResaltados() {
        for (PaginaVista p : paginas) {
            p.capa.getChildren().clear();
        }
        for (int k = 0; k < coincidencias.size(); k++) {
            BusquedaPdf.Coincidencia c = coincidencias.get(k);
            if (c.pagina() >= paginas.size()) {
                continue;
            }
            boolean actual = k == idxCoincidencia;
            for (Rectangle2D caja : c.cajas()) {
                Rectangle2D r = enHoja(c.pagina(), caja);
                Rectangle marca = new Rectangle((r.getX() - 1) * escala(), (r.getY() - 1) * escala(),
                        (r.getWidth() + 2) * escala(), (r.getHeight() + 2) * escala());
                marca.setStyle(actual ? "-fx-fill: -color-warning-emphasis; -fx-opacity: 0.45;"
                        : "-fx-fill: -color-warning-muted; -fx-opacity: 0.45;");
                paginas.get(c.pagina()).capa.getChildren().add(marca);
            }
        }
    }

    // ------------------------------------------------------------------ salida

    /** Bytes con la rotación de vista aplicada (para guardar, imprimir y enviar como se ve). */
    private byte[] comoSeVe() throws IOException {
        return DocumentoPdf.conRotacion(pdf, new HashMap<>(rot));
    }

    /** Pregunta «Todas» o un rango («1-5, 8-12») y entrega los índices 0-based. */
    private void pedirPaginas(String titulo, Consumer<int[]> alElegir) {
        int total = tam.size();
        ToggleGroup g = new ToggleGroup();
        RadioButton rTodas = new RadioButton("Todas las páginas (" + total + ")");
        RadioButton rRango = new RadioButton("Páginas:");
        rTodas.setToggleGroup(g);
        rRango.setToggleGroup(g);
        rTodas.setSelected(true);
        TextField txt = new TextField();
        txt.setPromptText("1-5, 8-12");
        txt.disableProperty().bind(rRango.selectedProperty().not());
        rRango.selectedProperty().addListener((o, a, b) -> {
            if (b) {
                txt.requestFocus();
            }
        });
        Label ej = new Label("Ejemplos: 1-5, 8-12   ·   3   ·   1,4,9");
        ej.getStyleClass().add("text-muted");
        HBox fila = new HBox(8, rRango, txt);
        fila.setAlignment(Pos.CENTER_LEFT);
        VBox campos = new VBox(10, rTodas, fila, ej);
        var valido = Bindings.createBooleanBinding(() -> rTodas.isSelected() || validos(txt.getText(), total),
                rTodas.selectedProperty(), txt.textProperty());
        DialogosFX.formulario(scroll, titulo + " — páginas", campos, "Continuar", valido, () -> {
            if (rTodas.isSelected()) {
                alElegir.accept(DocumentoPdf.todas(total));
            } else {
                List<Integer> l = DocumentoPdf.parseRangos(txt.getText(), total);
                alElegir.accept(l.stream().mapToInt(x -> x - 1).toArray());
            }
        });
    }

    private static boolean validos(String texto, int total) {
        List<Integer> l = DocumentoPdf.parseRangos(texto, total);
        return l != null && !l.isEmpty();
    }

    private void guardarEnDisco() {
        pedirPaginas("Guardar en disco", sel -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Guardar PDF");
            fc.setInitialFileName(nombre.isBlank() ? "documento.pdf" : nombre);
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivos PDF (*.pdf)", "*.pdf"));
            File f = fc.showSaveDialog(raiz.getScene().getWindow());
            if (f == null) {
                return;
            }
            File destino = f.getName().toLowerCase().endsWith(".pdf") ? f : new File(f.getParentFile(), f.getName() + ".pdf");
            enSegundoPlano(() -> {
                byte[] b = DocumentoPdf.seleccion(comoSeVe(), sel);
                Files.write(destino.toPath(), b);
                return null;
            }, r -> DialogosFX.notificar(scroll, "Guardado en " + destino.getName()
                    + (sel.length == tam.size() ? "" : " (" + sel.length + " página(s))")), "guardar el documento");
        });
    }

    private void imprimir() {
        pedirPaginas("Imprimir", sel -> {
            String trabajo = nombre;
            enSegundoPlano(() -> {
                ImpresionPdf.imprimir(DocumentoPdf.seleccion(comoSeVe(), sel), trabajo);
                return null;
            }, r -> { }, "imprimir");
        });
    }

    private void exportarPng() {
        int p = paginaActual;
        FileChooser fc = new FileChooser();
        fc.setTitle("Exportar página " + (p + 1) + " a PNG");
        String base = nombre.isBlank() ? "pagina" : nombre.replaceAll("(?i)\\.pdf$", "");
        fc.setInitialFileName(base + "_p" + (p + 1) + ".png");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Imagen PNG (*.png)", "*.png"));
        File f = fc.showSaveDialog(raiz.getScene().getWindow());
        if (f == null) {
            return;
        }
        File destino = f.getName().toLowerCase().endsWith(".png") ? f : new File(f.getParentFile(), f.getName() + ".png");
        enSegundoPlano(() -> {
            ImageIO.write(imagenDePagina(p), "png", destino);
            return null;
        }, r -> DialogosFX.notificar(scroll, "Página " + (p + 1) + " exportada a " + destino.getName()),
                "exportar la página");
    }

    /** La página a 200 ppp, con su rotación de vista (PNG y portapapeles). */
    private BufferedImage imagenDePagina(int p) throws IOException {
        try (PDDocument d = Loader.loadPDF(pdf)) {
            return dibujar(new PDFRenderer(d), p, 200.0 / 72.0, rotacion(p));
        }
    }

    private void copiarPagina() {
        if (!hayDocumento.get()) {
            return;
        }
        int p = paginaActual;
        enSegundoPlano(() -> SwingFXUtils.toFXImage(imagenDePagina(p), null), img -> {
            ClipboardContent c = new ClipboardContent();
            c.putImage(img);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(c);
            DialogosFX.notificar(scroll, "Página " + (p + 1) + " copiada · péguela con Ctrl+V");
        }, "copiar la página");
    }

    private void correo() {
        enviar(true);
    }

    private void telegram() {
        enviar(false);
    }

    private void enviar(boolean porCorreo) {
        OpcionesVisor.Anfitrion a = opciones.anfitrion();
        if (a == null) {
            return;
        }
        String n = nombre.isBlank() ? "documento.pdf" : nombre;
        enSegundoPlano(this::comoSeVe, b -> SwingUtilities.invokeLater(() -> {
            if (porCorreo) {
                a.correo(marco, b, n);
            } else {
                a.telegram(marco, b, n);
            }
        }), "preparar el documento");
    }

    private void guardarEnBD() {
        OpcionesVisor.BaseDatos bd = opciones.baseDatos();
        if (bd == null || pdf == null) {
            return;
        }
        Runnable guardar = () -> {
            byte[] b = pdf;
            String n = nombre;
            SwingUtilities.invokeLater(() -> {
                boolean ok = bd.guardar(marco, b, n);
                Platform.runLater(() -> {
                    if (ok) {
                        enBD.set(true);
                    }
                });
            });
        };
        if (enBD.get()) {
            DialogosFX.confirmar(scroll, "Guardar en la Base de Datos",
                    "Ya hay un archivo guardado en la Base de Datos. ¿Desea sustituirlo?", "Sustituir", true, guardar);
        } else {
            guardar.run();
        }
    }

    private void eliminarDeBD() {
        OpcionesVisor.BaseDatos bd = opciones.baseDatos();
        if (bd == null) {
            return;
        }
        DialogosFX.confirmar(scroll, "Eliminar de la Base de Datos",
                "¿Desea eliminar este archivo de la Base de Datos? Esta acción no se puede deshacer.", "Eliminar", true,
                () -> SwingUtilities.invokeLater(() -> {
                    boolean ok = bd.eliminar(marco);
                    Platform.runLater(() -> {
                        if (ok) {
                            enBD.set(false);
                            vaciar();
                        }
                    });
                }));
    }

    /** Deja el visor sin documento, con el mensaje configurado. */
    private void vaciar() {
        liberarDocumentos();
        pdf = null;
        tam.clear();
        rot.clear();
        paginas.clear();
        contenido.getChildren().clear();
        miniaturas.getItems().clear();
        imagenesMini.clear();
        coincidencias = List.of();
        hayDocumento.set(false);
        lblVacio.setText(opciones.mensajeSinDocumento());
        lblEstado.setText("");
        lblTotal.setText("/ 0");
        txtPagina.setText("");
    }

    private void abrirArchivo() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Abrir PDF");
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivos PDF (*.pdf)", "*.pdf", "*.PDF"));
        File f = fc.showOpenDialog(raiz.getScene().getWindow());
        if (f == null) {
            return;
        }
        enSegundoPlano(() -> Files.readAllBytes(f.toPath()), b -> cargar(b, f.getName()), "abrir el archivo");
    }

    // ------------------------------------------------------------------ utilidades

    private interface Trabajo<T> {
        T hacer() throws Exception;
    }

    /** Corre el trabajo fuera del hilo de JavaFX y entrega el resultado en él; si falla, avisa. */
    private <T> void enSegundoPlano(Trabajo<T> trabajo, Consumer<T> ok, String accion) {
        raiz.setCursor(javafx.scene.Cursor.WAIT);
        Thread t = new Thread(() -> {
            try {
                T r = trabajo.hacer();
                Platform.runLater(() -> {
                    raiz.setCursor(null);
                    ok.accept(r);
                });
            } catch (Throwable ex) {
                Platform.runLater(() -> {
                    raiz.setCursor(null);
                    DialogosFX.fallo(scroll, accion, ex);
                });
            }
        }, "visor-trabajo");
        t.setDaemon(true);
        t.start();
    }

    // Combinación usada en la ayuda (documentación del atajo).
    static final KeyCombination COPIAR = KeyCombination.keyCombination("Shortcut+C");

    /** Para pruebas: el visor con un documento, sin ventana (la escena la pone quien prueba). */
    static VisorPdfFX paraPrueba(MarcoFX marco, OpcionesVisor op, byte[] pdf, String nombre) {
        VisorPdfFX v = new VisorPdfFX(marco, op);
        if (pdf != null) {
            v.cargar(pdf, nombre);
        }
        return v;
    }

    Parent raiz() {
        return raiz;
    }

    /** Para pruebas: busca como si se escribiera en la barra y se pulsara Enter. */
    void probarBusqueda(String texto) {
        abrirBusqueda();
        txtBuscar.setText(texto);
        buscar();
    }
}
