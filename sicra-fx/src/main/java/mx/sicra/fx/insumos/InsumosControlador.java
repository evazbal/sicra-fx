package mx.sicra.fx.insumos;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.stage.FileChooser;
import mx.sicra.core.insumos.catalogo.FichaInsumo;
import mx.sicra.core.insumos.catalogo.InsumoIncompleto;
import mx.sicra.core.insumos.catalogo.InsumoListado;
import mx.sicra.core.insumos.catalogo.InsumosCatalogoServicio;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.DivisorFX;
import mx.sicra.fx.componentes.TablaFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Controlador del catálogo de Insumos (PLAN «Diseño del catálogo de Insumos»): lista con búsqueda y de baja,
 * detalle en pestañas, alta/edición, baja/reactivar, ficha técnica, mezcla y reportes.
 */
public class InsumosControlador {

    @FXML private SplitPane split;
    @FXML private atlantafx.base.controls.CustomTextField txtBuscar;
    @FXML private CheckBox chkInactivos;
    @FXML private Label lblConteo;
    @FXML private TablaFX<InsumoListado> tabla;
    @FXML private Label lblTitulo;
    @FXML private FormularioInsumoFX formulario;
    @FXML private MenuButton btnReportes;
    @FXML private BarraAccionesFX barra;
    private final Button btnEstado = new Button();

    private final InsumosCatalogoServicio servicio = new InsumosCatalogoServicio();
    private final FormularioInsumo form = new FormularioInsumo();
    private final ObjectProperty<FichaInsumo> seleccionado = new SimpleObjectProperty<>();
    private final BooleanProperty ocupado = new SimpleBooleanProperty();
    private OpcionesInsumos opciones = OpcionesInsumos.minimas();
    private int pedidoDetalle;
    /** Insumo a seleccionar cuando la lista se recargue al marcar «Mostrar de baja». */
    private int pendiente;

    /** Llamar justo después de cargar el FXML. */
    void configurar(OpcionesInsumos op) {
        this.opciones = op;
        btnReportes.getItems().clear();
        if (op.reporte() != null) {
            btnReportes.getItems().addAll(reporte("Por categoría (RP-128)", "Insumos.jasper"),
                    reporte("Por fabricante (RP-129)", "InsumosPorFabricante.jasper"),
                    reporte("Inventario", "Inventario.jasper"), new SeparatorMenuItem());
        }
        MenuItem incompletos = new MenuItem("Datos fisicoquímicos incompletos (para la IA)");
        incompletos.setOnAction(e -> mostrarIncompletos());
        btnReportes.getItems().add(incompletos);
        formulario.btnCatalogoIA.setVisible(op.catalogoIngredientes() != null);
        formulario.btnCatalogoIA.setManaged(op.catalogoIngredientes() != null);
        cargarCatalogos(op.idSeleccionar());
    }

    /** Selecciona un insumo (p. ej. «Ir a corregir» con la ventana ya abierta). */
    void irA(int idInsumo) {
        if (idInsumo <= 0) {
            return;
        }
        txtBuscar.clear();
        if (!tabla.seleccionar(f -> f.id() == idInsumo)) {
            if (chkInactivos.isSelected()) {
                cargar(idInsumo);
            } else {
                pendiente = idInsumo;
                chkInactivos.setSelected(true);   // puede estar de baja
            }
        }
    }

