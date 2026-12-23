package mx.sicra.fx.ia;

import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.ia.DocumentoInterpretacion;
import mx.sicra.core.ia.InterpretacionGuardada;
import mx.sicra.core.ia.InterpretacionesServicio;
import mx.sicra.core.ia.TipoInterpretacion;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Interpretación de IA de un diagnóstico (análisis de suelo, foliar, alertas de campo o aplicación) en JavaFX:
 * diagnóstico por reglas arriba, interpretación abajo, historial, reporte PDF, verificación con el auditor y su
 * bitácora. Historial y reglas en el núcleo ({@link InterpretacionesServicio}); la IA, el auditor, el PDF y la
 * bitácora los pone SiCRA por el {@link Anfitrion}. Sustituye a {@code interfaces.BioBalance.InterpretacionAnalisisIA}
 * (queda de respaldo).
 */
public final class InterpretacionIAFX {

    /** Qué se interpreta y con qué diagnóstico base. */
    public record Solicitud(TipoInterpretacion tipo, int idAnalisis, String cultivo, String razonSocial,
            String tituloVentana, String referencia, String informeBase, String promptClave, Integer promptVersion) {

        public Solicitud {
            cultivo = cultivo == null ? "" : cultivo.trim();
            razonSocial = razonSocial == null ? "" : razonSocial;
            referencia = referencia == null ? "" : referencia;
            informeBase = informeBase == null ? "" : informeBase;
            tituloVentana = tituloVentana == null || tituloVentana.isBlank() ? "Interpretación de IA" : tituloVentana;
        }

        public DocumentoInterpretacion documento() {
            return DocumentoInterpretacion.de(tipo, cultivo, referencia, razonSocial, idAnalisis);
        }
    }

    /** Quién auditó: verde si fue un auditor independiente; ámbar si revisó el mismo modelo o no se verificó. */
    public enum Nivel {
        INDEPENDIENTE, MISMO_MODELO, SIN_VERIFICAR
    }

    /** Veredicto del auditor: el resumen se ve siempre; el detalle, al desplegarlo. */
    public record Veredicto(String resumen, String detalle, Nivel nivel) {
    }

    /** Aviso de un error de la IA, ya redactado para el usuario. */
    public record Aviso(String titulo, String mensaje, boolean advertencia) {
    }

    /**
     * Lo que pone SiCRA. Los métodos marcados «fondo» corren fuera del hilo de JavaFX; los demás son rápidos.
     */
    public interface Anfitrion {
        boolean iaHabilitada();

        String modeloActual();

        /** Fondo: manda el diagnóstico a la IA con el prompt del tipo y devuelve el texto. */
        String generar(String informeBase) throws Exception;

        Aviso describirError(Throwable error, String accion);

        /** Fondo: si esa interpretación ya se verificó con el mismo texto, el aviso a confirmar antes de pagar otra. */
        Optional<String> avisoYaVerificada(int idInterpretacion, String texto);

        /** Fondo: pregunta al auditor (Jev) sobre la interpretación guardada; nunca cambia el texto. */
        Veredicto verificar(String texto, int idInterpretacion) throws Exception;

        /** Fondo: la última verificación guardada de esa interpretación (no llama a la IA). */
        Optional<Veredicto> verificacionGuardada(int idInterpretacion);

        /** ¿Hay documento interpretado que se pueda unir al PDF? (muestra la casilla «Incluir …»). */
        boolean hayDocumento();

        /**
         * Fondo: arma el PDF de la interpretación (y antes el documento, si se pide) y lo abre en el visor. Devuelve
         * un aviso si el documento no se pudo unir (se muestra solo la interpretación); vacío si todo bien.
         */
        Optional<String> reportePdf(InterpretacionGuardada interpretacion, boolean incluirDocumento) throws Exception;

        /** Abre la bitácora de verificaciones de este caso, con esa interpretación seleccionada (si &gt; 0). */
        void abrirBitacora(Window duenio, int idInterpretacion);
    }

    private InterpretacionIAFX() {
    }

