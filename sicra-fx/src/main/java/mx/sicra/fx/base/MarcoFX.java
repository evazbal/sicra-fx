package mx.sicra.fx.base;

import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javafx.embed.swing.JFXPanel;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import mx.sicra.fx.componentes.RaizFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Ventana INDEPENDIENTE (JFrame, con su botón en la barra de tareas) con una pantalla JavaFX: para lo que debe
 * sobrevivir a la ventana que la abrió y no bloquear nada, como el visor de PDF. Para pantallas de un módulo, con
 * dueño y modalidad, use {@link VentanaFX}.
 */
public class MarcoFX extends JFrame {

    private final JFXPanel panelFX;

    public MarcoFX(String titulo) {
        super(titulo);
        ArranqueFX.asegurar();
        panelFX = new JFXPanel();
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(panelFX);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent e) {
                panelFX.requestFocusInWindow();
            }
        });
    }

    /**
     * Construye la escena en el hilo de JavaFX y luego, en el de Swing, corre {@code antesDeMostrar} (tamaño y
     * posición) y muestra la ventana. Si la construcción falla, cierra la ventana y entrega el error a
     * {@code alFallar} en el hilo de Swing (p. ej. para abrir la versión Swing de respaldo).
     */
    public void mostrar(Callable<Parent> constructor, Runnable antesDeMostrar, Consumer<Throwable> alFallar) {
        ArranqueFX.enFX(() -> {
            try {
                Parent contenido = constructor.call();
                Scene escena = new Scene(RaizFX.envolver(contenido));
                TemaFX.estilizar(escena);
                panelFX.setScene(escena);
            } catch (Throwable t) {
                SwingUtilities.invokeLater(() -> {
                    dispose();
                    if (alFallar != null) {
                        alFallar.accept(t);
                    }
                });
                return;
            }
            SwingUtilities.invokeLater(() -> {
                if (antesDeMostrar != null) {
                    antesDeMostrar.run();
                }
                setVisible(true);
                toFront();
            });
        });
    }

    /** Cambia el título (desde cualquier hilo). */
    public void titular(String titulo) {
        SwingUtilities.invokeLater(() -> setTitle(titulo));
    }

    /** Cierra la ventana (desde cualquier hilo). */
    public void cerrar() {
        SwingUtilities.invokeLater(this::dispose);
    }
}