    @FXML
    private void initialize() {
        var id = tabla.columnaTexto("ID", f -> String.valueOf(f.id()));
        id.setComparator(Comparator.comparingInt(Integer::parseInt));
        id.getStyleClass().add("alinear-derecha");
        id.setPrefWidth(60);
        tabla.columnaTexto("Nombre", InsumoListado::nombre).setPrefWidth(240);
        columnaFicha();
        tabla.columnaTexto("Marca", f -> n(f.fabricante())).setPrefWidth(120);
        tabla.columnaTexto("Categoría", f -> n(f.categoria())).setPrefWidth(160);
        tabla.columnaTexto("Estado", InsumosControlador::estado).setPrefWidth(110);
        tabla.setFilaAtenuada(f -> !f.activo());
        FontIcon limpiar = new FontIcon("mdi2c-close-circle");
        limpiar.getStyleClass().add("icono-limpiar");
        javafx.scene.control.Tooltip.install(limpiar, new javafx.scene.control.Tooltip("Limpiar búsqueda"));
        limpiar.setCursor(javafx.scene.Cursor.HAND);
        limpiar.visibleProperty().bind(txtBuscar.textProperty().isNotEmpty());
        limpiar.setOnMouseClicked(e -> {
            txtBuscar.clear();
            txtBuscar.requestFocus();
        });
        txtBuscar.setRight(limpiar);
        tabla.filtrarCon(txtBuscar.textProperty(), f -> f.id() + " " + f.nombre() + " " + n(f.fabricante()) + " "
                + n(f.categoria()) + " " + n(f.ingredienteActivoTexto()) + " " + estado(f));
        tabla.setMensajeVacio("Cargando insumos…");
        lblConteo.textProperty().bind(Bindings.createStringBinding(() -> {
            int k = tabla.filasVisibles().get();
            return k + (k == 1 ? " insumo" : " insumos");
        }, tabla.filasVisibles()));
        tabla.seleccionado().addListener((o, antes, f) -> {
            if (f != null && (antes == null || f.id() != antes.id())) {
                cargarDetalle(f.id());
            }
        });
        tabla.setAlActivar(f -> {
            if (f.tieneFicha()) {
                verFicha();
            } else {
                formulario.campoNombre().requestFocus();
            }
        });
        chkInactivos.selectedProperty().addListener((o, a, b) -> {
            int id2 = pendiente != 0 ? pendiente : idSeleccionado();
            pendiente = 0;
            cargar(id2);
        });

        formulario.enlazar(form);
        lblTitulo.textProperty().bind(Bindings.createStringBinding(() -> {
            FichaInsumo f = seleccionado.get();
            return f == null ? "Nuevo insumo" : f.datos().nombre() + "  ·  ID " + f.id() + (f.activo() ? "" : "  (de baja)");
        }, seleccionado));
        DivisorFX.recordar(split, "catalogo-insumos", 0.55);

        BooleanBinding puedeGuardar = form.sucioProperty().and(form.mensajeProperty().isEmpty()).and(ocupado.not());
        BarraAccionesFX.ocultar(barra.getBorrar());
        barra.guardarHabilitadoProperty().bind(puedeGuardar);
        barra.nuevoHabilitadoProperty().bind(ocupado.not());
        barra.setOnNuevo(this::nuevo);
        barra.setOnGuardar(this::guardar);
        btnEstado.textProperty().bind(Bindings.createStringBinding(() -> seleccionado.get() != null
                && !seleccionado.get().activo() ? "Reactivar" : "Dar de baja", seleccionado));
        btnEstado.graphicProperty().bind(Bindings.createObjectBinding(() -> new FontIcon(seleccionado.get() != null
                && !seleccionado.get().activo() ? "mdi2c-check-circle-outline" : "mdi2c-cancel"), seleccionado));
        btnEstado.disableProperty().bind(seleccionado.isNull().or(ocupado));
        btnEstado.setOnAction(e -> cambiarEstado());
        barra.getChildren().add(barra.getChildren().indexOf(barra.getGuardar()), btnEstado);

        formulario.btnCargarFicha.disableProperty().bind(seleccionado.isNull().or(ocupado));
        formulario.btnVerFicha.disableProperty().bind(Bindings.createBooleanBinding(() -> seleccionado.get() == null
                || !seleccionado.get().tieneFicha(), seleccionado));
        formulario.btnQuitarFicha.disableProperty().bind(formulario.btnVerFicha.disableProperty().or(ocupado));
        formulario.btnCargarFicha.setOnAction(e -> cargarFicha());
        formulario.btnVerFicha.setOnAction(e -> verFicha());
        formulario.btnQuitarFicha.setOnAction(e -> quitarFicha());
        formulario.btnAgregarIA.setOnAction(e -> {
            if (form.catalogoIA().isEmpty()) {
                DialogosFX.avisar(tabla, "Ingredientes activos", "Aún no hay ingredientes activos en el catálogo: "
                        + "agregue al menos uno con «Catálogo…».");
                return;
            }
            form.agregarIngrediente();
        });
        formulario.btnCatalogoIA.setOnAction(e -> abrirCatalogoIA());
        formulario.btnAgregarComponente.setOnAction(e -> form.agregarComponente());
        formulario.btnDerivar.setOnAction(e -> derivar(true));
        formulario.btnDerivar.disableProperty().bind(ocupado);
    }

