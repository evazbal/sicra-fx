package mx.sicra.fx.insumos;

import java.util.List;
import javafx.beans.binding.Bindings;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.insumos.catalogo.CandidatoComponente;
import mx.sicra.core.insumos.catalogo.CatalogoInsumos;
import mx.sicra.core.insumos.catalogo.IngredienteActivo;
import mx.sicra.core.insumos.catalogo.UnidadIA;
import mx.sicra.fx.componentes.ComboBuscableFX;
import mx.sicra.fx.componentes.FormatosFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Campos de un insumo en pestañas: General · Nutrientes y fisicoquímicas · Ingredientes activos · Mezcla (solo
 * si es mezcla). Vista de {@link FormularioInsumo}; las acciones (ficha técnica, catálogo, derivar) las conecta
 * el controlador.
 */
public class FormularioInsumoFX extends VBox {

    private final TextField txtNombre = new TextField();
    private final TextField txtMarca = new TextField();
    private final ComboBox<String> cmbCategoria = new ComboBox<>();
    private final ComboBox<String> cmbFormulacion = new ComboBox<>();
    private final ComboBox<String> cmbEstado = new ComboBox<>();
    private final ComboBox<mx.sicra.core.insumos.catalogo.UnidadMedida> cmbUnidad = new ComboBox<>();
    private final TextField txtIaTexto = new TextField();
    private final TextField txtPrecio = new TextField();
    private final DatePicker dpFecha = new DatePicker();
    private final Label lblPrecioNota = new Label();
    private final CheckBox chkMezcla = new CheckBox("Este insumo es una MEZCLA (se compone de otros insumos)");
    private final Label lblFicha = new Label("Sin ficha técnica");
    final Button btnCargarFicha = new Button("Cargar…", new FontIcon("mdi2f-file-upload-outline"));
    final Button btnVerFicha = new Button("Ver", new FontIcon("mdi2f-file-pdf-box"));
    final Button btnQuitarFicha = new Button("Quitar", new FontIcon("mdi2d-delete-outline"));

    private final TextField txtCE = decimal(4), txtSolubilidad = decimal(4), txtPh = decimal(2), txtDensidad = decimal(4);
    private final ComboBox<String> cmbFamilia = new ComboBox<>();
    private final ComboBox<String> cmbProteccion = new ComboBox<>();
    private final TextField[] txtN = new TextField[22];
    private final Label lblComposicion = new Label();

    private final VBox renglonesIA = new VBox(6);
    final Button btnAgregarIA = new Button("Agregar", new FontIcon("mdi2p-plus"));
    final Button btnCatalogoIA = new Button("Catálogo…", new FontIcon("mdi2b-book-open-variant"));
    private final Label lblIA = new Label();

    private final VBox renglonesMezcla = new VBox(6);
    final Button btnAgregarComponente = new Button("Agregar componente", new FontIcon("mdi2p-plus"));
    final Button btnDerivar = new Button("Derivar ahora", new FontIcon("mdi2c-calculator-variant-outline"));
    private final Label lblResumen = new Label();

    private final Label lblMensaje = new Label();
    private final TabPane pestanas = new TabPane();
    private final Tab tabGeneral, tabNutrientes, tabIA, tabMezcla;
    private FormularioInsumo modelo;

