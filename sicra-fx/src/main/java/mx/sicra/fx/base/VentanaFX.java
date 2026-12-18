package mx.sicra.fx.base;

import java.awt.Dimension;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.Callable;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;
import mx.sicra.fx.tema.TemaFX;

/**
 * Puente Swing → JavaFX: un {@link JDialog} de Swing que contiene una pantalla JavaFX.
 *
 * <p>Permite que el Dashboard Swing de Pineapple abra módulos ya migrados conservando dueño, modalidad,
 * {@code DISPOSE_ON_CLOSE} y el control de ventanas existente.</p>
 *
 * <p>Hilos: el diálogo se crea y se muestra en el hilo de Swing (EDT); la escena se construye en el hilo de
 * JavaFX. Modal = {@code DOCUMENT_MODAL} (no congela visores PDF abiertos aparte).</p>
 */
public class VentanaFX extends JDialog {

    private final JFXPanel panelFX;

    public VentanaFX(Window duenio, String titulo, boolean modal) {
        super(duenio, titulo, modal ? ModalityType.DOCUMENT_MODAL : ModalityType.MODELESS);
        ArranqueFX.asegurar();
        this.panelFX = new JFXPanel();
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(panelFX);
        // El foco pedido justo tras setVisible se pierde en diálogos modales: se pide al abrirse.
        addWindowOpened();
    }

    private void addWindowOpened() {
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                panelFX.requestFocusInWindow();
            }
        });
    }

    /**
     * Construye la escena en el hilo de JavaFX y después muestra el diálogo en el hilo de Swing.
     * Se llama desde el hilo de Swing.
     *
     * @param constructor crea la raíz de la escena (normalmente cargando un FXML)
     */
    public void mostrar(Callable<Parent> constructor) {
        ArranqueFX.enFX(() -> {
            Parent raiz;
            try {
                raiz = constructor.call();
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> {
                    dispose();
                    throw new IllegalStateException("No se pudo construir la pantalla " + getTitle(), ex);
                });
                return;
            }
            Scene escena = new Scene(raiz);
            TemaFX.estilizar(escena);
            raiz.applyCss();
            int ancho = (int) Math.ceil(raiz.prefWidth(-1));
            int alto = (int) Math.ceil(raiz.prefHeight(-1));
            panelFX.setScene(escena);
            SwingUtilities.invokeLater(() -> {
                panelFX.setPreferredSize(new Dimension(ancho, alto));
                pack();
                setLocationRelativeTo(getOwner());
                setVisible(true);
            });
        });
    }
}
