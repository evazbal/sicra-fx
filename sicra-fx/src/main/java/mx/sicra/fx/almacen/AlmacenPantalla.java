package mx.sicra.fx.almacen;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import mx.sicra.core.almacen.AjustesServicio;
import mx.sicra.core.almacen.AlmacenesServicio;
import mx.sicra.core.almacen.FichaAlmacen;
import mx.sicra.core.servicio.ErrorNegocio;
import mx.sicra.fx.almacen.OpcionesAlmacen.Pestana;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.DialogosFX;
import mx.sicra.fx.componentes.IndicadorTrabajoFX;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * Ventana «Almacén»: arriba el almacén (común a las pestañas que mueven mercancía) y una pestaña por módulo permitido.
 * Cada pestaña es su propio panel y se arma la primera vez que se abre.
 */
final class AlmacenPantalla {

    private final OpcionesAlmacen opciones;
    final AlmacenesServicio almacenes;
    final AjustesServicio ajustes;
    private final BorderPane raiz = new BorderPane();
    final BooleanProperty ocupado = new SimpleBooleanProperty();
    /** Algún panel tiene trabajo sin guardar ligado al almacén (hoja de conteo, entrada en captura). */
    private final BooleanProperty almacenFijo = new SimpleBooleanProperty();
    private javafx.beans.binding.BooleanExpression condicionesFijo = javafx.beans.binding.Bindings.createBooleanBinding(() -> false);
    final mx.sicra.core.almacen.EntradasServicio entradas;
    final mx.sicra.core.almacen.SalidasServicio salidas;
    final mx.sicra.core.almacen.TraspasosServicio traspasos;
    final mx.sicra.core.almacen.DevolucionesServicio devoluciones;
    final mx.sicra.core.almacen.SobrantesServicio sobrantes;
    private int pendientes;
    private final IndicadorTrabajoFX trabajando = new IndicadorTrabajoFX();
    private final ComboBox<FichaAlmacen> cmbAlmacen = new ComboBox<>();
    private final HBox barraAlmacen;
    private final TabPane pestanas = new TabPane();
    private final Map<Pestana, Tab> tabs = new EnumMap<>(Pestana.class);
    private final Map<Pestana, PanelAlmacen> paneles = new EnumMap<>(Pestana.class);

    /** Lo que comparten los paneles de la ventana. */
    interface PanelAlmacen {

        Node vista();

        /** La pestaña se mostró (la primera vez, o al volver a ella). */
        void alMostrar();

        /** Cambió el almacén elegido arriba. */
        default void alCambiarAlmacen(FichaAlmacen a) {
        }
    }

    AlmacenPantalla(OpcionesAlmacen opciones) {
        this.opciones = opciones;
        this.almacenes = new AlmacenesServicio(opciones.cambios());
        this.ajustes = new AjustesServicio(opciones.cambios());
        this.entradas = new mx.sicra.core.almacen.EntradasServicio(opciones.cambios());
        this.salidas = new mx.sicra.core.almacen.SalidasServicio(opciones.cambios());
        this.traspasos = new mx.sicra.core.almacen.TraspasosServicio(opciones.cambios());
        this.devoluciones = new mx.sicra.core.almacen.DevolucionesServicio(opciones.cambios());
        this.sobrantes = new mx.sicra.core.almacen.SobrantesServicio(opciones.cambios());
        Label et = new Label("Almacén");
        et.getStyleClass().add("etiqueta-campo");
        cmbAlmacen.setPrefWidth(260);
        cmbAlmacen.setPromptText("Elija el almacén");
        barraAlmacen = new HBox(8, et, cmbAlmacen);
        barraAlmacen.setAlignment(Pos.CENTER_LEFT);
        barraAlmacen.managedProperty().bind(barraAlmacen.visibleProperty());
        construir();
    }

    Parent raiz() {
        return raiz;
    }

    OpcionesAlmacen opciones() {
        return opciones;
    }

    /** El almacén de arriba no se cambia mientras {@code condicion} sea verdadera (se suma a las de otros paneles). */
    void fijarAlmacenMientras(javafx.beans.value.ObservableBooleanValue condicion) {
        condicionesFijo = condicionesFijo.or(javafx.beans.binding.BooleanExpression.booleanExpression(condicion));
        almacenFijo.bind(condicionesFijo);
    }

    /** Los almacenes activos de la empresa (los del combo de arriba). */
    List<FichaAlmacen> almacenesActivos() {
        return List.copyOf(cmbAlmacen.getItems());
    }

