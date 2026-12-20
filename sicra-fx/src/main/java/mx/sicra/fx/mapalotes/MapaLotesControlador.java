package mx.sicra.fx.mapalotes;

import java.util.List;
import java.util.Locale;
import javafx.application.Platform;
import javafx.concurrent.Worker;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.paint.Color;
import javafx.scene.web.WebEngine;
import javafx.scene.web.WebView;
import mx.sicra.core.cultivos.ColorCultivo;
import mx.sicra.core.mapalotes.ConfigSatelite;
import mx.sicra.core.mapalotes.LoteEnMapa;
import mx.sicra.core.mapalotes.MapaLotesServicio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import netscape.javascript.JSObject;

/**
 * Controlador del Mapa de lotes: un {@link WebView} con Leaflet ({@code web/mapa.html}), filtros por cultivo y
 * predio, capas Calles/Satélite y el panel «Sin ubicación». Java habla con la página llamando a {@code SiCRA.*};
 * la página responde por {@link Puente}.
 */
public class MapaLotesControlador {

    @FXML private WebView web;
    @FXML private ComboBox<FiltroMapa> cmbCultivo;
    @FXML private ComboBox<FiltroMapa> cmbPredio;
    @FXML private ToggleButton tgCalles;
    @FXML private ToggleButton tgSatelite;
    @FXML private Button btnLlave;
    @FXML private Button btnActualizar;
    @FXML private Button btnPdf;
    @FXML private Label lblResumen;
    @FXML private HBox leyenda;
    @FXML private VBox panelSinUbicacion;
    @FXML private Label lblSinUbicacion;
    @FXML private ListView<LoteEnMapa> lstSinUbicacion;
    @FXML private Button btnUbicar;
    @FXML private Label lblAyuda;

    private final MapaLotesModelo modelo = new MapaLotesModelo();
    private final javafx.beans.property.BooleanProperty capturando = new javafx.beans.property.SimpleBooleanProperty();
    /** Referencia FUERTE: la página solo guarda una débil y el puente se perdería con el recolector. */
    private final Puente puente = new Puente();
    private MapaLotesServicio servicio;
    private OpcionesMapaLotes opciones;
    private boolean mapaListo;
    private boolean primeraCarga = true;
    private boolean ajustandoFiltros;

    /** Llamar justo después de cargar el FXML. */
    void configurar(OpcionesMapaLotes op) {
        this.opciones = op;
        this.servicio = new MapaLotesServicio().alGuardar(op.alGuardarUbicacion());
        btnLlave.setVisible(op.puedeConfigurarLlave());
        btnLlave.setManaged(op.puedeConfigurarLlave());
        btnPdf.setVisible(op.exportarPdf() != null);
        btnPdf.setManaged(op.exportarPdf() != null);
        btnUbicar.setVisible(op.puedeUbicar());
        btnUbicar.setManaged(op.puedeUbicar());
        lblAyuda.setText(op.puedeUbicar()
                ? "Elija un lote y pulse «Ubicar en el mapa». Para corregir uno, arrastre su pin."
                : "Pida a quien administra SiCRA que los ubique (requiere permiso de Lotes).");

        WebEngine motor = web.getEngine();
        motor.setUserAgent(motor.getUserAgent() + " SiCRA-Escritorio");
        motor.getLoadWorker().stateProperty().addListener((o, antes, estado) -> {
            if (estado == Worker.State.SUCCEEDED) {
                JSObject ventana = (JSObject) motor.executeScript("window");
                ventana.setMember("java", puente);
                mapaListo = true;
                String calles = ProtocoloMosaicos.disponible() ? ProtocoloMosaicos.URL_CALLES : null;
                js("SiCRA.iniciar(" + op.puedeUbicar() + ", " + MapaLotesModelo.texto(calles) + ")");
                cargar(op.idLoteResaltar());
            } else if (estado == Worker.State.FAILED) {
                DialogosFX.fallo(web, "abrir el mapa", motor.getLoadWorker().getException());
            }
        });
        motor.load(MapaLotesControlador.class.getResource("web/mapa.html").toExternalForm());
    }

