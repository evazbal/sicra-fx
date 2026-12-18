package mx.sicra.fx.demo;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javafx.fxml.FXMLLoader;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.tema.TemaFX;

/**
 * Demostración del puente: una ventana Swing (simula el Dashboard de Pineapple) abre la pantalla JavaFX en un
 * diálogo modal {@link VentanaFX}. Es el mecanismo de convivencia durante la migración.
 */
public final class DemoPuenteSwing {

    private DemoPuenteSwing() {
    }

    public static void main(String[] args) {
        ArranqueFX.asegurar();
        ArranqueFX.enFX(() -> TemaFX.aplicar(false));
        SwingUtilities.invokeLater(() -> {
            JFrame dashboard = new JFrame("Dashboard Swing (simulado)");
            dashboard.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            JButton abrir = new JButton("Abrir pantalla JavaFX");
            abrir.addActionListener(e -> new VentanaFX(dashboard, "SiCRA-FX dentro de Swing", true)
                    .mostrar(() -> FXMLLoader.load(DemoPuenteSwing.class.getResource("Demo.fxml"))));
            JPanel botones = new JPanel(new FlowLayout());
            botones.add(abrir);
            dashboard.add(new JLabel("  Esta ventana es Swing, como el Dashboard actual."), BorderLayout.NORTH);
            dashboard.add(botones, BorderLayout.CENTER);
            dashboard.setSize(420, 140);
            dashboard.setLocationRelativeTo(null);
            dashboard.setVisible(true);
        });
    }
}
