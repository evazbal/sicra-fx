package mx.sicra.fx.cultivos;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.cultivos.GrupoCultivo;
import mx.sicra.fx.componentes.FormatosFX;
import org.kordamp.ikonli.javafx.FontIcon;

/** Campos de un cultivo en dos pestañas, Datos y Referencia CE (vista de {@link FormularioCultivo}). */
public class FormularioCultivoFX extends VBox {

    private final TextField txtNombre = new TextField();
    private final TextField txtCientifico = new TextField();
    private final ComboBox<GrupoCultivo> cmbGrupo = new ComboBox<>();
    private final Label lblPropiedades = new Label();
    private final Label lblGrupoFijo = new Label("El grupo no se cambia después de crear el cultivo.");
    private final CheckBox chkTipoPlanta = new CheckBox("El material de siembra se clasifica por tipo de planta "
            + "(hijuelos, retoños…)");
    private final TextField[] ce = new TextField[6];
    private final TextArea txtMitigantes = area("Insumos o estrategias para mitigar una CE alta", 255, 2);
    private final TextArea txtNotas = area("Qué significa cada banda de CE y su efecto", 600, 3);
    private final TextArea txtVia = area("Cómo se aplica la solución y por dónde la absorbe la planta", 600, 3);
    private final TextArea txtConcentracion = area("Concentración tolerable por edad o etapa, y horario", 700, 3);
    private final Label lblMensaje = new Label();
    private final TabPane pestanas = new TabPane();
    private final Tab tabCE;