    public FormularioInsumoFX() {
        setSpacing(8);
        // ---- General
        GridPane g = rejilla();
        txtNombre.setTextFormatter(FormatosFX.texto(60, false));
        txtMarca.setTextFormatter(FormatosFX.texto(60, false));
        txtIaTexto.setTextFormatter(FormatosFX.texto(100, false));
        txtIaTexto.setPromptText("Texto libre (p. ej. Mancozeb 80 %)");
        cmbCategoria.setPromptText("Elija la categoría");
        cmbFormulacion.setPromptText("Elija la formulación");
        cmbFormulacion.getItems().setAll(CatalogoInsumos.FORMULACIONES.subList(1, CatalogoInsumos.FORMULACIONES.size()));
        cmbEstado.getItems().setAll("", "SOLIDO", "LIQUIDO");
        cmbEstado.setButtonCell(celdaEstado());
        cmbEstado.setCellFactory(l -> celdaEstado());
        cmbEstado.setTooltip(new Tooltip("Sólido: dosis y existencia en kg.  Líquido: en litros. Vacío si aún no se sabe."));
        cmbUnidad.setTooltip(new Tooltip("Unidad en que se captura la dosis por hectárea y la existencia."));
        txtPrecio.setTextFormatter(FormatosFX.decimal(4, false));
        txtPrecio.setAlignment(Pos.CENTER_RIGHT);
        txtPrecio.setPromptText("$ por unidad");
        lblPrecioNota.getStyleClass().add("text-muted");
        lblPrecioNota.setWrapText(true);
        lblPrecioNota.setMinHeight(Region.USE_PREF_SIZE);
        chkMezcla.setWrapText(true);
        chkMezcla.setTooltip(new Tooltip("La composición, los ingredientes activos y el costo se derivan de los "
                + "componentes; no se capturan a mano."));
        lblFicha.getStyleClass().add("text-muted");
        lblFicha.setMaxWidth(Double.MAX_VALUE);
        lblFicha.setMinWidth(0);
        HBox botonesFicha = new HBox(6, btnCargarFicha, btnVerFicha, btnQuitarFicha);
        for (Button b : List.of(btnCargarFicha, btnVerFicha, btnQuitarFicha)) {
            b.setMinWidth(Region.USE_PREF_SIZE);
        }
        VBox ficha = new VBox(6, lblFicha, botonesFicha);
        int r = 0;
        fila(g, r++, "Nombre *", txtNombre);
        fila(g, r++, "Marca *", txtMarca);
        fila(g, r++, "Categoría *", cmbCategoria);
        fila(g, r++, "Formulación *", cmbFormulacion);
        fila(g, r++, "Estado físico", cmbEstado);
        fila(g, r++, "Unidad de medida", cmbUnidad);
        fila(g, r++, "Ingrediente activo", txtIaTexto);
        HBox precio = new HBox(8, txtPrecio, new Label("Fecha"), dpFecha);
        precio.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(txtPrecio, Priority.ALWAYS);
        fila(g, r++, "Precio de adquisición", precio);
        g.add(lblPrecioNota, 1, r++);
        g.add(chkMezcla, 1, r++);
        fila(g, r++, "Ficha técnica (PDF)", ficha);
        tabGeneral = tab("General", "mdi2i-information-outline", g);

        // ---- Nutrientes y fisicoquímicas
        cmbFamilia.getItems().setAll(CatalogoInsumos.FAMILIAS);
        cmbFamilia.setButtonCell(celdaVacia("(sin especificar)"));
        cmbFamilia.setCellFactory(l -> celdaVacia("(sin especificar)"));
        cmbProteccion.getItems().setAll(CatalogoInsumos.GRADOS_PROTECCION);
        GridPane fq = rejilla4();
        int f = 0;
        par(fq, f++, "C.E. (1 g/L)", txtCE, "Solubilidad máx. (g/L)", txtSolubilidad);
        par(fq, f++, "pH (1 %)", txtPh, "Densidad (kg/L)", txtDensidad);
        fq.add(etiqueta("Familia química"), 0, f);
        fq.add(cmbFamilia, 1, f++, 3, 1);
        cmbFamilia.setMaxWidth(Double.MAX_VALUE);
        for (int i = 0; i < 22; i++) {
            txtN[i] = decimal(6);
        }
        txtN[16].setTooltip(new Tooltip("% del NITRÓGENO total (no del producto). NO3 + NH4 + Urea suman ~100 %."));
        txtN[17].setTooltip(txtN[16].getTooltip());
        txtN[18].setTooltip(txtN[16].getTooltip());
        par(fq, f++, "NO3 (% del N)", txtN[16], "NH4 (% del N)", txtN[17]);
        par(fq, f++, "Urea (% del N)", txtN[18], "Cl (%)", txtN[19]);
        par(fq, f++, "Na (%)", txtN[20], "HCO3 (%)", txtN[21]);
        GridPane comp = rejilla4();
        for (int i = 0; i < 16; i += 2) {
            par(comp, i / 2, FormularioInsumo.ETIQUETAS_N.get(i) + " (%)", txtN[i],
                    FormularioInsumo.ETIQUETAS_N.get(i + 1) + " (%)", txtN[i + 1]);
        }
        comp.add(etiqueta("Grado de protección"), 0, 8);
        comp.add(cmbProteccion, 1, 8, 3, 1);
        cmbProteccion.setMaxWidth(Double.MAX_VALUE);
        lblComposicion.getStyleClass().add("text-muted");
        lblComposicion.setWrapText(true);
        lblComposicion.setMinHeight(Region.USE_PREF_SIZE);
        VBox cajaN = new VBox(8, titulo("Propiedades fisicoquímicas"), fq, titulo("Contenido de nutrientes"),
                lblComposicion, comp);
        cajaN.setPadding(new Insets(10, 6, 6, 0));
        tabNutrientes = tab("Nutrientes y fisicoquímicas", "mdi2f-flask-outline", desplazable(cajaN));

        // ---- Ingredientes activos
        lblIA.getStyleClass().add("text-muted");
        lblIA.setWrapText(true);
        lblIA.setMinHeight(Region.USE_PREF_SIZE);
        HBox botonesIA = new HBox(6, btnAgregarIA, btnCatalogoIA);
        VBox cajaIA = new VBox(8, lblIA, renglonesIA, botonesIA);
        cajaIA.setPadding(new Insets(10, 6, 6, 0));
        tabIA = tab("Ingredientes activos", "mdi2l-leaf", desplazable(cajaIA));

        // ---- Mezcla
        lblResumen.getStyleClass().add("text-muted");
        lblResumen.setWrapText(true);
        Label ayudaMezcla = new Label("Cantidad de cada componente en su unidad (kg, g, t; los líquidos en L o mL "
                + "necesitan densidad). La composición, los ingredientes activos y el costo $/kg se derivan al guardar.");
        ayudaMezcla.getStyleClass().add("text-muted");
        ayudaMezcla.setWrapText(true);
        ayudaMezcla.setMinHeight(Region.USE_PREF_SIZE);
        VBox cajaMezcla = new VBox(8, ayudaMezcla, renglonesMezcla, new HBox(6, btnAgregarComponente, btnDerivar),
                lblResumen);
        cajaMezcla.setPadding(new Insets(10, 6, 6, 0));
        tabMezcla = tab("Mezcla", "mdi2s-shaker-outline", desplazable(cajaMezcla));

        pestanas.getTabs().addAll(tabGeneral, tabNutrientes, tabIA);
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
    public void enlazar(FormularioInsumo m) {
        this.modelo = m;
        txtNombre.textProperty().bindBidirectional(m.nombreProperty());
        txtMarca.textProperty().bindBidirectional(m.marcaProperty());
        cmbCategoria.setItems(m.categorias());
        cmbCategoria.valueProperty().bindBidirectional(m.categoriaProperty());
        cmbCategoria.disableProperty().bind(m.categoriaEditableProperty().not());
        cmbFormulacion.valueProperty().bindBidirectional(m.formulacionProperty());
        cmbEstado.valueProperty().bindBidirectional(m.estadoProperty());
        cmbUnidad.setItems(m.unidades());
        cmbUnidad.valueProperty().bindBidirectional(m.unidadProperty());
        cmbUnidad.disableProperty().bind(m.mezclaProperty());
        txtIaTexto.textProperty().bindBidirectional(m.iaTextoProperty());
        txtPrecio.textProperty().bindBidirectional(m.precioProperty());
        dpFecha.valueProperty().bindBidirectional(m.fechaProperty());
        txtPrecio.editableProperty().bind(m.precioEditableProperty());
        dpFecha.disableProperty().bind(m.precioEditableProperty().not());
        lblPrecioNota.textProperty().bind(Bindings.createStringBinding(() -> m.mezclaProperty().get()
                ? "El costo de la mezcla se deriva de sus componentes ($/kg)."
                : m.altaProperty().get() ? "Primer precio del insumo (obligatorio, mayor a cero)."
                : m.precioProperty().get().isEmpty() ? "Sin precio registrado: captúrelo en Precios."
                : "Último precio registrado; se cambia en Precios.", m.mezclaProperty(), m.altaProperty(),
                m.precioProperty()));
        chkMezcla.selectedProperty().bindBidirectional(m.mezclaProperty());
        txtCE.textProperty().bindBidirectional(m.ceProperty());
        txtSolubilidad.textProperty().bindBidirectional(m.solubilidadProperty());
        txtPh.textProperty().bindBidirectional(m.phProperty());
        txtDensidad.textProperty().bindBidirectional(m.densidadProperty());
        cmbFamilia.valueProperty().bindBidirectional(m.familiaProperty());
        cmbProteccion.valueProperty().bindBidirectional(m.proteccionProperty());
        for (int i = 0; i < 22; i++) {
            txtN[i].textProperty().bindBidirectional(m.nutriente(i));
            txtN[i].disableProperty().bind(m.composicionEditableProperty().not());
        }
        cmbProteccion.disableProperty().bind(m.composicionEditableProperty().not());
        lblComposicion.textProperty().bind(Bindings.createStringBinding(() -> m.mezclaProperty().get()
                ? "Derivado de los componentes de la mezcla (solo lectura)."
                : CatalogoInsumos.llevaComposicion(m.categoriaProperty().get())
                ? "P, K, Ca y Mg como óxido (P₂O₅, K₂O, CaO, MgO); N, S y micros como elemento; en %."
                + (CatalogoInsumos.NUTRIENTE.equals(m.categoriaProperty().get()) ? " Un NUTRIENTE necesita al menos uno." : "")
                : "Solo los insumos NUTRIENTE y ENMIENDA llevan composición.", m.mezclaProperty(), m.categoriaProperty()));
        lblIA.textProperty().bind(Bindings.createStringBinding(() -> m.mezclaProperty().get()
                ? "Derivados de los componentes de la mezcla, en ppm (solo lectura)."
                : "Hormonas, bioestimulantes u otros compuestos del producto, con su concentración. Si falta uno en la "
                + "lista, agréguelo en «Catálogo…».", m.mezclaProperty()));
        btnAgregarIA.disableProperty().bind(m.mezclaProperty());
        lblResumen.textProperty().bind(m.resumenMezclaProperty());
        lblMensaje.textProperty().bind(m.mensajeProperty());

        m.ingredientes().addListener((ListChangeListener<FormularioInsumo.FilaIA>) c -> {
            while (c.next()) {
                if (c.wasAdded() || c.wasRemoved()) {
                    dibujarIA();
                    return;
                }
            }
        });
        m.componentes().addListener((ListChangeListener<FormularioInsumo.FilaComponente>) c -> {
            while (c.next()) {
                if (c.wasAdded() || c.wasRemoved()) {
                    dibujarMezcla();
                    return;
                }
            }
        });
        m.mezclaProperty().addListener((o, a, es) -> pestanaMezcla(es));
        pestanaMezcla(m.mezclaProperty().get());
        dibujarIA();
        dibujarMezcla();
    }

    private void pestanaMezcla(boolean visible) {
        if (visible && !pestanas.getTabs().contains(tabMezcla)) {
            pestanas.getTabs().add(1, tabMezcla);
        } else if (!visible) {
            pestanas.getTabs().remove(tabMezcla);
        }
    }

    private void dibujarIA() {
        renglonesIA.getChildren().clear();
        List<FormularioInsumo.FilaIA> filas = modelo.ingredientes();
        if (filas.isEmpty()) {
            Label vacio = new Label(modelo.mezclaProperty().get() ? "Los componentes no traen ingredientes activos."
                    : "Sin ingredientes activos.");
            vacio.getStyleClass().add("text-muted");
            renglonesIA.getChildren().add(vacio);
            return;
        }
        for (FormularioInsumo.FilaIA f : filas) {
            ComboBuscableFX<IngredienteActivo> cmb = new ComboBuscableFX<>();
            cmb.setTexto(IngredienteActivo::nombre);
            cmb.setOpciones(modelo.catalogoIA());
            cmb.valueProperty().bindBidirectional(f.ingredienteProperty());
            cmb.setPromptText("Ingrediente activo");
            TextField conc = decimal(4);
            conc.setPrefColumnCount(8);
            conc.setPromptText("Concentración");
            conc.textProperty().bindBidirectional(f.concentracionProperty());
            ComboBox<UnidadIA> uni = new ComboBox<>();
            uni.getItems().setAll(UnidadIA.values());
            uni.valueProperty().bindBidirectional(f.unidadProperty());
            Button quitar = new Button(null, new FontIcon("mdi2c-close"));
            quitar.setTooltip(new Tooltip("Quitar este ingrediente"));
            quitar.setOnAction(e -> modelo.ingredientes().remove(f));
            HBox h = new HBox(6, cmb, conc, uni, quitar);
            h.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(cmb, Priority.ALWAYS);
            h.disableProperty().bind(modelo.mezclaProperty());
            renglonesIA.getChildren().add(h);
        }
    }

    private void dibujarMezcla() {
        renglonesMezcla.getChildren().clear();
        if (modelo.componentes().isEmpty()) {
            Label vacio = new Label("Sin componentes: pulse «Agregar componente».");
            vacio.getStyleClass().add("text-muted");
            renglonesMezcla.getChildren().add(vacio);
            return;
        }
        for (FormularioInsumo.FilaComponente f : modelo.componentes()) {
            ComboBuscableFX<CandidatoComponente> cmb = new ComboBuscableFX<>();
            cmb.setTexto(CandidatoComponente::nombre);
            cmb.setOpciones(modelo.candidatos());
            cmb.valueProperty().bindBidirectional(f.componenteProperty());
            cmb.setPromptText("Insumo componente");
            TextField cant = decimal(4);
            cant.setPrefColumnCount(8);
            cant.setPromptText("Cantidad");
            cant.textProperty().bindBidirectional(f.cantidadProperty());
            Label uni = new Label();
            uni.setMinWidth(40);
            uni.textProperty().bind(Bindings.createStringBinding(() -> f.componenteProperty().get() == null
                    || f.componenteProperty().get().unidadClave() == null ? "—" : f.componenteProperty().get().unidadClave(),
                    f.componenteProperty()));
            Button quitar = new Button(null, new FontIcon("mdi2c-close"));
            quitar.setTooltip(new Tooltip("Quitar este componente"));
            quitar.setOnAction(e -> modelo.componentes().remove(f));
            HBox h = new HBox(6, cmb, cant, uni, quitar);
            h.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(cmb, Priority.ALWAYS);
            renglonesMezcla.getChildren().add(h);
        }
    }

    public TextField campoNombre() { return txtNombre; }

    /** Nombre del PDF (o «Sin ficha técnica»). */
    public void mostrarFicha(String archivo) {
        boolean hay = archivo != null && !archivo.isBlank();
        lblFicha.setText(hay ? archivo : "Sin ficha técnica");
        lblFicha.setTooltip(hay ? new Tooltip(archivo) : null);
    }

    /** Vuelve a la pestaña General. */
    public void mostrarGeneral() {
        pestanas.getSelectionModel().select(tabGeneral);
    }

    public void mostrarMezcla() {
        if (pestanas.getTabs().contains(tabMezcla)) {
            pestanas.getSelectionModel().select(tabMezcla);
        }
    }

    // ------------------------------------------------------------------ ayudas

    private static Tab tab(String texto, String icono, Node contenido) {
        Tab t = new Tab(texto, contenido);
        t.setGraphic(new FontIcon(icono));
        return t;
    }

    private static ScrollPane desplazable(Node n) {
        ScrollPane s = new ScrollPane(n);
        s.setFitToWidth(true);
        s.getStyleClass().add("edge-to-edge");
        return s;
    }

    private static Label titulo(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("title-4");
        return l;
    }

    private static Label etiqueta(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    private static TextField decimal(int decimales) {
        TextField t = new TextField();
        t.setTextFormatter(FormatosFX.decimal(decimales, false));
        t.setAlignment(Pos.CENTER_RIGHT);
        t.setPrefColumnCount(6);
        return t;
    }

    private static ListCell<String> celdaEstado() {
        return new ListCell<>() {
            @Override
            protected void updateItem(String s, boolean vacia) {
                super.updateItem(s, vacia);
                setText(vacia || s == null ? null : switch (s) {
                    case "SOLIDO" -> "Sólido (kg)";
                    case "LIQUIDO" -> "Líquido (L)";
                    default -> "(sin capturar)";
                });
            }
        };
    }

    private static ListCell<String> celdaVacia(String textoVacio) {
        return new ListCell<>() {
            @Override
            protected void updateItem(String s, boolean vacia) {
                super.updateItem(s, vacia);
                setText(vacia || s == null ? null : s.isEmpty() ? textoVacio : s);
            }
        };
    }

    private static GridPane rejilla() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        g.setPadding(new Insets(10, 6, 6, 0));
        ColumnConstraints c0 = new ColumnConstraints(135);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(c0, c1);
        return g;
    }

    private static GridPane rejilla4() {
        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(6);
        ColumnConstraints e = new ColumnConstraints();
        ColumnConstraints c = new ColumnConstraints(70, 100, Double.MAX_VALUE);
        c.setHgrow(Priority.ALWAYS);
        ColumnConstraints e2 = new ColumnConstraints();
        ColumnConstraints c2 = new ColumnConstraints(70, 100, Double.MAX_VALUE);
        c2.setHgrow(Priority.ALWAYS);
        g.getColumnConstraints().addAll(e, c, e2, c2);
        return g;
    }

    private static void par(GridPane g, int r, String e1, TextField c1, String e2, TextField c2) {
        g.add(etiqueta(e1), 0, r);
        g.add(c1, 1, r);
        g.add(etiqueta(e2), 2, r);
        g.add(c2, 3, r);
        c1.setMaxWidth(Double.MAX_VALUE);
        c2.setMaxWidth(Double.MAX_VALUE);
    }

    private static void fila(GridPane g, int r, String etiqueta, Region campo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("etiqueta-campo");
        campo.setMaxWidth(Double.MAX_VALUE);
        g.add(l, 0, r);
        g.add(campo, 1, r);
    }
}