    @FXML
    private void initialize() {
        ToggleGroup capas = new ToggleGroup();
        tgCalles.setToggleGroup(capas);
        tgSatelite.setToggleGroup(capas);
        tgCalles.setSelected(true);
        capas.selectedToggleProperty().addListener((o, antes, t) -> {
            if (t == null) {
                antes.setSelected(true);                // siempre una capa elegida
            } else {
                js("SiCRA.capa('" + (t == tgSatelite ? "SATELITE" : "CALLES") + "')");
            }
        });
        tgSatelite.setDisable(true);
        Tooltip.install(tgSatelite, new Tooltip("Requiere la llave de imagen satelital (la captura un administrador)."));

        cmbCultivo.valueProperty().bindBidirectional(modelo.cultivoProperty());
        cmbPredio.valueProperty().bindBidirectional(modelo.predioProperty());
        modelo.cultivoProperty().addListener((o, a, c) -> {
            if (!ajustandoFiltros) {
                ajustandoFiltros = true;
                cmbPredio.getItems().setAll(modelo.opcionesPredio());
                modelo.predioProperty().set(MapaLotesModelo.TODOS_PREDIOS);
                ajustandoFiltros = false;
                refrescar(true);
            }
        });
        modelo.predioProperty().addListener((o, a, p) -> {
            if (!ajustandoFiltros) {
                refrescar(true);
            }
        });

        lstSinUbicacion.setCellFactory(l -> new ListCell<>() {
            {
                // Dos renglones (lote y ciclo / predio) y sin barra horizontal: el ancho es el de la lista.
                setWrapText(true);
                prefWidthProperty().bind(l.widthProperty().subtract(18));
                setMaxWidth(Region.USE_PREF_SIZE);
            }

            @Override
            protected void updateItem(LoteEnMapa lt, boolean vacio) {
                super.updateItem(lt, vacio);
                if (vacio || lt == null) {
                    setText(null);
                    setGraphic(null);
                    setTooltip(null);
                } else {
                    setText(lt.etiqueta() + "\n" + lt.predio() + " · " + lt.cultivo());
                    setGraphic(punto(lt.cultivo()));
                    setTooltip(new Tooltip(lt.nombreCompleto()));
                }
            }
        });
        lstSinUbicacion.setPlaceholder(new Label("Todos los lotes están ubicados"));
        btnUbicar.disableProperty().bind(lstSinUbicacion.getSelectionModel().selectedItemProperty().isNull()
                .or(modelo.ocupadoProperty()));
        btnActualizar.disableProperty().bind(modelo.ocupadoProperty());
        btnPdf.disableProperty().bind(modelo.ocupadoProperty().or(capturando));
    }

    // ------------------------------------------------------------------ datos

