package mx.sicra.fx.tren;

import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.core.tren.AlertaTren;
import mx.sicra.core.tren.Estacion;
import mx.sicra.core.tren.MelgaTren;
import mx.sicra.core.tren.TrenServicio;
import mx.sicra.core.tren.UnidadTiempo;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import mx.sicra.fx.tren.OpcionesTren.Aporte;
import mx.sicra.fx.tren.OpcionesTren.Interpretacion;
import mx.sicra.fx.tren.OpcionesTren.Nutriente;
import mx.sicra.fx.tren.OpcionesTren.Referencia;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Tren de seguimiento del protocolo: una franja por etapa fenológica (las del catálogo de los cultivos presentes) con
 * una ficha por melga activa, su alerta y la congruencia de su aporte nutrimental. El cálculo de etapas y alertas es
 * el del núcleo ({@link TrenServicio}); el aporte, la IA y los reportes los da Swing (el anfitrión).
 */
final class TrenPantalla {

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DIA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String TODOS_PREDIOS = "Todos los predios";
    private static final String TODOS_LOTES = "Todos los lotes";
    private static final double ANCHO_FICHA = 250;

    private final OpcionesTren opciones;
    private final OpcionesTren.Anfitrion anfitrion;
    private final TrenServicio servicio = new TrenServicio(ProveedorConexion.POOL);
    private final BorderPane raiz = new BorderPane();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();

    // datos
    private List<MelgaTren> melgas = List.of();
    private List<Estacion> estaciones = List.of();
    private Map<Integer, Aporte> aportes = Map.of();
    /** Referencia elegida por cultivo (idCultivo → id de la referencia). */
    private final Map<Integer, Integer> referenciaPorCultivo = new HashMap<>();
    private boolean variosCultivos;
    private boolean llenando;

    // filtros
    private final ComboBox<String> cmbPredio = new ComboBox<>();
    private final ComboBox<String> cmbLote = new ComboBox<>();
    private final CheckBox chkAlerta = new CheckBox("Solo con alerta");
    private final TextField txtBuscar = new TextField();
    private final Label lblConteo = new Label();

    // aporte e IA
    private final ComboBox<Referencia> cmbReferencia = new ComboBox<>();
    private final ComboBox<Interpretacion> cmbHistorial = new ComboBox<>();

    private final VBox franjas = new VBox(10);