    /** Abre la pantalla sin esperar. Desde el hilo de Swing. Modal de su dueño si {@code modal}. */
    public static void abrir(Window duenio, boolean modal, TemaVisual tema, Solicitud s, Anfitrion anfitrion) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX v = new VentanaFX(duenio, s.tituloVentana(), modal).temaAyuda("VerificacionIA");
        v.mostrar(() -> new Pantalla(s, anfitrion, new InterpretacionesServicio()).raiz);
    }

    /** Para pruebas: la raíz con otro servicio (repositorio falso). */
    static Parent paraPrueba(Solicitud s, Anfitrion anfitrion, InterpretacionesServicio servicio) {
        return new Pantalla(s, anfitrion, servicio).raiz;
    }

    private static final class Pantalla {

        static final String SIN_HISTORIAL = "Aún no se ha generado ninguna interpretación de IA para este análisis.\n\n"
                + "Pulsa «Generar interpretación» para crear la primera.";

        final BorderPane raiz = new BorderPane();
        final Solicitud s;
        final Anfitrion anfitrion;
        final InterpretacionesServicio servicio;
        final List<InterpretacionGuardada> historial = new ArrayList<>();

        final TextArea txtInforme = new TextArea();
        final TextArea txtInterpretacion = new TextArea();
        final ComboBox<String> cbHistorial = new ComboBox<>();
        final Button bGenerar = new Button("Generar interpretación", new FontIcon("mdi2r-robot-outline"));
        final Button bCopiar = new Button("Copiar", new FontIcon("mdi2c-content-copy"));
        final Button bPdf = new Button("Reporte PDF", new FontIcon("mdi2f-file-pdf-box"));
        final CheckBox chkIncluir = new CheckBox();
        final Button bVerificar = new Button("Verificar", new FontIcon("mdi2s-shield-check-outline"));
        final Button bBitacora = new Button("Verificaciones", new FontIcon("mdi2c-clipboard-text-search-outline"));
        final Label lblVeredicto = new Label();
        final Hyperlink lnkDetalle = new Hyperlink("Ver detalle");
        final HBox filaVeredicto = new HBox(6);
        final Label lblDetalle = new Label();
        final javafx.scene.control.ScrollPane panelDetalle = new javafx.scene.control.ScrollPane(lblDetalle);
        boolean ocupado;

        Pantalla(Solicitud s, Anfitrion anfitrion, InterpretacionesServicio servicio) {
            this.s = s;
            this.anfitrion = anfitrion;
            this.servicio = servicio;
            construir();
            cargarHistorial(0);
        }

        private void construir() {
            FontIcon icono = new FontIcon("mdi2r-robot-outline");
            icono.setIconSize(26);
            icono.getStyleClass().add("icono-titulo");
            Label titulo = new Label("Interpretación de IA" + (s.cultivo().isEmpty() ? "" : "  —  " + s.cultivo()));
            titulo.getStyleClass().add("title-3");
            DocumentoInterpretacion d = s.documento();
            Label sub = new Label(d.subtitulo());
            sub.getStyleClass().add("text-muted");
            HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
            cabeza.setAlignment(Pos.CENTER_LEFT);
            BorderPane.setMargin(cabeza, new Insets(0, 0, 10, 0));
            raiz.setTop(cabeza);

            // Arriba: diagnóstico por reglas (columnas alineadas: monoespaciado y sin ajuste de línea).
            txtInforme.setEditable(false);
            txtInforme.setWrapText(false);
            txtInforme.setText(s.informeBase());
            txtInforme.setStyle("-fx-font-family: 'monospace'; -fx-font-size: 12px;");
            Label lInforme = new Label("Diagnóstico por reglas (se envía como base a la IA)");
            lInforme.getStyleClass().add("text-bold");
            VBox arriba = new VBox(4, lInforme, txtInforme);
            VBox.setVgrow(txtInforme, Priority.ALWAYS);

            // Abajo: interpretación, barra, historial y veredicto.
            bGenerar.getStyleClass().add("accent");
            bGenerar.setTooltip(new Tooltip("Manda el diagnóstico a la IA y guarda la interpretación en el historial"));
            bCopiar.setTooltip(new Tooltip("Copia la interpretación al portapapeles"));
            bPdf.setTooltip(new Tooltip("Reporte PDF de la interpretación seleccionada en el historial"));
            chkIncluir.setText(s.tipo().etiquetaIncluir());
            chkIncluir.setSelected(true);
            chkIncluir.setTooltip(new Tooltip("Une al PDF el documento que se interpreta: primero el documento y "
                    + "luego su interpretación.\nEl documento se arma desde lo GUARDADO en la base de datos."));
            boolean hayDoc = anfitrion.hayDocumento();
            chkIncluir.setVisible(hayDoc);
            chkIncluir.setManaged(hayDoc);
            bBitacora.setTooltip(new Tooltip("Bitácora de las verificaciones guardadas de este caso: qué se verificó, "
                    + "quién la auditó, qué contestó y cuánto costó.\nSolo lee lo guardado: no consume IA."));
            bGenerar.setOnAction(e -> generar());
            bCopiar.setOnAction(e -> copiar());
            bPdf.setOnAction(e -> reportePdf());
            bVerificar.setOnAction(e -> verificar());
            bBitacora.setOnAction(e -> anfitrion.abrirBitacora(VentanaFX.de(raiz).map(w -> (Window) w).orElse(null),
                    idEnPantalla()));
            HBox barra = new HBox(8, bGenerar, bCopiar, bPdf, chkIncluir, new Region(), bVerificar, bBitacora);
            HBox.setHgrow(barra.getChildren().get(4), Priority.ALWAYS);
            barra.setAlignment(Pos.CENTER_LEFT);

            cbHistorial.setMaxWidth(Double.MAX_VALUE);
            cbHistorial.setPromptText("Sin interpretaciones guardadas");
            cbHistorial.getSelectionModel().selectedIndexProperty().addListener((o, a, b) -> alElegir(b.intValue()));
            Label lHist = new Label("Historial");
            HBox filaHist = new HBox(8, lHist, cbHistorial);
            HBox.setHgrow(cbHistorial, Priority.ALWAYS);
            filaHist.setAlignment(Pos.CENTER_LEFT);

            lblVeredicto.setWrapText(true);
            lnkDetalle.setVisible(false);
            lnkDetalle.setManaged(false);
            lnkDetalle.setOnAction(e -> mostrarDetalle(!panelDetalle.isVisible()));
            lblDetalle.setWrapText(true);
            lblDetalle.getStyleClass().add("text-muted");
            mostrarDetalle(false);
            filaVeredicto.getChildren().setAll(lblVeredicto, lnkDetalle);
            filaVeredicto.setAlignment(Pos.CENTER_LEFT);

            txtInterpretacion.setEditable(false);
            txtInterpretacion.setWrapText(true);
            txtInterpretacion.setStyle("-fx-font-size: 13px;");
            Label lIA = new Label("Interpretación de IA");
            lIA.getStyleClass().add("text-bold");
            panelDetalle.setFitToWidth(true);
            panelDetalle.setMinHeight(Region.USE_PREF_SIZE);
            // Alto del detalle = su texto, hasta 160 px (después, desplazamiento).
            lblDetalle.heightProperty().addListener((o, a, b) ->
                    panelDetalle.setPrefViewportHeight(Math.min(b.doubleValue() + 2, 160)));
            VBox abajo = new VBox(6, lIA, barra, filaHist, filaVeredicto, panelDetalle, txtInterpretacion);
            VBox.setVgrow(txtInterpretacion, Priority.ALWAYS);

            SplitPane split = new SplitPane(arriba, abajo);
            split.setOrientation(Orientation.VERTICAL);
            DivisorFX.recordar(split, "interpretacionIA", 0.40);
            raiz.setCenter(split);

            Button bCerrar = new Button("Cerrar");
            bCerrar.setCancelButton(true);
            bCerrar.setOnAction(e -> VentanaFX.cerrarVentanaDe(raiz));
            HBox pie = new HBox(bCerrar);
            pie.setAlignment(Pos.CENTER_RIGHT);
            BorderPane.setMargin(pie, new Insets(10, 0, 0, 0));
            raiz.setBottom(pie);
            raiz.setPadding(new Insets(14));
            raiz.setPrefSize(900, 720);
        }

        // ---- historial ----

        /** Recarga el historial y deja seleccionada la interpretación {@code idElegir} (0: la más reciente). */
        private void cargarHistorial(int idElegir) {
            TareaFX.ejecutar(() -> servicio.historial(s.tipo(), s.idAnalisis()), h -> {
                historial.clear();
                historial.addAll(h);
                cbHistorial.getItems().setAll(h.stream().map(InterpretacionGuardada::etiqueta).toList());
                int idx = 0;
                for (int i = 0; i < h.size(); i++) {
                    if (h.get(i).id() == idElegir) {
                        idx = i;
                    }
                }
                if (h.isEmpty()) {
                    txtInterpretacion.setText(SIN_HISTORIAL);
                    alElegir(-1);
                } else if (cbHistorial.getSelectionModel().getSelectedIndex() == idx) {
                    alElegir(idx);
                } else {
                    cbHistorial.getSelectionModel().select(idx);
                }
            }, err -> {
                DialogosFX.fallo(raiz, "cargar el historial de interpretaciones", err);
                alElegir(-1);
            });
        }

        private void alElegir(int idx) {
            InterpretacionGuardada g = idx >= 0 && idx < historial.size() ? historial.get(idx) : null;
            if (g != null) {
                txtInterpretacion.setText(g.texto());
                txtInterpretacion.positionCaret(0);
                txtInterpretacion.setScrollTop(0);
            }
            pintarVeredicto(null, null);
            if (g != null) {
                int id = g.id();
                TareaFX.ejecutar(() -> anfitrion.verificacionGuardada(id), v -> {
                    if (id == idEnPantalla()) {
                        v.ifPresent(x -> pintarVeredicto(x, null));
                    }
                }, err -> { });
            }
            actualizar();
        }

        private InterpretacionGuardada seleccionada() {
            int idx = cbHistorial.getSelectionModel().getSelectedIndex();
            return idx >= 0 && idx < historial.size() ? historial.get(idx) : null;
        }

        private int idEnPantalla() {
            return InterpretacionesServicio.idEnPantalla(seleccionada(), txtInterpretacion.getText());
        }

        private void actualizar() {
            boolean hay = seleccionada() != null;
            bGenerar.setDisable(ocupado);
            cbHistorial.setDisable(ocupado || !hay);
            bCopiar.setDisable(ocupado || !hay);
            bPdf.setDisable(ocupado || !hay);
            chkIncluir.setDisable(ocupado || !hay);
            bVerificar.setDisable(ocupado || idEnPantalla() <= 0);
            bVerificar.setTooltip(new Tooltip(idEnPantalla() > 0
                    ? "Pregunta al auditor (Jev) si lo que afirma la interpretación se sostiene en el diagnóstico.\n"
                            + "Si no hay llave de Jev, revisa el proveedor activo y lo anota (revisión débil).\n"
                            + "Cuesta una llamada al modelo, no cambia el texto y nunca bloquea."
                    : "Se habilita cuando el texto es una interpretación guardada en el historial."));
        }

        // ---- generar ----

        private void generar() {
            try {
                InterpretacionesServicio.exigirDiagnostico(s.informeBase());
            } catch (ErrorNegocio ex) {
                DialogosFX.avisar(raiz, "Sin diagnóstico", ex.getMessage());
                return;
            }
            if (!anfitrion.iaHabilitada()) {
                DialogosFX.avisar(raiz, "IA no habilitada",
                        "Las funciones de IA no están habilitadas.\nActívalas en Sistema → Configuración de IA.");
                return;
            }
            Optional<String> aviso = InterpretacionesServicio.avisoRepetida(historial, s.informeBase(),
                    anfitrion.modeloActual());
            if (aviso.isPresent()) {
                DialogosFX.confirmar(raiz, "Interpretación ya existente", aviso.get(), "Generar", false,
                        this::generarYa);
            } else {
                generarYa();
            }
        }

        private record Generada(String texto, InterpretacionGuardada guardada, Exception errorAlGuardar) {
        }

        private void generarYa() {
            ocupado = true;
            bGenerar.setText("Generando…");
            pintarVeredicto(null, null);
            txtInterpretacion.setText("Generando interpretación, espera un momento...");
            actualizar();
            String modelo = anfitrion.modeloActual();
            TareaFX.ejecutar(() -> {
                String texto = anfitrion.generar(s.informeBase());
                try {
                    return new Generada(texto, servicio.guardar(s.tipo(), s.idAnalisis(), modelo, s.informeBase(),
                            texto, s.promptClave(), s.promptVersion()), null);
                } catch (Exception ex) {
                    return new Generada(texto, null, ex);
                }
            }, g -> {
                terminar();
                if (g.guardada() != null) {
                    cargarHistorial(g.guardada().id());
                } else {
                    txtInterpretacion.setText(g.texto());
                    actualizar();
                    DialogosFX.avisar(raiz, "Aviso", "La interpretación se generó pero no se pudo guardar en el "
                            + "historial:\n" + g.errorAlGuardar().getMessage());
                }
            }, err -> {
                terminar();
                InterpretacionGuardada sel = seleccionada();
                txtInterpretacion.setText(sel == null ? SIN_HISTORIAL : sel.texto());
                actualizar();
                Aviso a = anfitrion.describirError(err, "generar la interpretación de IA");
                if (a.advertencia()) {
                    DialogosFX.avisar(raiz, a.titulo(), a.mensaje());
                } else {
                    DialogosFX.error(raiz, a.titulo(), a.mensaje(), null);
                }
            });
        }

        private void terminar() {
            ocupado = false;
            bGenerar.setText("Generar interpretación");
        }

        // ---- copiar y PDF ----

        private void copiar() {
            String t = txtInterpretacion.getText();
            if (t != null && !t.isBlank()) {
                ClipboardContent c = new ClipboardContent();
                c.putString(t);
                Clipboard.getSystemClipboard().setContent(c);
                DialogosFX.notificar(raiz, "Interpretación copiada al portapapeles.");
            }
        }

        private void reportePdf() {
            InterpretacionGuardada g = seleccionada();
            if (g == null) {
                DialogosFX.avisar(raiz, "Sin interpretación",
                        "Primero genera (o selecciona en el historial) una interpretación de IA para poder reportarla.");
                return;
            }
            boolean incluir = chkIncluir.isVisible() && chkIncluir.isSelected();
            bPdf.setDisable(true);
            TareaFX.ejecutar(() -> anfitrion.reportePdf(g, incluir), aviso -> {
                actualizar();
                aviso.ifPresent(m -> DialogosFX.avisar(raiz, s.tipo().etiquetaIncluir(),
                        "No se pudo anexar el documento interpretado; se muestra solo la interpretación.\n" + m));
            }, err -> {
                actualizar();
                DialogosFX.fallo(raiz, "generar el reporte PDF", err);
            });
        }

        // ---- verificar ----

        private void verificar() {
            int id = idEnPantalla();
            String texto = txtInterpretacion.getText();
            if (id <= 0) {
                return;
            }
            bVerificar.setDisable(true);
            TareaFX.ejecutar(() -> anfitrion.avisoYaVerificada(id, texto), aviso -> {
                if (aviso.isPresent()) {
                    DialogosFX.confirmar(raiz, "Interpretación ya verificada", aviso.get(), "Verificar otra vez", false,
                            () -> verificarYa(id, texto), this::actualizar);
                } else {
                    verificarYa(id, texto);
                }
            }, err -> verificarYa(id, texto));
        }

        private void verificarYa(int id, String texto) {
            ocupado = true;
            bVerificar.setText("Verificando…");
            actualizar();
            pintarVeredicto(null, "Preguntando al auditor… (una llamada, ~2 s)");
            TareaFX.ejecutar(() -> anfitrion.verificar(texto, id), v -> {
                ocupado = false;
                bVerificar.setText("Verificar");
                actualizar();
                pintarVeredicto(v, null);
            }, err -> {
                ocupado = false;
                bVerificar.setText("Verificar");
                actualizar();
                pintarVeredicto(new Veredicto("No se pudo verificar: " + err.getMessage()
                        + " (la interpretación queda igual, sin veredicto)", "", Nivel.SIN_VERIFICAR), null);
            });
        }

        private void pintarVeredicto(Veredicto v, String enCurso) {
            lblVeredicto.getStyleClass().removeAll("revision-ok", "revision-aviso", "text-muted");
            mostrarDetalle(false);
            if (v == null) {
                lblVeredicto.setText(enCurso == null ? "" : enCurso);
                lblVeredicto.setGraphic(null);
                lblVeredicto.getStyleClass().add("text-muted");
                lnkDetalle.setVisible(false);
                lnkDetalle.setManaged(false);
                filaVeredicto.setVisible(enCurso != null);
                filaVeredicto.setManaged(enCurso != null);
                return;
            }
            filaVeredicto.setVisible(true);
            filaVeredicto.setManaged(true);
            boolean ok = v.nivel() == Nivel.INDEPENDIENTE;
            lblVeredicto.getStyleClass().add(ok ? "revision-ok" : "revision-aviso");
            FontIcon ic = new FontIcon(ok ? "mdi2s-shield-check" : "mdi2s-shield-alert-outline");
            lblVeredicto.setGraphic(ic);
            lblVeredicto.setText(v.resumen());
            lblDetalle.setText(v.detalle() == null ? "" : v.detalle());
            boolean hayDetalle = v.detalle() != null && !v.detalle().isBlank();
            lnkDetalle.setVisible(hayDetalle);
            lnkDetalle.setManaged(hayDetalle);
        }

        private void mostrarDetalle(boolean ver) {
            lblDetalle.setVisible(ver);
            panelDetalle.setVisible(ver);
            panelDetalle.setManaged(ver);
            lnkDetalle.setText(ver ? "Ocultar detalle" : "Ver detalle");
        }
    }
}
