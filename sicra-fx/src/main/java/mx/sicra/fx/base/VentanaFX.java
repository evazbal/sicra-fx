package mx.sicra.fx.base;

import java.awt.Dimension;
import java.awt.SecondaryLoop;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import mx.sicra.fx.componentes.RaizFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Puente Swing → JavaFX: un {@link JDialog} de Swing que contiene una pantalla JavaFX.
 *
 * <p>Permite que el Dashboard Swing de Pineapple abra módulos ya migrados conservando dueño, modalidad,
 * {@code DISPOSE_ON_CLOSE} y el control de ventanas existente. La raíz de la pantalla se envuelve en
 * {@link RaizFX} (capa de diálogos y avisos).</p>
 *
 * <p>Hilos: el diálogo se crea y se muestra en el hilo de Swing (EDT); la escena se construye en el hilo de
 * JavaFX. Modal = {@code DOCUMENT_MODAL} (no congela visores PDF abiertos aparte).</p>
 *
 * <pre>
 * // Pantalla normal (no bloquea):
 * new VentanaFX(dashboard, "Ciclos de cultivo", true).mostrar(() -&gt; FXMLLoader.load(url));
 * // Selector que devuelve un valor (desde el EDT; vuelve al cerrarse):
 * Optional&lt;Ciclo&gt; c = new VentanaFX(this, "Seleccione un ciclo", true).mostrarYEsperar(() -&gt; ...);
 * // ...y en su controlador, al elegir: VentanaFX.de(tabla).ifPresent(v -&gt; v.cerrarCon(ciclo));
 * </pre>
 */
public class VentanaFX extends JDialog {

    private static final String CLAVE = VentanaFX.class.getName();

    /** Propiedad de la raíz de la pantalla: un {@code Consumer<Runnable>} que decide si se cierra (ver {@link #alCerrar}). */
    private static final String ANTES_DE_CERRAR = VentanaFX.class.getName() + ".antesDeCerrar";

    private final JFXPanel panelFX;
    private volatile String temaAyuda;
    private volatile Object resultado;
    private volatile Consumer<Runnable> antesDeCerrar;
    /** Maximizar / Restaurar (botón del encabezado): tamaño previo y estado; el estado se lee en el hilo de JavaFX. */
    private java.awt.Rectangle boundsPrevios;
    private final javafx.beans.property.SimpleBooleanProperty maximizado = new javafx.beans.property.SimpleBooleanProperty();