    /** Columna FT: ícono de PDF si el insumo tiene ficha técnica (tooltip con el archivo). */
    private void columnaFicha() {
        javafx.scene.control.TableColumn<InsumoListado, InsumoListado> ft = new javafx.scene.control.TableColumn<>("FT");
        ft.setCellValueFactory(c -> new javafx.beans.property.ReadOnlyObjectWrapper<>(c.getValue()));
        ft.setComparator(Comparator.comparing(InsumoListado::tieneFicha));
        ft.setCellFactory(col -> new javafx.scene.control.TableCell<>() {
            private final FontIcon icono = new FontIcon("mdi2f-file-pdf-box");
            private final javafx.scene.control.Tooltip ayuda = new javafx.scene.control.Tooltip();

            {
                icono.getStyleClass().add("icono-pdf");
                setAlignment(javafx.geometry.Pos.CENTER);
            }

            @Override
            protected void updateItem(InsumoListado f, boolean vacio) {
                super.updateItem(f, vacio);
                boolean con = !vacio && f != null && f.tieneFicha();
                setGraphic(con ? icono : null);
                if (con) {
                    ayuda.setText("Ficha técnica: " + f.fichaTecnica() + "\n(doble clic para verla)");
                }
                setTooltip(con ? ayuda : null);
            }
        });
        ft.setPrefWidth(45);
        tabla.getColumns().add(ft);
    }

    // ------------------------------------------------------------------ cargar

