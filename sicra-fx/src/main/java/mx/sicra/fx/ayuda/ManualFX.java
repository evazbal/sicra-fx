package mx.sicra.fx.ayuda;

import java.awt.Window;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.web.WebView;
import javax.swing.SwingUtilities;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Manual de Uso embebido en JavaFX (sustituye a interfaces.ManualViewer; ese queda de respaldo). Árbol de temas por
 * capítulo con búsqueda (título, palabras clave y texto), el tema en un {@link WebView}, imprimir, PDF del tema y del
 * manual completo (los arma el anfitrión). Ventana única y no modal; F1 navega en la abierta con {@link #irA}.
 */
public final class ManualFX {

    /** Lo que pone SiCRA: los archivos del manual y los PDF (en el hilo de Swing). */
    public interface Anfitrion {
        /** Abre un archivo del manual ({@code manifiesto.tsv}, {@code Lotes.html}); null si no existe. */
        InputStream recurso(String archivo);

        void pdfTema(Window w, String idTema, String titulo);

        void pdfCompleto(Window w);
    }

    private static volatile ManualFX abierto;

    public static boolean disponible() {
        try {
            Class.forName("javafx.scene.web.WebView");
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** El manual abierto, si lo hay (para que F1 navegue en él en vez de abrir otro). */
    public static ManualFX abierto() {
        ManualFX m = abierto;
        return m != null && m.ventana.isDisplayable() ? m : null;
    }

    /**
     * Abre el manual en {@code idTema} (null = el primero) colgando de {@code duenio}: si quien pide la ayuda es un
     * diálogo modal, el manual tiene que colgar de él para quedar encima y usable. Desde el hilo de Swing.
     */
    public static ManualFX abrir(Window duenio, TemaVisual tema, Anfitrion anfitrion, String idTema) {
        if (!disponible()) {
            throw new IllegalStateException("Este Java no incluye el navegador de JavaFX (javafx.web).");
        }
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        ManualFX previo = abierto();
        if (previo != null) {
            previo.cerrar();
        }
        ManualFX m = new ManualFX(new VentanaFX(duenio, "SiCRA - Manual de Uso", false), anfitrion);
        abierto = m;
        m.ventana.mostrar(() -> m.construir(idTema));
        return m;
    }

    private final VentanaFX ventana;
    private final Anfitrion anfitrion;
    private Manual manual;
    // nodos de JavaFX: se crean en construir(), ya en el hilo de JavaFX (WebView no se puede crear en otro)
    private TreeView<Object> arbol;
    private WebView web;
    private TextField txtBuscar;
    private Manual.Tema temaActual;
    private boolean llenando;

    private ManualFX(VentanaFX ventana, Anfitrion anfitrion) {
        this.ventana = ventana;
        this.anfitrion = anfitrion;
    }

    /** Ventana dueña del manual (para decidir si F1 puede usar el abierto). */
    public Window duenio() {
        return ventana.getOwner();
    }

    /** Navega al tema (null = se queda donde está) y trae el manual al frente. Desde cualquier hilo. */
    public void irA(String idTema) {
        if (idTema != null) {
            Platform.runLater(() -> {
                txtBuscar.setText("");
                seleccionar(idTema);
            });
        }
        SwingUtilities.invokeLater(() -> {
            ventana.toFront();
            ventana.requestFocus();
        });
    }

    public void cerrar() {
        if (abierto == this) {
            abierto = null;
        }
        ventana.cerrar();
    }

    private Parent construir(String idTema) throws Exception {
        manual = Manual.cargar(anfitrion::recurso);
        arbol = new TreeView<>();
        web = new WebView();
        txtBuscar = new TextField();

        txtBuscar.setPromptText("Buscar en el manual (título o texto)");
        txtBuscar.textProperty().addListener((o, a, b) -> llenarArbol(b));
        Label lbl = new Label("Contenido");
        lbl.getStyleClass().add("titulo");
        VBox izq = new VBox(6, lbl, txtBuscar, arbol);
        izq.setPadding(new Insets(8));
        VBox.setVgrow(arbol, Priority.ALWAYS);
        arbol.setShowRoot(false);
        arbol.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (!llenando && b != null && b.getValue() instanceof Manual.Tema t) {
                mostrar(t);
            }
        });

        Button bCompleto = new Button("Manual completo (PDF)", new FontIcon("mdi2f-file-pdf-box"));
        bCompleto.setOnAction(e -> SwingUtilities.invokeLater(() -> anfitrion.pdfCompleto(ventana)));
        bCompleto.setTooltip(new javafx.scene.control.Tooltip(
                "Todo el manual en orden de uso del sistema, en el visor de PDF"));
        Button bTema = new Button("Exportar a PDF", new FontIcon("mdi2f-file-pdf-box"));
        bTema.setOnAction(e -> {
            Manual.Tema t = temaActual;
            if (t != null) {
                SwingUtilities.invokeLater(() -> anfitrion.pdfTema(ventana, t.id(), t.titulo()));
            }
        });
        bTema.setTooltip(new javafx.scene.control.Tooltip("Este tema en el visor de PDF"));
        Button bImprimir = new Button("Imprimir", new FontIcon("mdi2p-printer-outline"));
        bImprimir.setOnAction(e -> imprimir());
        Button bCerrar = new Button("Cerrar");
        bCerrar.setOnAction(e -> cerrar());
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox pie = new HBox(8, esp, bCompleto, bTema, bImprimir, bCerrar);
        pie.setAlignment(Pos.CENTER_RIGHT);
        pie.setPadding(new Insets(8));

        SplitPane division = new SplitPane(izq, web);
        division.setDividerPositions(0.32);
        SplitPane.setResizableWithParent(izq, false);
        BorderPane raiz = new BorderPane(division);
        raiz.setBottom(pie);
        raiz.setPrefSize(980, 740);

        llenarArbol("");
        if (manual.temas().isEmpty()) {
            web.getEngine().loadContent("<html><body><p>No se encontró el manual en esta instalación.</p></body></html>");
        } else {
            seleccionar(idTema != null && manual.tema(idTema) != null ? idTema : manual.temas().get(0).id());
        }
        return raiz;
    }

    private void llenarArbol(String buscado) {
        llenando = true;
        try {
            TreeItem<Object> raiz = new TreeItem<>("Manual");
            TreeItem<Object> aSeleccionar = null;
            for (Map.Entry<String, List<Manual.Tema>> g : manual.buscar(buscado).entrySet()) {
                TreeItem<Object> grupo = new TreeItem<>(g.getKey());
                grupo.setExpanded(true);
                for (Manual.Tema t : g.getValue()) {
                    TreeItem<Object> hoja = new TreeItem<>(t);
                    grupo.getChildren().add(hoja);
                    if (t == temaActual) {
                        aSeleccionar = hoja;
                    }
                }
                raiz.getChildren().add(grupo);
            }
            arbol.setRoot(raiz);
            arbol.setCellFactory(v -> new javafx.scene.control.TreeCell<>() {
                @Override
                protected void updateItem(Object o, boolean vacio) {
                    super.updateItem(o, vacio);
                    setText(vacio || o == null ? null : o instanceof Manual.Tema t ? t.titulo() : o.toString());
                    setStyle(!vacio && !(o instanceof Manual.Tema) ? "-fx-font-weight: bold;" : "");
                }
            });
            if (aSeleccionar != null) {
                arbol.getSelectionModel().select(aSeleccionar);
            }
        } finally {
            llenando = false;
        }
    }

    private void seleccionar(String id) {
        for (TreeItem<Object> g : arbol.getRoot().getChildren()) {
            for (TreeItem<Object> h : g.getChildren()) {
                if (h.getValue() instanceof Manual.Tema t && t.id().equals(id)) {
                    arbol.getSelectionModel().select(h);
                    int fila = arbol.getRow(h);
                    arbol.scrollTo(Math.max(0, fila - 3));
                    return;
                }
            }
        }
    }

    private void mostrar(Manual.Tema t) {
        temaActual = t;
        web.getEngine().loadContent(manual.html(t));
    }

    private void imprimir() {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            DialogosFX.avisar(web, "Imprimir", "No hay impresoras disponibles.");
            return;
        }
        if (job.showPrintDialog(web.getScene().getWindow())) {
            web.getEngine().print(job);
            job.endJob();
        }
    }

    /** Para pruebas: la raíz construida sin ventana. */
    static Parent paraPrueba(Anfitrion a, String idTema) throws Exception {
        return new ManualFX(new VentanaFX(null, "prueba", false), a).construir(idTema);
    }
}