    public VentanaFX(Window duenio, String titulo, boolean modal) {
        super(duenio, titulo, modal ? ModalityType.DOCUMENT_MODAL : ModalityType.MODELESS);
        ArranqueFX.asegurar();
        this.panelFX = new JFXPanel();
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(panelFX);
        // Maximizada y luego movida o redimensionada a mano: deja de estar maximizada (el botón dice «Maximizar»).
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized(java.awt.event.ComponentEvent e) {
                revisarMaximizado();
            }

            @Override
            public void componentMoved(java.awt.event.ComponentEvent e) {
                revisarMaximizado();
            }
        });
        // El foco pedido justo tras setVisible se pierde en diálogos modales: se pide al abrirse.
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                panelFX.requestFocusInWindow();
            }

            @Override
            public void windowClosing(WindowEvent e) {
                if (antesDeCerrar != null) {
                    solicitarCierre();
                }
            }
        });
    }

    /**
     * Tema del Manual de Uso de esta pantalla (el id del tema; convención: el idCarta del módulo). La tecla F1 de
     * SiCRA lo abre con {@link #temaAyudaDe}. Devuelve la misma ventana para encadenar.
     */
    public VentanaFX temaAyuda(String idTema) {
        this.temaAyuda = idTema;
        return this;
    }

    /** Tema del manual de la ventana, si es una pantalla de SiCRA-FX que lo declaró; si no, null. */
    public static String temaAyudaDe(Window w) {
        return w instanceof VentanaFX v ? v.temaAyuda : null;
    }

    /**
     * Construye la escena en el hilo de JavaFX y después muestra el diálogo en el hilo de Swing. No
     * espera: vuelve de inmediato. Se llama desde el hilo de Swing.
     *
     * @param constructor crea la raíz de la escena (normalmente cargando un FXML)
     */
    public void mostrar(Callable<Parent> constructor) {
        construir(constructor, tam -> SwingUtilities.invokeLater(() -> abrir(tam)));
    }

    /**
     * Muestra la pantalla (debe ser modal) y ESPERA a que se cierre; devuelve lo que la pantalla haya
     * indicado con {@link #cerrarCon(Object)}, o vacío si se cerró sin elegir. Se llama desde el hilo de
     * Swing; mientras se construye la escena, Swing sigue atendiendo eventos (no se congela).
     */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> mostrarYEsperar(Callable<Parent> constructor) {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("mostrarYEsperar se llama desde el hilo de Swing");
        }
        if (getModalityType() == ModalityType.MODELESS) {
            throw new IllegalStateException("mostrarYEsperar requiere una ventana modal");
        }
        resultado = null;
        SecondaryLoop espera = Toolkit.getDefaultToolkit().getSystemEventQueue().createSecondaryLoop();
        Dimension[] tam = new Dimension[1];
        construir(constructor, t -> { tam[0] = t; espera.exit(); });
        espera.enter();
        if (tam[0] == null) {
            return Optional.empty();   // no se pudo construir (ya se informó)
        }
        abrir(tam[0]);                 // modal: setVisible vuelve al cerrarse
        return Optional.ofNullable((T) resultado);
    }

    /**
     * La pantalla revisa antes de cerrarse (cambios sin guardar, avisos): al pulsar la X o «Cerrar» se llama
     * {@code revision} en el hilo de JavaFX con la acción que cierra; si no la corre, la ventana sigue abierta.
     * Se llama sobre la raíz que entrega el constructor de la escena, antes de devolverla.
     */
    public static void alCerrar(Parent raiz, Consumer<Runnable> revision) {
        raiz.getProperties().put(ANTES_DE_CERRAR, revision);
    }

    /** Pide cerrar: pasa por la revisión de la pantalla si la tiene ({@link #alCerrar}). */
    public void solicitarCierre() {
        Consumer<Runnable> r = antesDeCerrar;
        if (r == null) {
            cerrar();
        } else {
            ArranqueFX.enFX(() -> r.accept(this::cerrar));
        }
    }

    /** Cierra la ventana (desde cualquier hilo). */
    public void cerrar() {
        SwingUtilities.invokeLater(this::dispose);
    }

    /** Cierra devolviendo un resultado a {@link #mostrarYEsperar}. */
    public void cerrarCon(Object valor) {
        resultado = valor;
        cerrar();
    }

    /** La VentanaFX que contiene al nodo, si la hay. */
    public static Optional<VentanaFX> de(Node nodo) {
        if (nodo == null || nodo.getScene() == null) {
            return Optional.empty();
        }
        return Optional.ofNullable((VentanaFX) nodo.getScene().getRoot().getProperties().get(CLAVE));
    }

    /** Cierra la ventana del nodo: la VentanaFX (Swing) o, en una aplicación JavaFX pura, su Stage. */
    public static void cerrarVentanaDe(Node nodo) {
        Optional<VentanaFX> v = de(nodo);
        if (v.isPresent()) {
            v.get().solicitarCierre();
        } else if (nodo.getScene() != null && nodo.getScene().getWindow() instanceof Stage s) {
            s.close();
        }
    }

    /**
     * Ocupa el área útil del monitor donde está la ventana (sin la barra de tareas) o regresa al tamaño previo, como
     * el botón «Maximizar / Restaurar» de las ventanas Swing. Los diálogos de Java no traen ese botón en la barra de
     * título. En el hilo de Swing.
     */
    public void alternarMaximizar() {
        if (!isResizable()) {
            return;
        }
        java.awt.Rectangle area = areaUtil();
        boolean m = boundsPrevios != null && getBounds().equals(area);
        if (m) {
            setBounds(boundsPrevios);
            boundsPrevios = null;
        } else {
            boundsPrevios = getBounds();
            setBounds(area);
        }
        boolean ahora = !m;
        ArranqueFX.enFX(() -> maximizado.set(ahora));
    }

    private void revisarMaximizado() {
        if (boundsPrevios != null && !getBounds().equals(areaUtil())) {
            boundsPrevios = null;
            ArranqueFX.enFX(() -> maximizado.set(false));
        }
    }

    /** Área útil (sin barra de tareas) del monitor donde está la ventana. */
    private java.awt.Rectangle areaUtil() {
        java.awt.GraphicsConfiguration gc = getGraphicsConfiguration();
        if (gc == null) {
            return java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        }
        java.awt.Rectangle r = gc.getBounds();
        java.awt.Insets in = getToolkit().getScreenInsets(gc);
        return new java.awt.Rectangle(r.x + in.left, r.y + in.top, r.width - in.left - in.right,
                r.height - in.top - in.bottom);
    }

    // ------------------------------------------------------------------ interno

    /** En el hilo de JavaFX: arma la escena y entrega el tamaño preferido (o null si falló). */
    private void construir(Callable<Parent> constructor, Consumer<Dimension> listo) {
        ArranqueFX.enFX(() -> {
            RaizFX raiz;
            try {
                Parent contenido = constructor.call();
                raiz = RaizFX.envolver(contenido);
                if (contenido.getProperties().get(ANTES_DE_CERRAR) instanceof Consumer<?> c) {
                    @SuppressWarnings("unchecked")
                    Consumer<Runnable> revision = (Consumer<Runnable>) c;
                    antesDeCerrar = revision;
                    SwingUtilities.invokeLater(() -> setDefaultCloseOperation(DO_NOTHING_ON_CLOSE));
                }
            } catch (Exception ex) {
                listo.accept(null);
                SwingUtilities.invokeLater(() -> {
                    dispose();
                    throw new IllegalStateException("No se pudo construir la pantalla " + getTitle(), ex);
                });
                return;
            }
            raiz.getProperties().put(CLAVE, this);
            raiz.ponerMaximizar(() -> SwingUtilities.invokeLater(this::alternarMaximizar), maximizado);
            Scene escena = new Scene(raiz);
            TemaFX.estilizar(escena);
            raiz.applyCss();
            Dimension tam = new Dimension((int) Math.ceil(raiz.prefWidth(-1)), (int) Math.ceil(raiz.prefHeight(-1)));
            panelFX.setScene(escena);
            listo.accept(tam);
        });
    }

    private void abrir(Dimension tam) {
        panelFX.setPreferredSize(tam);
        pack();
        setLocationRelativeTo(getOwner());
        setVisible(true);
    }
}