    private void cargarCatalogos(int idSeleccionar) {
        ocupado.set(true);
        TareaFX.ejecutar(() -> new Object[]{servicio.unidades(), servicio.ingredientesActivos()}, r -> {
            @SuppressWarnings("unchecked")
            var u = (List<mx.sicra.core.insumos.catalogo.UnidadMedida>) r[0];
            @SuppressWarnings("unchecked")
            var ia = (List<mx.sicra.core.insumos.catalogo.IngredienteActivo>) r[1];
            form.unidades().setAll(u);
            form.catalogoIA().setAll(ia);
            cargar(idSeleccionar);
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "cargar las unidades y los ingredientes activos", error);
        });
    }

    private int idSeleccionado() {
        FichaInsumo f = seleccionado.get();
        return f == null ? 0 : f.id();
    }

    private void cargar(int idSeleccionar) {
        ocupado.set(true);
        boolean inactivos = chkInactivos.isSelected();
        TareaFX.ejecutar(() -> servicio.listar(inactivos), lista -> {
            ocupado.set(false);
            tabla.setDatos(lista);
            tabla.setMensajeVacio(lista.isEmpty() ? "Aún no hay insumos: capture uno y pulse Guardar"
                    : "Ningún insumo coincide con la búsqueda");
            if (idSeleccionar == 0 || !tabla.seleccionar(f -> f.id() == idSeleccionar)) {
                if (idSeleccionar != 0 && !inactivos) {
                    pendiente = idSeleccionar;
                    chkInactivos.setSelected(true);   // de baja: se muestra con los inactivos
                    return;
                }
                nuevo();
            }
        }, error -> {
            ocupado.set(false);
            tabla.setMensajeVacio("No se pudieron cargar los insumos");
            DialogosFX.fallo(tabla, "cargar los insumos", error);
        });
    }

    private void cargarDetalle(int id) {
        int pedido = ++pedidoDetalle;
        TareaFX.ejecutar(() -> new Object[]{servicio.buscar(id), servicio.candidatosComponente(id)}, r -> {
            if (pedido != pedidoDetalle) {
                return;   // ya se eligió otro
            }
            @SuppressWarnings("unchecked")
            var cand = (List<mx.sicra.core.insumos.catalogo.CandidatoComponente>) r[1];
            form.candidatos().setAll(cand);
            FichaInsumo f = (FichaInsumo) r[0];
            seleccionado.set(f);
            form.cargar(f);
            formulario.mostrarFicha(f.fichaTecnica());
        }, error -> DialogosFX.fallo(tabla, "cargar el insumo", error));
    }

    private void nuevo() {
        pedidoDetalle++;
        tabla.getSelectionModel().clearSelection();
        seleccionado.set(null);
        form.cargar(null);
        formulario.mostrarFicha(null);
        formulario.mostrarGeneral();
        TareaFX.ejecutar(() -> servicio.candidatosComponente(0), form.candidatos()::setAll,
                error -> DialogosFX.fallo(tabla, "cargar los insumos para mezclas", error));
        Platform.runLater(formulario.campoNombre()::requestFocus);
    }

    // ------------------------------------------------------------------ guardar

    private void guardar() {
        var d = form.datos();
        if (d.isEmpty() || !form.mensajeProperty().get().isEmpty()) {
            return;
        }
        FichaInsumo sel = seleccionado.get();
        boolean alta = sel == null;
        double precio = alta && !d.get().mezcla() ? form.precioCapturado() : 0;
        var fecha = form.fechaProperty().get();
        ejecutar(() -> {
            var g = alta ? servicio.crear(d.get(), precio, fecha) : servicio.actualizar(sel.id(), d.get());
            if (opciones.alGuardar() != null) {
                opciones.alGuardar().accept(g.id(), alta);
            }
            return g;
        }, g -> {
            StringBuilder aviso = new StringBuilder(d.get().nombre() + (alta ? " registrado" : " actualizado"));
            if (g.mezcla() != null) {
                aviso.append(String.format(" · costo derivado $%,.2f/kg", g.mezcla().precioPorKg()));
            }
            if (g.mezclasActualizadas() > 0) {
                aviso.append(" · ").append(g.mezclasActualizadas()).append(g.mezclasActualizadas() == 1
                        ? " mezcla recalculada" : " mezclas recalculadas");
            }
            DialogosFX.notificar(tabla, aviso.toString());
            cargar(g.id());
        }, "guardar el insumo");
    }

    private void derivar(boolean avisar) {
        List<mx.sicra.core.insumos.catalogo.ComponenteMezcla> receta;
        try {
            receta = form.receta();
        } catch (ErrorNegocio e) {
            DialogosFX.avisar(tabla, "Mezcla", e.getMessage());
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.derivar(receta), r -> {
            ocupado.set(false);
            form.aplicarDerivado(r);
            if (avisar) {
                DialogosFX.notificar(tabla, "Composición derivada de " + receta.size()
                        + (receta.size() == 1 ? " componente" : " componentes"));
            }
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "derivar la mezcla", error);
        });
    }

    private void cambiarEstado() {
        FichaInsumo sel = seleccionado.get();
        if (sel == null) {
            return;
        }
        String nombre = sel.datos().nombre();
        if (!sel.activo()) {
            DialogosFX.confirmar(tabla, "Reactivar insumo", "¿Reactivar " + nombre + "?\n\nVolverá a aparecer en los "
                    + "catálogos y selectores.", "Reactivar", false,
                    () -> ejecutar(() -> { servicio.reactivar(sel.id()); return sel.id(); },
                            idR -> { DialogosFX.notificar(tabla, nombre + " reactivado"); cargar(idR); }, "reactivar el insumo"));
            return;
        }
        ocupado.set(true);
        TareaFX.ejecutar(() -> servicio.mezclasQueLoUsan(sel.id()), mezclas -> {
            ocupado.set(false);
            String msg = "¿Dar de baja " + nombre + "?\n\nDejará de mostrarse en el catálogo y en los selectores de "
                    + "captura, pero conserva su historial (aplicaciones, precios, compras). Puede reactivarlo con "
                    + "«Mostrar de baja».";
            if (!mezclas.isEmpty()) {
                msg += "\n\nEs componente de " + (mezclas.size() == 1 ? "la mezcla " : "las mezclas ")
                        + String.join(", ", mezclas) + ": seguirán funcionando, pero ya no podrá elegirse para mezclas "
                        + "nuevas.";
            }
            DialogosFX.confirmar(tabla, "Dar de baja", msg, "Dar de baja", false,
                    () -> ejecutar(() -> { servicio.darDeBaja(sel.id()); return sel.id(); }, idB -> {
                        DialogosFX.notificar(tabla, nombre + " dado de baja");
                        if (!chkInactivos.isSelected()) {
                            cargar(0);
                        } else {
                            cargar(idB);
                        }
                    }, "dar de baja el insumo"));
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, "revisar las mezclas que lo usan", error);
        });
    }

    // ------------------------------------------------------------------ ficha técnica

    private File carpeta() {
        String c = opciones.carpetaFichas();
        if (c == null || c.isBlank()) {
            DialogosFX.avisar(tabla, "Ficha técnica", "La carpeta de fichas técnicas no está configurada "
                    + "(Configuración → directorio de fichas técnicas).");
            return null;
        }
        return new File(c);
    }

    private void cargarFicha() {
        FichaInsumo sel = seleccionado.get();
        File dir = carpeta();
        if (sel == null || dir == null) {
            return;
        }
        Runnable elegir = () -> {
            FileChooser fc = new FileChooser();
            fc.setTitle("Ficha técnica de " + sel.datos().nombre());
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivos PDF (*.pdf)", "*.pdf", "*.PDF"));
            File archivo = fc.showOpenDialog(tabla.getScene().getWindow());
            if (archivo == null) {
                return;
            }
            String anterior = sel.fichaTecnica();
            ejecutar(() -> {
                Files.createDirectories(dir.toPath());
                File destino = new File(dir, archivo.getName());
                if (!archivo.getCanonicalFile().equals(destino.getCanonicalFile())) {
                    Files.copy(archivo.toPath(), destino.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                servicio.guardarFichaTecnica(sel.id(), archivo.getName());
                if (anterior != null && !anterior.isBlank() && !anterior.equals(archivo.getName())) {
                    Files.deleteIfExists(new File(dir, anterior).toPath());
                }
                return destino;
            }, destino -> {
                DialogosFX.notificar(tabla, "Ficha técnica cargada");
                cargar(sel.id());
                abrirPdf(destino);
            }, "cargar la ficha técnica");
        };
        if (sel.tieneFicha()) {
            DialogosFX.confirmar(tabla, "Reemplazar ficha técnica", "El insumo ya tiene la ficha «" + sel.fichaTecnica()
                    + "». ¿Reemplazarla?", "Reemplazar", false, elegir);
        } else {
            elegir.run();
        }
    }

    private void verFicha() {
        FichaInsumo sel = seleccionado.get();
        if (sel == null || !sel.tieneFicha()) {
            return;
        }
        File dir = carpeta();
        if (dir == null) {
            return;
        }
        File f = new File(dir, sel.fichaTecnica());
        if (!f.exists()) {
            DialogosFX.confirmar(tabla, "Ficha técnica no encontrada", "No está el archivo:\n" + f.getAbsolutePath()
                    + "\n\n¿Quitar la referencia a la ficha técnica de este insumo?", "Quitar referencia", false,
                    () -> ejecutar(() -> { servicio.guardarFichaTecnica(sel.id(), null); return sel.id(); },
                            idF -> { DialogosFX.notificar(tabla, "Referencia quitada"); cargar(idF); },
                            "quitar la referencia"));
            return;
        }
        abrirPdf(f);
    }

    private void abrirPdf(File f) {
        if (opciones.verFicha() == null) {
            return;
        }
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> opciones.verFicha().accept(v, f)));
    }

    private void quitarFicha() {
        FichaInsumo sel = seleccionado.get();
        if (sel == null || !sel.tieneFicha()) {
            return;
        }
        String c = opciones.carpetaFichas();
        DialogosFX.confirmar(tabla, "Quitar ficha técnica", "¿Quitar la ficha técnica «" + sel.fichaTecnica() + "» de "
                + sel.datos().nombre() + "?\n\nSe borra la referencia y el archivo de la carpeta de fichas.", "Quitar",
                true, () -> ejecutar(() -> {
                    if (c != null && !c.isBlank()) {
                        Files.deleteIfExists(new File(c, sel.fichaTecnica()).toPath());
                    }
                    servicio.guardarFichaTecnica(sel.id(), null);
                    return sel.id();
                }, idF -> { DialogosFX.notificar(tabla, "Ficha técnica quitada"); cargar(idF); }, "quitar la ficha técnica"));
    }

    // ------------------------------------------------------------------ catálogo, reportes

    private void abrirCatalogoIA() {
        if (opciones.catalogoIngredientes() == null) {
            return;
        }
        VentanaFX.de(tabla).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() ->
                opciones.catalogoIngredientes().accept(v, () -> Platform.runLater(() ->
                        TareaFX.ejecutar(servicio::ingredientesActivos, form.catalogoIA()::setAll,
                                error -> DialogosFX.fallo(tabla, "recargar los ingredientes activos", error))))));
    }

    private MenuItem reporte(String texto, String archivo) {
        MenuItem m = new MenuItem(texto);
        m.setOnAction(e -> VentanaFX.de(tabla).ifPresent(v ->
                javax.swing.SwingUtilities.invokeLater(() -> opciones.reporte().accept(v, archivo))));
        return m;
    }

    private void mostrarIncompletos() {
        TareaFX.ejecutar(servicio::incompletos, l -> {
            if (l.isEmpty()) {
                DialogosFX.informar(tabla, "Datos completos", "Todos los insumos NUTRIENTE activos tienen completas sus "
                        + "características fisicoquímicas.");
                return;
            }
            TablaFX<InsumoIncompleto> t = new TablaFX<>();
            t.columnaTexto("Insumo", InsumoIncompleto::nombre).setPrefWidth(230);
            t.columnaTexto("Le falta", InsumoIncompleto::faltantes).setPrefWidth(170);
            t.setPrefHeight(380);
            t.setDatos(l);
            t.setAlActivar(i -> {
                txtBuscar.clear();
                tabla.seleccionar(x -> x.id() == i.id());
            });
            Label ayuda = new Label(l.size() + " insumos NUTRIENTE sin CE, pH, solubilidad, densidad o forma de N: la IA "
                    + "los necesita para interpretar la solución. Elija uno y pulse «Ir al insumo».");
            ayuda.setWrapText(true);
            ayuda.getStyleClass().add("text-muted");
            javafx.scene.layout.VBox caja = new javafx.scene.layout.VBox(8, ayuda, t);
            DialogosFX.formulario(tabla, "Datos fisicoquímicos incompletos", caja, "Ir al insumo",
                    t.seleccionado().isNotNull(), () -> {
                        InsumoIncompleto i = t.seleccionado().get();
                        txtBuscar.clear();
                        tabla.seleccionar(x -> x.id() == i.id());
                        formulario.mostrarGeneral();
                    });
        }, error -> DialogosFX.fallo(tabla, "revisar los datos fisicoquímicos", error));
    }

    // ------------------------------------------------------------------ ayudas

    private <T> void ejecutar(Callable<T> trabajo, java.util.function.Consumer<T> listo, String accion) {
        ocupado.set(true);
        TareaFX.ejecutar(trabajo, r -> {
            ocupado.set(false);
            listo.accept(r);
        }, error -> {
            ocupado.set(false);
            DialogosFX.fallo(tabla, accion, error);
        });
    }

    /** «De baja», «Mezcla · Sólido», «Líquido»… */
    static String estado(InsumoListado f) {
        String fisico = "SOLIDO".equals(f.estadoFisico()) ? "Sólido" : "LIQUIDO".equals(f.estadoFisico()) ? "Líquido" : "";
        if (!f.activo()) {
            return "De baja";
        }
        return f.mezcla() ? (fisico.isEmpty() ? "Mezcla" : "Mezcla · " + fisico) : fisico;
    }

    private static String n(String s) {
        return s == null ? "" : s;
    }
}
