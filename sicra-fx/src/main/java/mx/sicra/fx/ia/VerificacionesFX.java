package mx.sicra.fx.ia;

import java.awt.Window;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import javax.swing.SwingUtilities;
import mx.sicra.core.ia.verificacion.CasoVerificacion;
import mx.sicra.core.ia.verificacion.FiltroVerificaciones;
import mx.sicra.core.ia.verificacion.RedaccionVerificacion;
import mx.sicra.core.ia.verificacion.TotalesVerificaciones;
import mx.sicra.core.ia.verificacion.VerificacionGuardada;
import mx.sicra.core.ia.verificacion.VerificacionesDAO;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Bitácora de las verificaciones de interpretaciones de IA en JavaFX: filtros, tabla de lo verificado (quién auditó,
 * qué contestó, dónde hubo problema, cuánto costó), la ficha del veredicto seleccionado y el reporte PDF. Solo lee lo
 * guardado: no consume IA. No modal y una sola a la vez. Sustituye a {@code interfaces.VerificacionesIAUI} (queda de
 * respaldo).
 */
public final class VerificacionesFX {

    /** Lo que pone SiCRA: el reporte PDF de lo listado (corre fuera del hilo de JavaFX). */
    public interface Anfitrion {
        void reportePdf(List<VerificacionGuardada> filas, FiltroVerificaciones filtro, String razonSocial)
                throws Exception;
    }

    /** Desde dónde se abre: el caso que se estaba viendo y la interpretación a seleccionar (0 = ninguna). */
    public record Solicitud(String razonSocial, String casoInicial, int idInterpretacionInicial) {
        public Solicitud {
            razonSocial = razonSocial == null || razonSocial.isBlank() ? "SiCRA" : razonSocial;
            casoInicial = casoInicial == null ? "" : casoInicial;
        }
    }

    private static WeakReference<VentanaFX> abierta = new WeakReference<>(null);

    private VerificacionesFX() {
    }