    /** Cambia el almacén de arriba (p. ej. para un traspaso de regreso); false si no está entre los activos. */
    boolean elegirAlmacen(int idAlmacen) {
        for (FichaAlmacen a : cmbAlmacen.getItems()) {
            if (a.id() == idAlmacen) {
                cmbAlmacen.setValue(a);
                return true;
            }
        }
        return false;
    }

    ReadOnlyObjectProperty<FichaAlmacen> almacen() {
        return cmbAlmacen.valueProperty();
    }

    void iniciar() {
        recargarAlmacenes();
        irA(opciones.inicial());
        Tab t = pestanas.getSelectionModel().getSelectedItem();
        if (t != null) {
            mostrar(t);
        }
    }

    /** Selecciona la pestaña (si el perfil la permite). */
    void irA(Pestana p) {
        Tab t = tabs.get(p);
        if (t != null) {
            pestanas.getSelectionModel().select(t);
        }
    }

    /** ¿El perfil tiene esta pestaña? */
    boolean tienePestana(Pestana p) {
        return tabs.containsKey(p);
    }

    /** Pestaña Devoluciones con una devolución nueva de la entrada (botón «Devolver al proveedor…» de Entradas). */
    void devolverEntrada(int idEntrada) {
        irA(Pestana.DEVOLUCIONES);
        if (paneles.get(Pestana.DEVOLUCIONES) instanceof DevolucionesPanel d) {
            d.devolverDe(idEntrada);
        }
    }

    /** Pestaña Devoluciones en esa devolución («Ir a corregir» de Salud de datos). */
    void abrirDevolucion(int idDevolucion) {
        irA(Pestana.DEVOLUCIONES);
        if (paneles.get(Pestana.DEVOLUCIONES) instanceof DevolucionesPanel d) {
            d.irA(idDevolucion);
        }
    }

    /** Pestaña Sobrantes con un sobrante nuevo de la salida (botón «Registrar sobrante…» de Salidas). */
    void registrarSobrante(int idSalida) {
        irA(Pestana.SOBRANTES);
        if (paneles.get(Pestana.SOBRANTES) instanceof SobrantesPanel s) {
            s.sobranteDe(idSalida);
        }
    }

    /** Pestaña Sobrantes en ese sobrante («Ir a corregir» de Salud de datos). */
    void abrirSobrante(int idSobrante) {
        irA(Pestana.SOBRANTES);
        if (paneles.get(Pestana.SOBRANTES) instanceof SobrantesPanel s) {
            s.irA(idSobrante);
        }
    }

    /**
     * Abre el documento de un renglón del kardex (doble clic en Existencias) en su pestaña; el almacén de arriba es el
     * del documento. Avisa si el perfil no tiene esa pestaña.
     */
    void abrirMovimiento(mx.sicra.core.almacen.ExistenciasServicio.Movimiento m) {
        Pestana destino = switch (m.clase()) {
            case COMPRA -> Pestana.ENTRADAS;
            case CAMPO -> Pestana.SALIDAS;
            case TRASPASO -> Pestana.TRASPASOS;
            case DEVOLUCION -> Pestana.DEVOLUCIONES;
            case SOBRANTE -> Pestana.SOBRANTES;
            case AJUSTE -> Pestana.AJUSTES;
        };
        if (!tienePestana(destino)) {
            DialogosFX.avisar(raiz, "Sin permiso", "Su perfil no tiene la pestaña «" + destino.titulo() + "» para abrir "
                    + "el documento " + m.folioTexto() + ".");
            return;
        }
        irA(destino);
        PanelAlmacen panel = paneles.get(destino);
        switch (panel) {
            case EntradasPanel e -> e.irA(m.folio(), m.fecha(), m.activo());
            case SalidasPanel s -> s.irA(m.folio(), m.fecha(), m.activo());
            case TraspasosPanel t -> t.irA(m.folio(), m.fecha(), m.activo());
            case DevolucionesPanel d -> d.irA(m.folio());
            case SobrantesPanel s -> s.irA(m.folio());
            case AjustesPanel a -> a.irA(m.folio(), m.fecha());
            default -> {
            }
        }
    }

