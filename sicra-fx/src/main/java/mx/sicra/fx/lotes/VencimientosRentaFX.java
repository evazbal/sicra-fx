package mx.sicra.fx.lotes;

import java.awt.Window;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import mx.sicra.core.datos.ProveedorConexion;
import mx.sicra.core.lotes.LotesDAO;
import mx.sicra.core.lotes.LotesServicio;
import mx.sicra.core.lotes.Predio;
import mx.sicra.core.lotes.RegistroCambios;
import mx.sicra.core.lotes.ReglasLotes;
import mx.sicra.core.lotes.VencimientoRenta;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.BarraAccionesFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.TablaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaVisual;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Vencimientos de la renta de un predio (ex VencimientoRenta de Swing): lista con el plazo que falta, alta,
 * corrección y baja. Las reglas son las del núcleo ({@link LotesServicio#guardarVencimientoRenta}).
 */
public final class VencimientosRentaFX {

    private VencimientosRentaFX() {
    }

    /** Modal; vuelve al cerrarse (el llamador relee el último vencimiento). Desde el hilo de Swing. */
    public static void abrir(Window duenio, TemaVisual tema, Predio predio, RegistroCambios auditar) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(tema));
        new VentanaFX(duenio, "Vencimientos de la renta · SiCRA", true).temaAyuda("Lotes")
                .mostrarYEsperar(() -> paraPrueba(predio, new LotesServicio(new LotesDAO(ProveedorConexion.POOL,
                        auditar))));
    }

    /** La pantalla sin ventana (pruebas). */
    public static Parent paraPrueba(Predio predio, LotesServicio servicio) {
        return new Pantalla(predio, servicio).raiz;
    }

    private static final class Pantalla {

        private final Predio predio;
        private final LotesServicio servicio;
        private final BorderPane raiz = new BorderPane();
        private final TablaFX<VencimientoRenta> tabla = new TablaFX<>();
        private final DatePicker dpFecha = new DatePicker();
        private final Label lblModo = new Label();
        private final BarraAccionesFX barra = new BarraAccionesFX();
        private final ObjectProperty<VencimientoRenta> actual = new SimpleObjectProperty<>();
        private final BooleanProperty editando = new SimpleBooleanProperty();
        private final BooleanProperty ocupado = new SimpleBooleanProperty();

        Pantalla(Predio predio, LotesServicio servicio) {
            this.predio = predio;
            this.servicio = servicio;
            construir();
            VentanaFX.alCerrar(raiz, this::antesDeCerrar);
            cargar(0);
        }

        private void construir() {
            raiz.setPadding(new Insets(14, 16, 14, 16));
            raiz.setPrefSize(560, 520);
            FontIcon icono = new FontIcon("mdi2c-calendar-clock");
            icono.setIconSize(26);
            icono.getStyleClass().add("icono-titulo");
            Label titulo = new Label("Vencimientos de la renta");
            titulo.getStyleClass().add("title-3");
            Label sub = new Label("Predio: " + predio.nombre() + " · " + predio.tenencia());
            sub.getStyleClass().add("text-muted");
            HBox cabeza = new HBox(10, icono, new VBox(titulo, sub));
            cabeza.setAlignment(Pos.CENTER_LEFT);
            cabeza.setPadding(new Insets(0, 0, 10, 0));
            raiz.setTop(cabeza);

            tabla.columnaTexto("Vencimiento", v -> v.fecha() == null ? "" : LotesPantalla.FECHA.format(v.fecha()))
                    .setPrefWidth(130);
            TableColumn<VencimientoRenta, String> plazo = tabla.columnaTexto("Plazo",
                    v -> v.fecha() == null ? "" : ReglasLotes.plazoRenta(v.fecha(), LocalDate.now()).texto());
            plazo.setCellFactory(col -> new TableCell<>() {
                @Override
                protected void updateItem(String t, boolean vacia) {
                    super.updateItem(t, vacia);
                    getStyleClass().removeAll("revision-ok", "revision-aviso", "revision-error");
                    setText(vacia ? null : t);
                    VencimientoRenta v = vacia || getTableRow() == null ? null : getTableRow().getItem();
                    if (v != null && v.fecha() != null) {
                        long d = ReglasLotes.plazoRenta(v.fecha(), LocalDate.now()).dias();
                        getStyleClass().add(d < 0 ? "revision-error" : d <= ReglasLotes.AVISO_RENTA_DIAS
                                ? "revision-aviso" : "revision-ok");
                    }
                }
            });
            tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
            tabla.setMensajeVacio("El predio no tiene vencimientos registrados");
            tabla.seleccionado().addListener((o, a, v) -> {
                if (v != null) {
                    actual.set(v);
                    dpFecha.setValue(v.fecha());
                    editando.set(true);
                }
            });

            Label lFecha = new Label("Fecha de vencimiento *");
            lFecha.getStyleClass().add("etiqueta-campo");
            dpFecha.setPromptText("dd/mm/aaaa");
            dpFecha.disableProperty().bind(editando.not().or(ocupado));
            lblModo.getStyleClass().add("text-muted");
            lblModo.textProperty().bind(Bindings.createStringBinding(() -> !editando.get()
                    ? "Elija un vencimiento para corregirlo o use «Nuevo»." : actual.get() == null
                    ? "Nuevo vencimiento (sin guardar)" : "Corrigiendo el vencimiento elegido", editando, actual));
            HBox fila = new HBox(8, lFecha, dpFecha);
            fila.setAlignment(Pos.CENTER_LEFT);
            VBox centro = new VBox(8, tabla, fila, lblModo);
            VBox.setVgrow(tabla, Priority.ALWAYS);
            if (!predio.rentado()) {
                Label nota = new Label("El predio no es RENTADO: sus vencimientos se pueden corregir o eliminar, "
                        + "pero no agregar nuevos.");
                nota.setWrapText(true);
                nota.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
                nota.getStyleClass().add("revision-aviso");
                centro.getChildren().add(0, nota);
            }
            raiz.setCenter(centro);

            barra.getNuevo().setText("Nuevo");
            barra.getBorrar().setText("Eliminar");
            barra.nuevoHabilitadoProperty().bind(ocupado.not().and(new SimpleBooleanProperty(predio.rentado())));
            barra.borrarHabilitadoProperty().bind(actual.isNotNull().and(ocupado.not()));
            barra.guardarHabilitadoProperty().bind(editando.and(ocupado.not()));
            barra.setOnNuevo(this::nuevo);
            barra.setOnGuardar(this::guardar);
            barra.setOnBorrar(this::borrar);
            barra.setOnCerrar(() -> VentanaFX.de(raiz).ifPresent(VentanaFX::solicitarCierre));
            BorderPane.setMargin(barra, new Insets(10, 0, 0, 0));
            raiz.setBottom(barra);
        }

        private boolean sucio() {
            if (!editando.get() || dpFecha.getValue() == null) {
                return false;
            }
            VencimientoRenta v = actual.get();
            return v == null || !dpFecha.getValue().equals(v.fecha());
        }

        private void antesDeCerrar(Runnable cerrar) {
            if (!sucio()) {
                cerrar.run();
                return;
            }
            DialogosFX.decidir(raiz, "Cambios sin guardar", "La fecha capturada no se ha guardado. «Guardar» la "
                    + "graba y cierra; «Descartar» cierra sin guardarla. Esc regresa.", "Guardar", () -> {
                        VencimientoRenta v = actual.get();
                        LocalDate f = dpFecha.getValue();
                        ejecutar(() -> servicio.guardarVencimientoRenta(predio, v == null ? 0 : v.id(), f),
                                id -> cerrar.run(), "guardar el vencimiento");
                    }, "Descartar", true, cerrar, () -> { });
        }

        private void nuevo() {
            tabla.getSelectionModel().clearSelection();
            actual.set(null);
            // Sugerencia: un año después del último vencimiento (renovación anual), o hoy si no hay.
            List<VencimientoRenta> l = tabla.getDatos();
            dpFecha.setValue(l.isEmpty() || l.get(l.size() - 1).fecha() == null ? LocalDate.now()
                    : l.get(l.size() - 1).fecha().plusYears(1));
            editando.set(true);
            dpFecha.requestFocus();
        }

        private void guardar() {
            VencimientoRenta v = actual.get();
            LocalDate f = dpFecha.getValue();
            ejecutar(() -> servicio.guardarVencimientoRenta(predio, v == null ? 0 : v.id(), f), id -> {
                DialogosFX.notificar(raiz, v == null ? "Vencimiento registrado" : "Vencimiento corregido");
                cargar(id);
            }, "guardar el vencimiento");
        }

        private void borrar() {
            VencimientoRenta v = actual.get();
            DialogosFX.confirmar(raiz, "Eliminar vencimiento", "¿Eliminar el vencimiento del "
                    + LotesPantalla.FECHA.format(v.fecha()) + "?", "Eliminar", true,
                    () -> ejecutar(() -> {
                        servicio.borrarVencimientoRenta(v.id());
                        return 0;
                    }, r -> {
                        DialogosFX.notificar(raiz, "Vencimiento eliminado");
                        cargar(0);
                    }, "eliminar el vencimiento"));
        }

        private void cargar(int elegir) {
            ejecutar(() -> servicio.repositorio().vencimientosRenta(predio.id()), l -> {
                tabla.setDatos(l);
                actual.set(null);
                editando.set(false);
                dpFecha.setValue(null);
                if (elegir > 0) {
                    tabla.seleccionar(v -> v.id() == elegir);
                }
            }, "leer los vencimientos");
        }

        private <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
            ocupado.set(true);
            TareaFX.ejecutar(trabajo, r -> {
                ocupado.set(false);
                alTerminar.accept(r);
            }, error -> {
                ocupado.set(false);
                if (error instanceof ErrorNegocio e) {
                    DialogosFX.avisar(raiz, "No se puede " + accion, e.getMessage());
                } else {
                    DialogosFX.fallo(raiz, accion, error);
                }
            });
        }
    }
}