    /**
     * Abre la bitácora. Si ya había una se cierra y se abre con el caso de quien llama (no se deja a la vista el
     * filtro de otra pantalla). Desde el hilo de Swing.
     */
    public static void abrir(Window duenio, TemaVisual tema, Solicitud s, Anfitrion anfitrion) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        VentanaFX previa = abierta.get();
        if (previa != null && previa.isDisplayable()) {
            previa.dispose();
        }
        VentanaFX v = new VentanaFX(duenio, "Verificaciones de interpretaciones de IA — " + s.razonSocial(), false)
                .temaAyuda("VerificacionIA");
        abierta = new WeakReference<>(v);
        v.mostrar(() -> new Pantalla(s, anfitrion, new VerificacionesDAO()).raiz);
    }

    /** Para pruebas: la raíz con otro DAO. */
    static Parent paraPrueba(Solicitud s, Anfitrion anfitrion, VerificacionesDAO dao) {
        return new Pantalla(s, anfitrion, dao).raiz;
    }

    /** Una fila de la tabla: la verificación y sus preguntas marcadas en una línea. */
    private record Fila(VerificacionGuardada r, String marcadas) {
    }

    private static final class Pantalla {

        static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        final BorderPane raiz = new BorderPane();
        final Solicitud s;
        final Anfitrion anfitrion;
        final VerificacionesDAO dao;
        final ComboBox<String> cbCaso = new ComboBox<>();
        final DatePicker dpDesde = fecha();
        final DatePicker dpHasta = fecha();
        final CheckBox chkObs = new CheckBox("Solo con observaciones");
        final TablaFX<Fila> tabla = new TablaFX<>();
        final VBox ficha = new VBox(2);
        final Label lblConteo = new Label();
        final Button bPdf = new Button("Reporte PDF", new FontIcon("mdi2f-file-pdf-box"));
        boolean primeraCarga = true;

        Pantalla(Solicitud s, Anfitrion anfitrion, VerificacionesDAO dao) {
            this.s = s;
            this.anfitrion = anfitrion;
            this.dao = dao;
            construir();
            buscar();
        }

        private static DatePicker fecha() {
            DatePicker d = new DatePicker();
            d.setPromptText("dd/mm/aaaa");
            d.setPrefWidth(135);
            d.setConverter(new StringConverter<>() {
                @Override
                public String toString(LocalDate f) {
                    return f == null ? "" : DIA.format(f);
                }

                @Override
                public LocalDate fromString(String t) {
                    try {
                        return t == null || t.isBlank() ? null : LocalDate.parse(t.trim(), DIA);
                    } catch (Exception e) {
                        return null;
                    }
                }
            });
            return d;
        }

        private void construir() {
            FontIcon icono = new FontIcon("mdi2c-clipboard-text-search-outline");
            icono.setIconSize(26);
            icono.getStyleClass().add("icono-titulo");
            Label titulo = new Label("Verificaciones de interpretaciones de IA");
            titulo.getStyleClass().add("title-3");
            Label sub = new Label(s.razonSocial() + "  ·  lo que contestó el auditor en cada verificación guardada "
                    + "(solo lee: no consume IA)");
            sub.getStyleClass().add("text-muted");
            HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
            cabeza.setAlignment(Pos.CENTER_LEFT);

            // Filtros
            cbCaso.getItems().add("Todos los casos");
            for (CasoVerificacion c : CasoVerificacion.values()) {
                cbCaso.getItems().add(c.etiqueta());
            }
            cbCaso.getSelectionModel().select(0);
            for (CasoVerificacion c : CasoVerificacion.values()) {
                if (c.clave().equals(s.casoInicial())) {
                    cbCaso.getSelectionModel().select(c.etiqueta());
                }
            }
            chkObs.setTooltip(new Tooltip("Verificaciones donde el auditor marcó algo: lo que se quiere revisar al "
                    + "auditar el trabajo del modelo."));
            Button bBuscar = new Button("Buscar", new FontIcon("mdi2m-magnify"));
            bBuscar.setDefaultButton(true);
            bBuscar.setOnAction(e -> buscar());
            Button bLimpiar = new Button("Limpiar", new FontIcon("mdi2f-filter-remove-outline"));
            bLimpiar.setOnAction(e -> {
                cbCaso.getSelectionModel().select(0);
                dpDesde.setValue(null);
                dpHasta.setValue(null);
                chkObs.setSelected(false);
                buscar();
            });
            HBox filtros = new HBox(8, new Label("Caso"), cbCaso, new Label("Desde"), dpDesde, new Label("Hasta"),
                    dpHasta, chkObs, bBuscar, bLimpiar);
            filtros.setAlignment(Pos.CENTER_LEFT);
            VBox arriba = new VBox(12, cabeza, filtros);
            BorderPane.setMargin(arriba, new Insets(0, 0, 10, 0));
            raiz.setTop(arriba);

            // Tabla
            SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy HH:mm");
            ancho(coloreada("Fecha / hora", f -> f.r().fecha == null ? "" : fmt.format(f.r().fecha), f -> null), 125);
            ancho(coloreada("Caso", f -> f.r().casoLegible(), f -> null), 145);
            ancho(coloreada("Interpret.", f -> f.r().idInterpretacion > 0
                    ? "#" + f.r().idInterpretacion : "sin ligar", f -> null), 72);
            ancho(coloreada("Estado", f -> f.r().estadoLegible(),
                    f -> "VERIFICADO_INDEPENDIENTE".equals(f.r().anotacion) ? "revision-ok" : "revision-aviso"), 215);
            ancho(coloreada("Auditor", f -> RedaccionVerificacion.nombreAuditor(f.r().backend), f -> null), 105);
            ancho(coloreada("Modelo", f -> f.r().modelo, f -> null), 100);
            ancho(coloreada("Contestó", f -> f.r().preguntas > 0
                    ? f.r().respuestas + "/" + f.r().preguntas : "—", f -> null), 75);
            ancho(coloreada("Obs.", f -> f.r().marcas > 0 ? String.valueOf(f.r().marcas) : "—",
                    f -> f.r().marcas > 0 ? "revision-aviso" : "text-muted"), 50);
            ancho(coloreada("Dónde hubo problema", Fila::marcadas,
                    f -> "—".equals(f.marcadas()) ? "text-muted" : "revision-aviso"), 245);
            ancho(coloreada("Costo", f -> RedaccionVerificacion.costoLegible(f.r().costoUsd), f -> null), 105);
            ancho(coloreada("La pidió", f -> f.r().usuario, f -> null), 150);
            tabla.setMensajeVacio("Con estos filtros no hay verificaciones guardadas.");
            tabla.seleccionado().addListener((o, a, b) -> mostrarFicha(b));

            // Ficha del veredicto
            Label lFicha = new Label("Detalle del veredicto seleccionado (leído de lo guardado, sin volver a "
                    + "consultar al auditor)");
            lFicha.getStyleClass().add("text-bold");
            ficha.setPadding(new Insets(6, 8, 6, 8));
            ScrollPane sp = new ScrollPane(ficha);
            sp.setFitToWidth(true);
            VBox abajo = new VBox(4, lFicha, sp);
            VBox.setVgrow(sp, Priority.ALWAYS);

            SplitPane split = new SplitPane(tabla, abajo);
            split.setOrientation(Orientation.VERTICAL);
            DivisorFX.recordar(split, "verificacionesIA", 0.45);
            raiz.setCenter(split);

            // Pie
            lblConteo.setWrapText(true);
            lblConteo.getStyleClass().add("text-muted");
            bPdf.setTooltip(new Tooltip("Reporte con la tabla de lo verificado y el detalle de cada verificación "
                    + "que dejó observaciones.\nSe arma con lo guardado: no consume IA."));
            bPdf.setOnAction(e -> reportePdf());
            Button bCerrar = new Button("Cerrar");
            bCerrar.setCancelButton(true);
            bCerrar.setOnAction(e -> VentanaFX.cerrarVentanaDe(raiz));
            bPdf.setMinWidth(Region.USE_PREF_SIZE);
            bCerrar.setMinWidth(Region.USE_PREF_SIZE);
            lblConteo.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(lblConteo, Priority.ALWAYS);
            HBox pie = new HBox(8, lblConteo, bPdf, bCerrar);
            pie.setAlignment(Pos.CENTER_LEFT);
            BorderPane.setMargin(pie, new Insets(10, 0, 0, 0));
            raiz.setBottom(pie);
            raiz.setPadding(new Insets(14));
            raiz.setPrefSize(1380, 780);
        }

        private static void ancho(TableColumn<?, ?> c, double ancho) {
            c.setPrefWidth(ancho);
        }

        /** Columna de texto con globo (texto completo) y color según la fila (revision-ok / revision-aviso / text-muted; null = sin color). */
        private TableColumn<Fila, String> coloreada(String titulo, Function<Fila, String> valor,
                Function<Fila, String> clase) {
            TableColumn<Fila, String> c = tabla.columnaTexto(titulo, valor);
            c.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String t, boolean vacia) {
                    super.updateItem(t, vacia);
                    getStyleClass().removeAll("revision-ok", "revision-aviso", "text-muted");
                    Fila f = vacia || getTableRow() == null ? null : getTableRow().getItem();
                    setText(vacia ? null : t);
                    setTooltip(vacia || t == null || t.isBlank() ? null : new Tooltip(t));
                    String cl = f == null ? null : clase.apply(f);
                    if (cl != null) {
                        getStyleClass().add(cl);
                    }
                }
            });
            return c;
        }

        private FiltroVerificaciones filtro() {
            FiltroVerificaciones f = new FiltroVerificaciones();
            int idx = cbCaso.getSelectionModel().getSelectedIndex();
            f.tipoCaso = idx <= 0 ? "" : CasoVerificacion.values()[idx - 1].clave();
            f.fechaDesde = dpDesde.getValue();
            f.fechaHasta = dpHasta.getValue();
            f.soloConObservaciones = chkObs.isSelected();
            return f;
        }

        private record Consulta(List<VerificacionGuardada> filas, Map<Integer, List<String>> marcadas) {
        }

        private void buscar() {
            FiltroVerificaciones f = filtro();
            lblConteo.setText("Consultando…");
            TareaFX.ejecutar(() -> {
                List<VerificacionGuardada> filas = dao.listar(f);
                return new Consulta(filas, dao.marcadasPorId(filas));
            }, c -> {
                tabla.setDatos(c.filas().stream().map(r -> new Fila(r, String.join(" · ",
                        c.marcadas().getOrDefault(r.id, List.of())).replaceAll("^$", "—"))).toList());
                String resumen = TotalesVerificaciones.de(c.filas()).resumen();
                if (c.filas().size() >= f.limite) {
                    resumen += "  ·  tope de la consulta alcanzado: acote los filtros";
                }
                lblConteo.setText(resumen);
                bPdf.setDisable(c.filas().isEmpty());
                int idInterp = primeraCarga ? s.idInterpretacionInicial() : 0;
                primeraCarga = false;
                boolean elegida = idInterp > 0 && tabla.seleccionar(x -> x.r().idInterpretacion == idInterp);
                if (!elegida && !tabla.getItems().isEmpty()) {
                    tabla.getSelectionModel().select(0);
                }
                if (tabla.getItems().isEmpty()) {
                    mostrarFicha(null);
                }
            }, err -> {
                tabla.setDatos(List.of());
                lblConteo.setText("");
                bPdf.setDisable(true);
                DialogosFX.fallo(raiz, "leer las verificaciones guardadas", err);
            });
        }

        private void mostrarFicha(Fila f) {
            ficha.getChildren().clear();
            if (f == null) {
                renglon("Con estos filtros no hay verificaciones guardadas.", false);
                renglon("", false);
                renglon("Las verificaciones se guardan con el botón «Verificar» de la ventana de la interpretación "
                        + "(suelo, foliar, alertas, aplicación), en la pestaña «5. Interpretación IA» del seguimiento "
                        + "nutricional, o automáticamente al generar el reporte del Tren.", false);
                return;
            }
            int id = f.r().id;
            TareaFX.ejecutar(() -> java.util.Optional.ofNullable(dao.obtener(id)), r -> {
                Fila actual = tabla.seleccionado().get();
                if (actual == null || actual.r().id != id) {
                    return;   // ya se eligió otra fila
                }
                ficha.getChildren().clear();
                if (r.isEmpty()) {
                    renglon("Verificación #" + id + ": no se pudo leer el detalle guardado.", false);
                    return;
                }
                VerificacionGuardada v = r.get();
                SimpleDateFormat fmt = new SimpleDateFormat("dd/MM/yyyy HH:mm");
                renglon("#" + v.id + "  ·  " + (v.fecha == null ? "" : fmt.format(v.fecha)) + "  ·  "
                        + v.casoLegible() + "  ·  " + v.interpretacionEtiqueta(), true);
                renglon("", false);
                for (String l : v.fichaLineas()) {
                    // Los encabezados de la ficha vienen en MAYÚSCULAS: se resaltan.
                    boolean encabezado = !l.isBlank() && !l.startsWith(" ") && l.equals(l.toUpperCase())
                            && l.chars().anyMatch(Character::isLetter);
                    renglon(l, encabezado);
                }
            }, err -> renglon("No se pudo leer el detalle: " + err.getMessage(), false));
        }

        private void renglon(String texto, boolean negrita) {
            Label l = new Label(texto.isEmpty() ? " " : texto);
            l.setWrapText(true);
            l.setMinHeight(Region.USE_PREF_SIZE);
            if (negrita) {
                l.getStyleClass().add("text-bold");
                VBox.setMargin(l, new Insets(4, 0, 0, 0));
            }
            if (texto.contains("<<< MARCADA")) {
                l.getStyleClass().add("revision-aviso");
            }
            ficha.getChildren().add(l);
        }

        private void reportePdf() {
            List<VerificacionGuardada> filas = tabla.getDatos().stream().map(Fila::r).toList();
            if (filas.isEmpty()) {
                DialogosFX.avisar(raiz, "Sin datos", "No hay verificaciones para reportar con los filtros actuales.");
                return;
            }
            FiltroVerificaciones f = filtro();
            bPdf.setDisable(true);
            String textoBoton = bPdf.getText();
            bPdf.setText("Generando…");
            TareaFX.ejecutar(() -> {
                anfitrion.reportePdf(filas, f, s.razonSocial());
                return Boolean.TRUE;
            }, ok -> {
                bPdf.setText(textoBoton);
                bPdf.setDisable(false);
            }, err -> {
                bPdf.setText(textoBoton);
                bPdf.setDisable(false);
                DialogosFX.fallo(raiz, "generar el reporte de verificaciones", err);
            });
        }
    }

    /** Para quien llama desde Swing y no sabe si está en el hilo correcto. */
    public static void abrirEnSwing(Window duenio, TemaVisual tema, Solicitud s, Anfitrion anfitrion) {
        if (SwingUtilities.isEventDispatchThread()) {
            abrir(duenio, tema, s, anfitrion);
        } else {
            SwingUtilities.invokeLater(() -> abrir(duenio, tema, s, anfitrion));
        }
    }
}