    /** Vuelve a leer los almacenes activos (p. ej. tras dar de alta o desactivar uno); conserva el elegido. */
    void recargarAlmacenes() {
        ejecutar(() -> almacenes.activos(opciones.idEmpresa()), l -> {
            FichaAlmacen antes = cmbAlmacen.getValue();
            cmbAlmacen.setItems(FXCollections.observableArrayList(l));
            FichaAlmacen elegir = null;
            for (FichaAlmacen a : l) {
                if (antes != null && a.id() == antes.id()) {
                    elegir = a;
                }
            }
            cmbAlmacen.setValue(elegir != null ? elegir : l.isEmpty() ? null : l.get(0));
        }, "leer los almacenes");
    }

    // =================================================================================== armado

    private void construir() {
        raiz.setPadding(new Insets(14, 16, 14, 16));
        raiz.setPrefSize(1220, 780);
        FontIcon icono = new FontIcon("mdi2h-home-city-outline");
        icono.setIconSize(26);
        icono.getStyleClass().add("icono-titulo");
        Label titulo = new Label("Almacén");
        titulo.getStyleClass().add("title-3");
        Label sub = new Label("Almacenes de la empresa y sus movimientos. Lo que entra y sale actualiza la existencia de "
                + "cada almacén y la general del insumo.");
        sub.getStyleClass().add("text-muted");
        sub.setWrapText(true);
        VBox textos = new VBox(titulo, sub);
        HBox.setHgrow(textos, Priority.ALWAYS);
        Region sep = new Region();
        sep.setMinWidth(12);
        HBox cabeza = new HBox(10, icono, textos, trabajando, sep, barraAlmacen);
        cabeza.setAlignment(Pos.CENTER_LEFT);
        VBox arriba = new VBox(10, cabeza);
        arriba.setPadding(new Insets(0, 0, 10, 0));
        raiz.setTop(arriba);

        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        for (Pestana p : Pestana.values()) {
            if (opciones.pestanas().contains(p)) {
                Tab t = new Tab(p.titulo());
                t.setUserData(p);
                tabs.put(p, t);
                pestanas.getTabs().add(t);
            }
        }
        if (pestanas.getTabs().isEmpty()) {
            Label sin = new Label("Su perfil no tiene permiso para ninguna parte del almacén.");
            sin.getStyleClass().add("text-muted");
            raiz.setCenter(sin);
        } else {
            raiz.setCenter(pestanas);
        }
        pestanas.getSelectionModel().selectedItemProperty().addListener((o, a, t) -> {
            if (t != null) {
                mostrar(t);
            }
        });
        cmbAlmacen.valueProperty().addListener((o, a, b) -> paneles.values().forEach(p -> p.alCambiarAlmacen(b)));
        cmbAlmacen.disableProperty().bind(ocupado.or(almacenFijo));
        trabajando.ocupadoProperty().bind(ocupado);
    }

    private void mostrar(Tab t) {
        Pestana p = (Pestana) t.getUserData();
        PanelAlmacen panel = paneles.get(p);
        if (panel == null) {
            panel = switch (p) {
                case ENTRADAS -> new EntradasPanel(this);
                case SALIDAS -> new SalidasPanel(this);
                case TRASPASOS -> new TraspasosPanel(this);
                case DEVOLUCIONES -> new DevolucionesPanel(this);
                case SOBRANTES -> new SobrantesPanel(this);
                case ALMACENES -> new AlmacenesPanel(this);
                case AJUSTES -> new AjustesPanel(this);
                case EXISTENCIAS -> new ExistenciasPanel(this);
            };
            paneles.put(p, panel);
            t.setContent(panel.vista());
            panel.alCambiarAlmacen(cmbAlmacen.getValue());
        }
        barraAlmacen.setVisible(p.usaAlmacen());
        VentanaFX.de(raiz).ifPresent(v -> v.temaAyuda(p.temaAyuda()));
        panel.alMostrar();
    }

    // =================================================================================== utilidades

    /** Corre en segundo plano con el indicador; un {@link ErrorNegocio} se avisa como tal. */
    <T> void ejecutar(Callable<T> trabajo, Consumer<T> alTerminar, String accion) {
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

    /** En el hilo de Swing con la ventana (para abrir el selector de insumos). */
    void enSwing(Consumer<java.awt.Window> accion) {
        VentanaFX.de(raiz).ifPresent(v -> javax.swing.SwingUtilities.invokeLater(() -> accion.accept(v)));
    }

    static Label etiqueta(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("etiqueta-campo");
        l.setMinWidth(Region.USE_PREF_SIZE);
        return l;
    }

    static List<FichaAlmacen> copia(List<FichaAlmacen> l) {
        return new ArrayList<>(l);
    }
}