    public FormularioCultivoFX() {
        setSpacing(8);
        // ---- Datos
        GridPane datos = rejilla();
        txtNombre.setPromptText("p. ej. PIÑA");
        txtNombre.setTextFormatter(FormatosFX.texto(80, true));
        txtCientifico.setPromptText("Opcional · p. ej. Ananas comosus");
        txtCientifico.setTextFormatter(FormatosFX.texto(120, false));
        cmbGrupo.setPromptText("Elija el grupo");
        cmbGrupo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(GrupoCultivo g, boolean vacia) {
                super.updateItem(g, vacia);
                setText(vacia || g == null ? cmbGrupo.getPromptText() : g.nombre());
            }
        });
        lblPropiedades.getStyleClass().add("text-muted");
        lblPropiedades.setWrapText(true);
        lblPropiedades.setMinHeight(Region.USE_PREF_SIZE);
        lblGrupoFijo.getStyleClass().add("text-muted");
        lblGrupoFijo.setWrapText(true);
        chkTipoPlanta.setWrapText(true);
        fila(datos, 0, "Nombre *", txtNombre);
        fila(datos, 1, "Nombre científico", txtCientifico);
        fila(datos, 2, "Grupo *", cmbGrupo);
        datos.add(lblPropiedades, 1, 3);
        datos.add(lblGrupoFijo, 1, 4);
        datos.add(chkTipoPlanta, 1, 5);
        Tab tabDatos = new Tab("Datos", datos);
        tabDatos.setGraphic(new FontIcon("mdi2s-sprout-outline"));

        // ---- Referencia CE
        GridPane rangos = new GridPane();
        rangos.setHgap(8);
        rangos.setVgap(6);
        String[] cols = {"Óptimo mín.", "Óptimo máx.", "Máxima tolerable"};
        for (int c = 0; c < 3; c++) {
            Label l = new Label(cols[c]);
            l.getStyleClass().add("etiqueta-campo");
            rangos.add(l, c + 1, 0);
        }
        String[] filas = {"Foliar", "Al suelo"};
        for (int r = 0; r < 2; r++) {
            Label l = new Label(filas[r]);
            l.getStyleClass().add("etiqueta-campo");
            rangos.add(l, 0, r + 1);
            for (int c = 0; c < 3; c++) {
                TextField t = new TextField();
                t.setTextFormatter(FormatosFX.decimal(2, false));
                t.setPromptText("dS/m");
                t.setAlignment(Pos.CENTER_RIGHT);
                t.setPrefColumnCount(6);
                ce[r * 3 + c] = t;
                rangos.add(t, c + 1, r + 1);
            }
        }
        Label ayudaCE = new Label("CE en dS/m de la solución a la concentración de aplicación. La IA usa estos rangos "
                + "y textos al interpretar las aplicaciones de este cultivo. Deje todo vacío si no aplica.");
        ayudaCE.getStyleClass().add("text-muted");
        ayudaCE.setWrapText(true);
        ayudaCE.setMinHeight(Region.USE_PREF_SIZE);
        GridPane textos = rejilla();
        fila(textos, 0, "Mitigantes", txtMitigantes);
        fila(textos, 1, "Notas", txtNotas);
        fila(textos, 2, "Vía de aplicación", txtVia);
        fila(textos, 3, "Concentración", txtConcentracion);
        VBox cajaCE = new VBox(10, rangos, ayudaCE, textos);
        cajaCE.setPadding(new Insets(10, 6, 6, 0));
        ScrollPane desplazable = new ScrollPane(cajaCE);
        desplazable.setFitToWidth(true);
        desplazable.getStyleClass().add("edge-to-edge");
        tabCE = new Tab("Referencia CE", desplazable);
        tabCE.setGraphic(new FontIcon("mdi2f-flask-outline"));

        pestanas.getTabs().addAll(tabDatos, tabCE);
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(pestanas, Priority.ALWAYS);
        lblMensaje.getStyleClass().add("mensaje-error");
        lblMensaje.setWrapText(true);
        lblMensaje.setMinHeight(Region.USE_PREF_SIZE);
        lblMensaje.managedProperty().bind(lblMensaje.textProperty().isNotEmpty());
        lblMensaje.visibleProperty().bind(lblMensaje.managedProperty());
        getChildren().addAll(pestanas, lblMensaje);
    }

    /** Enlaza los campos al modelo. Llamar una vez. */
    public void enlazar(FormularioCultivo f) {
        txtNombre.textProperty().bindBidirectional(f.nombreProperty());
        txtCientifico.textProperty().bindBidirectional(f.cientificoProperty());
        cmbGrupo.setItems(f.grupos());
        cmbGrupo.valueProperty().bindBidirectional(f.grupoProperty());
        cmbGrupo.disableProperty().bind(f.grupoEditableProperty().not());
        lblGrupoFijo.visibleProperty().bind(f.grupoEditableProperty().not());
        lblGrupoFijo.managedProperty().bind(lblGrupoFijo.visibleProperty());
        lblPropiedades.textProperty().bind(f.propiedadesGrupoProperty());
        chkTipoPlanta.selectedProperty().bindBidirectional(f.requiereTipoPlantaProperty());
        ce[0].textProperty().bindBidirectional(f.foliarMinProperty());
        ce[1].textProperty().bindBidirectional(f.foliarMaxProperty());
        ce[2].textProperty().bindBidirectional(f.foliarMaximaProperty());
        ce[3].textProperty().bindBidirectional(f.sueloMinProperty());
        ce[4].textProperty().bindBidirectional(f.sueloMaxProperty());
        ce[5].textProperty().bindBidirectional(f.sueloMaximaProperty());
        txtMitigantes.textProperty().bindBidirectional(f.mitigantesProperty());
        txtNotas.textProperty().bindBidirectional(f.notasProperty());
        txtVia.textProperty().bindBidirectional(f.viaProperty());
        txtConcentracion.textProperty().bindBidirectional(f.concentracionProperty());
        lblMensaje.textProperty().bind(f.mensajeProperty());
    }

    public TextField campoNombre() { return txtNombre; }

    /** Vuelve a la pestaña Datos (p. ej. al elegir otro cultivo o uno nuevo). */
    public void mostrarDatos() {
        pestanas.getSelectionModel().selectFirst();
    }

    private static TextArea area(String ayuda, int max, int renglones) {
        TextArea t = new TextArea();
        t.setPromptText(ayuda);
        t.setWrapText(true);
        t.setPrefRowCount(renglones);
        t.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().length() <= max ? c : null));
        return t;
    }

    private static GridPane rejilla() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        g.setPadding(new Insets(10, 6, 6, 0));
        ColumnConstraints c0 = new ColumnConstraints(125);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(c0, c1);
        return g;
    }

    private static void fila(GridPane g, int r, String etiqueta, Region campo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        g.add(l, 0, r);
        g.add(campo, 1, r);
    }
}