    TrenPantalla(OpcionesTren opciones) {
        this.opciones = opciones;
        this.anfitrion = opciones.anfitrion();
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1360, 880);
        FontIcon icono = new FontIcon("mdi2t-train");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Tren de seguimiento del protocolo");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("En qué etapa va cada melga activa y si requiere atención, a partir de la siembra, la "
                + "inducción y la cosecha objetivo. Doble clic en una ficha la abre en Predios, lotes y melgas.");
        sub.getStyleClass().add("text-muted");
        sub.setWrapText(true);
        HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
        cabeza.setAlignment(Pos.CENTER_LEFT);

        VBox arriba = new VBox(8, cabeza, barraFiltros());
        if (anfitrion != null) {
            arriba.getChildren().add(barraAporteIA());
        }
        arriba.getChildren().add(leyenda());
        arriba.setPadding(new Insets(0, 0, 8, 0));
        raiz.setTop(arriba);

        franjas.setPadding(new Insets(2, 6, 6, 2));
        ScrollPane scroll = new ScrollPane(franjas);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("edge-to-edge");
        raiz.setCenter(scroll);

        trabajando.ocupadoProperty().bind(ocupado);
        HBox pie = new HBox(trabajando);
        pie.setAlignment(Pos.CENTER_LEFT);
        pie.setPadding(new Insets(6, 0, 0, 0));
        raiz.setBottom(pie);
    }

    private Node barraFiltros() {
        cmbPredio.setPrefWidth(200);
        cmbLote.setPrefWidth(200);
        cmbPredio.valueProperty().addListener((o, a, b) -> {
            if (!llenando) {
                llenarLotes();
                pintar();
            }
        });
        cmbLote.valueProperty().addListener((o, a, b) -> {
            if (!llenando) {
                pintar();
            }
        });
        chkAlerta.selectedProperty().addListener((o, a, b) -> pintar());
        txtBuscar.setPromptText("Buscar lote o melga");
        txtBuscar.setPrefColumnCount(18);
        txtBuscar.textProperty().addListener((o, a, b) -> pintar());
        lblConteo.getStyleClass().add("text-muted");
        Button actualizar = new Button("Actualizar", new FontIcon("mdi2r-refresh"));
        actualizar.setOnAction(e -> cargar());
        actualizar.disableProperty().bind(ocupado);
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox h = new HBox(8, etiqueta("Predio"), cmbPredio, etiqueta("Lote"), cmbLote, chkAlerta, etiqueta("Buscar"),
                txtBuscar, hueco, lblConteo, actualizar);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private Node barraAporteIA() {
        cmbReferencia.setPrefWidth(260);
        cmbReferencia.setTooltip(new Tooltip("Referencia de extracción (BioBalance) contra la que se compara el "
                + "aporte nutrimental de cada melga"));
        cmbReferencia.setConverter(convertidor(r -> (variosCultivos ? r.cultivo() + " · " : "") + r.nombre()
                + (r.predeterminada() ? "  (predet.)" : "")));
        cmbReferencia.valueProperty().addListener((o, a, b) -> {
            if (!llenando && b != null) {
                cambiarReferencia(b);
            }
        });
        Button fijar = new Button("Fijar por defecto", new FontIcon("mdi2p-pin-outline"));
        fijar.setTooltip(new Tooltip("La deja como referencia predeterminada de su cultivo (también la usa la "
                + "interpretación con IA)"));
        fijar.setOnAction(e -> fijarPredeterminada());
        fijar.disableProperty().bind(ocupado.or(cmbReferencia.valueProperty().isNull()));
        Button aporte = new Button("Aporte vs etapa (PDF)", new FontIcon("mdi2f-file-chart-outline"));
        aporte.setTooltip(new Tooltip("Por melga: aporte nutrimental aplicado contra lo esperado a su etapa (no "
                + "consume IA)"));
        aporte.setOnAction(e -> enSwing(w -> anfitrion.aportePdf(w, Map.copyOf(referenciaPorCultivo))));

        cmbHistorial.setPrefWidth(400);
        cmbHistorial.setPromptText("Sin interpretaciones guardadas");
        cmbHistorial.setConverter(convertidor(i -> (i.fecha() == null ? "-" : DIA_HORA.format(i.fecha()))
                + antiguedad(i) + "  ·  " + i.melgas() + " melgas, " + i.enAlerta() + " en alerta"));
        cmbHistorial.setTooltip(new Tooltip("Interpretaciones de IA guardadas. Cada una conserva el estado de las "
                + "melgas del día en que se hizo (su corte), no el de hoy."));
        Button ver = new Button("Ver PDF del corte", new FontIcon("mdi2f-file-pdf-box"));
        ver.setTooltip(new Tooltip("El PDF de la interpretación elegida, con las etapas y alertas de la fecha de ese "
                + "corte (no las de hoy), sin volver a consultar a la IA"));
        ver.disableProperty().bind(cmbHistorial.valueProperty().isNull());
        ver.setOnAction(e -> verCorte(cmbHistorial.getValue()));
        Button copiar = new Button("Copiar", new FontIcon("mdi2c-content-copy"));
        copiar.setTooltip(new Tooltip("Copia el texto de la interpretación elegida al portapapeles"));
        copiar.disableProperty().bind(cmbHistorial.valueProperty().isNull().or(ocupado));
        copiar.setOnAction(e -> copiarInterpretacion());
        Button interpretar = new Button("Interpretar con IA", new FontIcon("mdi2r-robot-outline"));
        interpretar.getStyleClass().add("accent");
        interpretar.disableProperty().bind(ocupado);
        interpretar.setOnAction(e -> interpretar());
        Button verif = new Button("Verificaciones (IA)", new FontIcon("mdi2s-shield-check-outline"));
        verif.setTooltip(new Tooltip("Bitácora de verificaciones de las interpretaciones del tren"));
        verif.setOnAction(e -> {
            Interpretacion i = cmbHistorial.getValue();
            enSwing(w -> anfitrion.verificaciones(w, i == null ? 0 : i.id()));
        });
        for (Button b : new Button[]{fijar, aporte, ver, copiar, interpretar, verif}) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        HBox grupoAporte = new HBox(8, etiqueta("Referencia"), cmbReferencia, fijar, aporte);
        grupoAporte.setAlignment(Pos.CENTER_LEFT);
        HBox grupoIA = new HBox(8, etiqueta("Interpretaciones"), cmbHistorial, ver, copiar, interpretar, verif);
        grupoIA.setAlignment(Pos.CENTER_LEFT);
        // en pantallas angostas el grupo de IA baja a un segundo renglón en lugar de cortar los botones
        FlowPane h = new FlowPane(24, 6, grupoAporte, grupoIA);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private Node leyenda() {
        HBox h = new HBox(14, pildora("Objetivo o cosecha en riesgo", "rojo"),
                pildora("Aviso: objetivo agresivo o retraso biológico", "amarillo"), pildora("En rango", "verde"));
        if (anfitrion != null) {
            Label nota = new Label("«Aporte»: % de cobertura por macro contra lo esperado a la etapa (verde en rango, "
                    + "ámbar deficiente, rojo exceso); el detalle, al pasar el mouse por la ficha.");
            nota.getStyleClass().add("text-muted");
            nota.setWrapText(true);
            nota.setMinWidth(0);
            HBox.setHgrow(nota, Priority.ALWAYS);
            h.getChildren().add(nota);
        }
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    // =================================================================================== datos

    private record Carga(List<MelgaTren> melgas, List<Estacion> estaciones, List<Referencia> referencias,
            Map<Integer, Aporte> aportes, List<Interpretacion> historial) {
    }

    void iniciar() {
        cargar();
    }

    private void cargar() {
        ejecutar(() -> {
            List<MelgaTren> m = servicio.porEmpresa(opciones.idEmpresa(), null);
            List<Estacion> e = servicio.estacionesUnion(m);
            List<Referencia> refs = List.of();
            Map<Integer, Aporte> ap = Map.of();
            List<Interpretacion> hist = List.of();
            if (anfitrion != null) {
                Set<Integer> cultivos = new LinkedHashSet<>();
                m.forEach(x -> cultivos.add(x.idCultivo()));
                refs = anfitrion.referencias(cultivos);
                if (referenciaPorCultivo.isEmpty()) {
                    elegirReferencias(refs);
                }
                ap = anfitrion.aportes(Map.copyOf(referenciaPorCultivo));
                hist = historialSeguro();
            }
            return new Carga(m, e, refs, ap, hist);
        }, c -> {
            melgas = c.melgas();
            estaciones = c.estaciones();
            aportes = c.aportes();
            llenarReferencias(c.referencias());
            llenarHistorial(c.historial(), null);
            llenarPredios();
            pintar();
        }, "cargar el tren");
    }

    /** Por omisión la predeterminada de cada cultivo; encima, la última que eligió el usuario. Hilo de fondo. */
    private void elegirReferencias(List<Referencia> refs) throws Exception {
        for (Referencia r : refs) {
            referenciaPorCultivo.putIfAbsent(r.idCultivo(), r.id());   // vienen con la predeterminada primero
        }
        Integer pref = anfitrion.referenciaPreferida(opciones.idUsuario());
        if (pref != null) {
            refs.stream().filter(r -> r.id() == pref).findFirst()
                    .ifPresent(r -> referenciaPorCultivo.put(r.idCultivo(), r.id()));
        }
    }

    /** El historial no es indispensable (tabla aún no creada, etc.): sin él el tren se muestra igual. */
    private List<Interpretacion> historialSeguro() {
        try {
            return anfitrion.interpretaciones();
        } catch (Exception e) {
            return List.of();
        }
    }

    private void llenarReferencias(List<Referencia> refs) {
        llenando = true;
        variosCultivos = refs.stream().map(Referencia::idCultivo).distinct().count() > 1;
        cmbReferencia.getItems().setAll(refs);
        Referencia elegida = refs.stream().filter(r -> Integer.valueOf(r.id())
                .equals(referenciaPorCultivo.get(r.idCultivo()))).findFirst().orElse(null);
        cmbReferencia.setValue(elegida);
        cmbReferencia.setDisable(refs.isEmpty());
        llenando = false;
    }

    private void llenarHistorial(List<Interpretacion> hist, Integer elegir) {
        Interpretacion antes = cmbHistorial.getValue();
        int id = elegir != null ? elegir : antes == null ? -1 : antes.id();
        cmbHistorial.getItems().setAll(hist);
        cmbHistorial.setValue(hist.stream().filter(i -> i.id() == id).findFirst()
                .orElse(hist.isEmpty() ? null : hist.get(0)));
    }

    private void llenarPredios() {
        llenando = true;
        String antes = cmbPredio.getValue();
        Set<String> predios = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        melgas.forEach(m -> predios.add(texto(m.predio())));
        List<String> l = new ArrayList<>();
        l.add(TODOS_PREDIOS);
        l.addAll(predios);
        cmbPredio.getItems().setAll(l);
        cmbPredio.setValue(l.contains(antes) ? antes : TODOS_PREDIOS);
        llenando = false;
        llenarLotes();
    }

    private void llenarLotes() {
        llenando = true;
        String antes = cmbLote.getValue();
        Set<String> lotes = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        melgas.stream().filter(this::enPredio).forEach(m -> lotes.add(texto(m.lote())));
        List<String> l = new ArrayList<>();
        l.add(TODOS_LOTES);
        l.addAll(lotes);
        cmbLote.getItems().setAll(l);
        cmbLote.setValue(l.contains(antes) ? antes : TODOS_LOTES);
        llenando = false;
    }

    // =================================================================================== pintar

    private boolean enPredio(MelgaTren m) {
        String p = cmbPredio.getValue();
        return p == null || TODOS_PREDIOS.equals(p) || p.equalsIgnoreCase(texto(m.predio()));
    }

    private boolean pasaFiltros(MelgaTren m) {
        String l = cmbLote.getValue();
        if (!enPredio(m) || !(l == null || TODOS_LOTES.equals(l) || l.equalsIgnoreCase(texto(m.lote())))) {
            return false;
        }
        if (chkAlerta.isSelected() && !m.excede()) {
            return false;
        }
        String b = plano(txtBuscar.getText());
        return b.isEmpty() || plano(m.lote() + " " + m.melga() + " " + m.predio()).contains(b);
    }

    private void pintar() {
        Map<String, List<MelgaTren>> porEtapa = new LinkedHashMap<>();
        estaciones.forEach(e -> porEtapa.put(e.clave(), new ArrayList<>()));
        int visibles = 0;
        int conAlerta = 0;
        for (MelgaTren m : melgas) {
            List<MelgaTren> l = m.etapa() == null ? null : porEtapa.get(m.etapa());
            if (l == null || !pasaFiltros(m)) {
                continue;
            }
            l.add(m);
            visibles++;
            if (m.excede()) {
                conAlerta++;
            }
        }
        // mismo orden que el reporte gráfico (RP-127): por días dentro de cada estación
        Comparator<MelgaTren> orden = Comparator.comparingInt(MelgaTren::dias)
                .thenComparing(m -> texto(m.lote())).thenComparing(m -> texto(m.melga()));
        List<Node> filas = new ArrayList<>();
        for (Estacion e : estaciones) {
            List<MelgaTren> l = porEtapa.get(e.clave());
            l.sort(orden);
            filas.add(franja(e, l));
        }
        franjas.getChildren().setAll(filas);
        lblConteo.setText(visibles + (visibles == 1 ? " melga" : " melgas") + " · " + conAlerta + " con alerta");
    }

    private Node franja(Estacion e, List<MelgaTren> l) {
        Label t = new Label(e.titulo());
        t.getStyleClass().add("titulo-estacion-tren");
        Label n = new Label(String.valueOf(l.size()));
        n.getStyleClass().add("conteo-estacion-tren");
        Region hueco = new Region();
        HBox.setHgrow(hueco, Priority.ALWAYS);
        HBox cab = new HBox(8, t, hueco, n);
        cab.setAlignment(Pos.CENTER_LEFT);
        cab.getStyleClass().add("cabecera-estacion-tren");
        cab.setStyle("-fx-background-color: " + e.colorHex() + ";");   // el color de la etapa (cat_etapa_cultivo)
        Node cuerpo;
        if (l.isEmpty()) {
            Label vacio = new Label("— sin melgas —");
            vacio.getStyleClass().add("text-muted");
            vacio.setPadding(new Insets(6, 10, 6, 10));
            cuerpo = vacio;
        } else {
            FlowPane flujo = new FlowPane(6, 6);
            flujo.setPadding(new Insets(6));
            l.forEach(m -> flujo.getChildren().add(ficha(m)));
            cuerpo = flujo;
        }
        VBox v = new VBox(cab, cuerpo);
        v.getStyleClass().add("estacion-tren");
        return v;
    }

    private Node ficha(MelgaTren m) {
        Region cinta = new Region();
        cinta.getStyleClass().addAll("cinta-tren", claseGravedad(m.tipoAlerta()));
        cinta.setMinWidth(6);
        cinta.setPrefWidth(6);

        Label nombre = new Label(texto(m.lote()) + " — " + texto(m.melga()));
        nombre.getStyleClass().add("nombre-ficha-tren");
        String dias = m.diasConUnidad() + (m.cosechaObjetivo() == null ? ""
                : " · Cosecha obj. " + DIA.format(m.cosechaObjetivo()));
        Label lDias = new Label(dias);
        lDias.getStyleClass().add("text-muted");
        VBox datos = new VBox(2, nombre, lDias);
        if (m.excede()) {
            Label p = pildora(AlertaTren.rotulo(m.tipoAlerta(), m.etapa()), claseGravedad(m.tipoAlerta()));
            datos.getChildren().add(p);
        }
        Aporte a = aportes.get(m.idMelga());
        if (a != null && a.calculable() && a.resumen() != null && !a.resumen().isBlank()) {
            Label la = new Label("Aporte: " + a.resumen());
            la.getStyleClass().addAll("aporte-tren", claseAporte(a.estado()));
            la.setWrapText(true);
            la.setMaxWidth(ANCHO_FICHA - 24);
            datos.getChildren().add(la);
        }
        datos.setPadding(new Insets(4, 8, 4, 8));
        HBox f = new HBox(cinta, datos);
        f.getStyleClass().add("ficha-tren");
        f.setPrefWidth(ANCHO_FICHA);
        f.setMinWidth(ANCHO_FICHA);
        f.setMaxWidth(ANCHO_FICHA);
        f.setCursor(Cursor.HAND);
        Tooltip tip = new Tooltip();
        // En un Group el detalle toma su ancho propio (ANCHO_DETALLE): si el tooltip le pasa el suyo, los textos de
        // varias líneas se calculan con un ancho casi nulo y la ventanita sale de miles de píxeles de alto.
        tip.setGraphic(new javafx.scene.Group(detalle(m, a)));
        tip.setShowDelay(Duration.millis(350));
        tip.setShowDuration(Duration.INDEFINITE);
        Tooltip.install(f, tip);
        f.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2 && anfitrion != null) {
                enSwing(w -> anfitrion.abrirMelga(w, m.idPredio(), m.idLote(), m.idMelga()));
            }
        });
        return f;
    }

    /** Ancho fijo del detalle: con ancho fijo los textos de varias líneas calculan bien su alto. */
    private static final double ANCHO_DETALLE = 600;

    /** Detalle al pasar el mouse, compacto: fechas, alerta y el aporte por nutriente en dos columnas. */
    private Node detalle(MelgaTren m, Aporte a) {
        VBox v = new VBox(3);
        v.getStyleClass().add("detalle-tren");
        v.setPrefWidth(ANCHO_DETALLE);
        v.setMaxWidth(ANCHO_DETALLE);
        v.setMaxHeight(Region.USE_PREF_SIZE);
        v.getChildren().add(envuelto(texto(m.predio()) + " · " + texto(m.lote()) + " — " + texto(m.melga()) + "   "
                + m.diasConUnidad(), "text-bold"));
        StringBuilder f = new StringBuilder("Siembra " + fecha(m.siembra()));
        if (m.usaInduccionFloral()) {
            f.append(" · Inducción ").append(m.induccion() == null ? "sin registrar" : fecha(m.induccion()));
            if (m.desfaseInduccionDias() != null) {
                int d = m.desfaseInduccionDias();
                f.append(d == 0 ? " (el día objetivo)" : " (" + Math.abs(d) + " d " + (d > 0 ? "después" : "antes")
                        + " de la objetivo)");
            }
        }
        if (m.cosechaObjetivo() != null) {
            f.append(" · Cosecha obj. ").append(fecha(m.cosechaObjetivo()));
            if (m.origenCosechaObjetivo() != null) {
                f.append(" (").append(m.origenCosechaObjetivo()).append(")");
            }
        }
        v.getChildren().add(envuelto(f.toString(), null));
        String exp = AlertaTren.explicacion(m.tipoAlerta(), m.etapa());
        if (exp != null) {
            v.getChildren().add(envuelto(exp, AlertaTren.gravedad(m.tipoAlerta()) == AlertaTren.Gravedad.RIESGO
                    ? "texto-riesgo" : "texto-aviso-tren"));
        }
        if (a != null) {
            v.getChildren().add(new Separator());
            if (!a.calculable()) {
                if (a.motivo() != null) {
                    v.getChildren().add(envuelto("Aporte vs etapa: " + a.motivo(), "text-muted"));
                }
            } else {
                v.getChildren().add(envuelto("Aporte vs etapa (" + a.edadDias() + " DDS · "
                        + Math.round(a.pctCiclo()) + " % del ciclo objetivo)"
                        + (a.suelo() == null ? "" : " · " + a.suelo()), "text-bold"));
                v.getChildren().add(envuelto("A aplicado · B esperado · C suelo · %C = (A+C)/B, base del estado",
                        "text-muted"));
                v.getChildren().add(tablaNutrientes(a.nutrientes()));
            }
        }
        return v;
    }

    /** Los nutrientes en dos tablas lado a lado (macros | micros), para que el detalle no crezca hacia abajo. */
    private static Node tablaNutrientes(List<Nutriente> l) {
        int mitad = (l.size() + 1) / 2;
        HBox h = new HBox(18, tabla(l.subList(0, mitad)));
        if (mitad < l.size()) {
            h.getChildren().add(tabla(l.subList(mitad, l.size())));
        }
        return h;
    }

    private static Node tabla(List<Nutriente> l) {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(1);
        String[] cab = {"", "A", "B", "C", "%C", "Estado"};
        for (int i = 0; i < cab.length; i++) {
            Label c = new Label(cab[i]);
            c.getStyleClass().add("text-muted");
            g.add(c, i, 0);
        }
        int fila = 1;
        for (Nutriente n : l) {
            String clase = switch (n.estado() == null ? "" : n.estado()) {
                case "Deficiente" -> "aporte-tren deficiente";
                case "Exceso" -> "aporte-tren exceso";
                case "Cubierto por suelo" -> "text-muted";
                default -> "aporte-tren adecuado";
            };
            Label el = new Label(n.elemento());
            el.getStyleClass().add("text-bold");
            g.add(el, 0, fila);
            g.add(new Label(dos(n.aplicado())), 1, fila);
            g.add(new Label(dos(n.esperado())), 2, fila);
            g.add(new Label(dos(n.suelo())), 3, fila);
            Label pc = new Label(Math.round(n.pctCorregido()) + " %");
            pc.getStyleClass().addAll(clase.split(" "));
            g.add(pc, 4, fila);
            Label es = new Label(n.estado());
            es.getStyleClass().addAll(clase.split(" "));
            g.add(es, 5, fila);
            fila++;
        }
        return g;
    }

    // =================================================================================== acciones

    private void cambiarReferencia(Referencia r) {
        referenciaPorCultivo.put(r.idCultivo(), r.id());
        Map<Integer, Integer> refs = Map.copyOf(referenciaPorCultivo);
        ejecutar(() -> {
            anfitrion.recordarReferencia(opciones.idUsuario(), r.id());
            return anfitrion.aportes(refs);
        }, ap -> {
            aportes = ap;
            pintar();
        }, "recalcular el aporte");
    }

    private void fijarPredeterminada() {
        Referencia r = cmbReferencia.getValue();
        if (r == null) {
            return;
        }
        Set<Integer> cultivos = new LinkedHashSet<>();
        melgas.forEach(x -> cultivos.add(x.idCultivo()));
        ejecutar(() -> {
            anfitrion.fijarPredeterminada(r.id(), r.idCultivo());
            return anfitrion.referencias(cultivos);
        }, refs -> {
            llenarReferencias(refs);
            DialogosFX.notificar(raiz, "«" + r.nombre() + "» quedó como referencia predeterminada de "
                    + r.cultivo() + ".");
        }, "fijar la referencia predeterminada");
    }

    /** Días tras los cuales se avisa que un corte guardado ya no refleja el estado actual. */
    private static final int DIAS_CORTE_VIGENTE = 7;

    private void verCorte(Interpretacion i) {
        if (i == null) {
            return;
        }
        long dias = diasDesde(i);
        if (dias > DIAS_CORTE_VIGENTE) {
            DialogosFX.confirmar(raiz, "Corte guardado", "Este corte es del " + DIA.format(i.fecha().toLocalDate())
                    + " (hace " + dias + " días); desde entonces las melgas pudieron cambiar de etapa o de alerta.\n\n"
                    + "Para el estado actual use esta ventana del Tren o «Interpretar con IA».", "Abrir el corte",
                    false, () -> enSwing(w -> anfitrion.verInterpretacion(w, i.id())));
        } else {
            enSwing(w -> anfitrion.verInterpretacion(w, i.id()));
        }
    }

    private static long diasDesde(Interpretacion i) {
        return i.fecha() == null ? 0
                : java.time.temporal.ChronoUnit.DAYS.between(i.fecha().toLocalDate(), java.time.LocalDate.now());
    }

    /** «· hoy», «· ayer», «· hace N días». */
    private static String antiguedad(Interpretacion i) {
        if (i.fecha() == null) {
            return "";
        }
        long d = diasDesde(i);
        return d <= 0 ? " · hoy" : d == 1 ? " · ayer" : " · hace " + d + " días";
    }

    private void copiarInterpretacion() {
        Interpretacion i = cmbHistorial.getValue();
        if (i == null) {
            return;
        }
        ejecutar(() -> {
            String t = anfitrion.textoInterpretacion(i.id());
            return t == null ? "" : t;
        }, t -> {
            if (t.isBlank()) {
                DialogosFX.avisar(raiz, "Copiar", "La interpretación elegida no tiene texto.");
                return;
            }
            ClipboardContent c = new ClipboardContent();
            c.putString(t);
            Clipboard.getSystemClipboard().setContent(c);
            DialogosFX.notificar(raiz, "Interpretación copiada al portapapeles.");
        }, "copiar la interpretación");
    }

    private void interpretar() {
        ejecutar(() -> anfitrion.iaHabilitada(), habilitada -> {
            if (!habilitada) {
                DialogosFX.informar(raiz, "Interpretar con IA",
                        "La IA no está habilitada. Actívala y configúrala en «Configuración de IA».");
                return;
            }
            java.time.LocalDate hoy = java.time.LocalDate.now();
            boolean hayDeHoy = cmbHistorial.getItems().stream()
                    .anyMatch(i -> i.fecha() != null && i.fecha().toLocalDate().equals(hoy));
            if (hayDeHoy) {
                DialogosFX.confirmar(raiz, "Interpretar con IA", "Ya hay una interpretación de HOY en el historial "
                        + "(se puede abrir con «Ver PDF»).\n\n¿Generar una NUEVA? Consume IA.", "Generar nueva",
                        false, this::lanzarInterpretacion);
            } else {
                lanzarInterpretacion();
            }
        }, "consultar la IA");
    }

    private void lanzarInterpretacion() {
        Map<Integer, Integer> refs = Map.copyOf(referenciaPorCultivo);
        enSwing(w -> {
            anfitrion.interpretar(w, refs);
            Platform.runLater(() -> ejecutar(this::historialSeguro, h -> llenarHistorial(h,
                    h.isEmpty() ? null : h.get(0).id()), "leer el historial"));
        });
    }

    // =================================================================================== utilidades

    private void enSwing(Consumer<java.awt.Window> accion) {
        if (anfitrion == null) {
            return;
        }
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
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
            if (error instanceof ErrorNegocio e) {
                DialogosFX.avisar(raiz, "No se puede " + accion, e.getMessage());
            } else {
                DialogosFX.fallo(raiz, accion, error);
            }
        });
    }

    private static String claseGravedad(String tipoAlerta) {
        return switch (AlertaTren.gravedad(tipoAlerta)) {
            case NINGUNA -> "verde";
            case AVISO -> "amarillo";
            case RIESGO -> "rojo";
        };
    }

    private static String claseAporte(String estado) {
        if (estado == null) {
            return "sin-datos";
        }
        return switch (estado) {
            case "ADECUADO" -> "adecuado";
            case "DEFICIENTE" -> "deficiente";
            case "EXCESO" -> "exceso";
            default -> "sin-datos";
        };
    }

    private static Label pildora(String texto, String clase) {
        Label l = new Label(texto);
        l.getStyleClass().addAll("pildora-mtto", clase);
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static Label etiqueta(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static Label envuelto(String s, String clase) {
        Label l = new Label(s);
        l.setWrapText(true);
        l.setPrefWidth(ANCHO_DETALLE);
        l.setMaxWidth(ANCHO_DETALLE);
        l.setMinHeight(Region.USE_PREF_SIZE);
        if (clase != null) {
            l.getStyleClass().add(clase);
        }
        return l;
    }

    private static <T> StringConverter<T> convertidor(java.util.function.Function<T, String> f) {
        return new StringConverter<>() {
            @Override
            public String toString(T t) {
                return t == null ? "" : f.apply(t);
            }

            @Override
            public T fromString(String s) {
                return null;
            }
        };
    }

    private static String texto(String s) {
        return s == null ? "" : s;
    }

    private static String fecha(java.time.LocalDate d) {
        return d == null ? "-" : DIA.format(d);
    }

    private static String dos(double v) {
        return String.format(Locale.forLanguageTag("es-MX"), "%,.2f", v);
    }

    /** Minúsculas y sin acentos, para buscar. */
    private static String plano(String s) {
        if (s == null) {
            return "";
        }
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