    private void cargar(int idResaltar) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.listar(opciones.idEmpresa()), servicio.satelite()}, r -> {
            modelo.ocupadoProperty().set(false);
            @SuppressWarnings("unchecked") List<LoteEnMapa> lotes = (List<LoteEnMapa>) r[0];
            ConfigSatelite sat = (ConfigSatelite) r[1];
            modelo.todos().setAll(lotes);
            ponerSatelite(sat);
            reponerFiltros();
            refrescar(primeraCarga);
            primeraCarga = false;
            if (idResaltar > 0) {
                resaltar(idResaltar);
            }
        }, error -> {
            modelo.ocupadoProperty().set(false);
            DialogosFX.fallo(web, "cargar los lotes", error);
        });
    }

    private void ponerSatelite(ConfigSatelite sat) {
        // La url lleva la llave: va a la página, nunca a bitácoras ni mensajes.
        js("SiCRA.satelite(" + MapaLotesModelo.texto(sat.urlConLlave()) + ")");
        tgSatelite.setDisable(!sat.disponible());
        if (!sat.disponible() && tgSatelite.isSelected()) {
            tgCalles.setSelected(true);
        }
    }

    /** Recalcula las opciones de los filtros conservando lo elegido si sigue existiendo. */
    private void reponerFiltros() {
        ajustandoFiltros = true;
        FiltroMapa c = modelo.cultivoProperty().get(), p = modelo.predioProperty().get();
        cmbCultivo.getItems().setAll(modelo.opcionesCultivo());
        modelo.cultivoProperty().set(cmbCultivo.getItems().contains(c) ? c : MapaLotesModelo.TODOS_CULTIVOS);
        cmbPredio.getItems().setAll(modelo.opcionesPredio());
        modelo.predioProperty().set(cmbPredio.getItems().contains(p) ? p : MapaLotesModelo.TODOS_PREDIOS);
        ajustandoFiltros = false;
    }

    private void refrescar(boolean encuadrar) {
        js("SiCRA.cargar(" + MapaLotesModelo.json(modelo.ubicadosVisibles()) + ", " + encuadrar + ")");
        List<LoteEnMapa> sin = modelo.sinUbicacionVisibles();
        lstSinUbicacion.getItems().setAll(sin);
        lblSinUbicacion.setText("Sin ubicación (" + sin.size() + ")");
        lblResumen.setText(modelo.resumen());
        leyenda.getChildren().clear();
        for (MapaLotesModelo.Leyenda l : modelo.leyenda()) {
            Label e = new Label(l.cultivo() + " (" + l.lotes() + ")", punto(l.cultivo()));
            e.getStyleClass().add("text-muted");
            leyenda.getChildren().add(e);
        }
    }

    private void resaltar(int idLote) {
        LoteEnMapa l = modelo.buscar(idLote);
        if (l == null) {
            DialogosFX.informar(web, "Mapa de lotes", "El lote ya no está activo.");
        } else if (!l.ubicado()) {
            lstSinUbicacion.getSelectionModel().select(l);
            lstSinUbicacion.scrollTo(l);
            DialogosFX.informar(web, "Lote sin ubicación", l.nombreCompleto() + " aún no tiene ubicación."
                    + (opciones.puedeUbicar() ? " Pulse «Ubicar en el mapa» y haga clic donde está." : ""));
        } else {
            if (!modelo.pasaFiltros(l)) {
                modelo.cultivoProperty().set(MapaLotesModelo.TODOS_CULTIVOS);
            }
            js("SiCRA.resaltar(" + idLote + ")");
        }
    }

    // ------------------------------------------------------------------ acciones

    @FXML
    private void actualizar() {
        cargar(0);
    }

    @FXML
    private void ubicar() {
        LoteEnMapa l = lstSinUbicacion.getSelectionModel().getSelectedItem();
        if (l != null && opciones.puedeUbicar()) {
            js("SiCRA.modoUbicar(" + l.idLote() + ", " + MapaLotesModelo.texto(l.etiqueta()) + ")");
            web.requestFocus();
        }
    }

    @FXML
    private void configurarLlave() {
        PasswordField txt = new PasswordField();
        txt.setPromptText("Pegue aquí la llave (API key)");
        Label explicacion = new Label("La imagen satelital es de Esri. Cree una cuenta gratuita de ArcGIS Location "
                + "Platform (developers.arcgis.com), genere una llave (API key) con permiso de «basemaps» y péguela "
                + "aquí. Se guarda cifrada. Deje el campo vacío para quitar la llave.");
        explicacion.setWrapText(true);
        explicacion.setMinHeight(Region.USE_PREF_SIZE);
        VBox campos = new VBox(10, explicacion, txt);
        DialogosFX.formulario(web, "Llave de imagen satelital", campos, "Guardar",
                new javafx.beans.property.SimpleBooleanProperty(true), () -> {
                    String llave = txt.getText();
                    TareaFX.ejecutar(() -> servicio.guardarLlaveSatelite(llave) ? servicio.satelite() : null, sat -> {
                        if (sat == null) {
                            ponerSatelite(ConfigSatelite.SIN_LLAVE);
                            DialogosFX.notificar(web, "Llave satelital quitada");
                        } else {
                            ponerSatelite(sat);
                            tgSatelite.setSelected(true);
                            DialogosFX.notificar(web, "Llave satelital guardada");
                        }
                    }, error -> DialogosFX.fallo(web, "guardar la llave", error));
                });
        Platform.runLater(txt::requestFocus);
    }

    /**
     * Botón «PDF»: espera a que el mapa termine de pintar (hasta ~8 s), lo captura sin botones de zoom y lo
     * entrega a la aplicación para armar el PDF.
     */
    @FXML
    private void exportarPdf() {
        if (!mapaListo || opciones.exportarPdf() == null) {
            return;
        }
        capturando.set(true);
        js("SiCRA.captura(true)");
        esperarMosaicos(0);
    }

    private void esperarMosaicos(int intento) {
        Object p = js("SiCRA.mosaicosPendientes()");
        int pendientes = p instanceof Number n ? n.intValue() : 0;
        if (pendientes > 0 && intento < 32) {
            javafx.animation.PauseTransition t = new javafx.animation.PauseTransition(javafx.util.Duration.millis(250));
            t.setOnFinished(e -> esperarMosaicos(intento + 1));
            t.play();
            return;
        }
        // Un respiro para que WebView pinte lo último que cargó.
        javafx.animation.PauseTransition t = new javafx.animation.PauseTransition(javafx.util.Duration.millis(300));
        t.setOnFinished(e -> capturar(pendientes));
        t.play();
    }

    private void capturar(int faltantes) {
        try {
            javafx.scene.SnapshotParameters sp = new javafx.scene.SnapshotParameters();
            double escala = Math.max(2, web.getScene().getWindow().getOutputScaleX());
            sp.setTransform(javafx.scene.transform.Transform.scale(escala, escala));
            javafx.scene.image.WritableImage img = web.snapshot(sp, null);
            java.awt.image.BufferedImage bi = javafx.embed.swing.SwingFXUtils.fromFXImage(img, null);
            boolean satelite = tgSatelite.isSelected();
            List<CapturaMapa.ElementoLeyenda> ley = modelo.leyenda().stream().map(l -> {
                Color c = Color.web(l.color());
                return new CapturaMapa.ElementoLeyenda(l.cultivo(), new java.awt.Color((float) c.getRed(),
                        (float) c.getGreen(), (float) c.getBlue()), l.lotes());
            }).toList();
            CapturaMapa cap = new CapturaMapa(bi, opciones.empresa(), String.valueOf(modelo.cultivoProperty().get()),
                    String.valueOf(modelo.predioProperty().get()), satelite ? "Satélite" : "Calles", modelo.resumen(),
                    ley, satelite ? "Imagen: Powered by Esri · Esri, Maxar, Earthstar Geographics"
                            : "Mapa: © colaboradores de OpenStreetMap",
                    java.time.LocalDateTime.now());
            VentanaFX.de(web).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(
                    () -> opciones.exportarPdf().accept(v, cap)));
            if (faltantes > 0) {
                DialogosFX.notificar(web, "PDF generado; " + faltantes + " cuadros del mapa no alcanzaron a cargar");
            }
        } catch (RuntimeException e) {
            DialogosFX.fallo(web, "generar el PDF del mapa", e);
        } finally {
            js("SiCRA.captura(false)");
            capturando.set(false);
        }
    }

    private void confirmarUbicacion(int idLote, double lat, double lon, boolean moviendo) {
        LoteEnMapa l = modelo.buscar(idLote);
        if (l == null || !opciones.puedeUbicar()) {
            js("SiCRA.regresar(" + idLote + ")");
            return;
        }
        String donde = String.format(Locale.ROOT, "%.6f, %.6f", lat, lon);
        DialogosFX.confirmar(web, moviendo ? "Mover lote" : "Ubicar lote",
                (moviendo ? "¿Mover " : "¿Ubicar ") + l.nombreCompleto() + " en " + donde + "?",
                "Guardar ubicación", false, () -> guardar(idLote, lat, lon),
                () -> js("SiCRA.regresar(" + idLote + ")"));
    }

    private void guardar(int idLote, double lat, double lon) {
        modelo.ocupadoProperty().set(true);
        TareaFX.ejecutar(() -> servicio.fijarUbicacion(idLote, lat, lon), l -> {
            DialogosFX.notificar(web, "Ubicación de " + l.etiqueta() + " guardada");
            cargar(idLote);
        }, error -> {
            modelo.ocupadoProperty().set(false);
            js("SiCRA.regresar(" + idLote + ")");
            DialogosFX.fallo(web, "guardar la ubicación", error);
        });
    }

    private void verCroquis(int idLote) {
        LoteEnMapa l = modelo.buscar(idLote);
        if (l == null || !l.tieneCroquis() || opciones.verCroquis() == null) {
            return;
        }
        VentanaFX.de(web).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(
                () -> opciones.verCroquis().accept(v, idLote)));
    }

    // ------------------------------------------------------------------ apoyo

    private Object js(String codigo) {
        return mapaListo ? web.getEngine().executeScript(codigo) : null;
    }

    private static Circle punto(String cultivo) {
        Circle c = new Circle(5, Color.hsb(ColorCultivo.grados(cultivo), 0.55, 0.50));
        c.setStroke(Color.WHITE);
        return c;
    }

    /**
     * Lo que la página llama ({@code java.*}). Público para que WebView lo vea; llega en el hilo de JavaFX y se
     * encola para no abrir diálogos dentro del evento de JavaScript.
     */
    public class Puente {

        public void verCroquis(Object id) {
            Platform.runLater(() -> MapaLotesControlador.this.verCroquis(entero(id)));
        }

        public void ubicar(Object id, Object lat, Object lon) {
            Platform.runLater(() -> confirmarUbicacion(entero(id), decimal(lat), decimal(lon), false));
        }

        public void mover(Object id, Object lat, Object lon) {
            Platform.runLater(() -> confirmarUbicacion(entero(id), decimal(lat), decimal(lon), true));
        }

        public void cancelado() {
            // Esc en modo ubicar: nada que deshacer.
        }

        public void error(String texto) {
            System.err.println("Mapa de lotes (JS): " + texto);
        }

        private int entero(Object o) {
            return ((Number) o).intValue();
        }

        private double decimal(Object o) {
            return ((Number) o).doubleValue();
        }
    }
}
