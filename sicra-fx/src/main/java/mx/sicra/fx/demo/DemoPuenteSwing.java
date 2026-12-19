package mx.sicra.fx.demo;

import atlantafx.base.theme.Styles;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Optional;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import mx.sicra.fx.base.ArranqueFX;
import mx.sicra.fx.base.VentanaFX;
import mx.sicra.fx.componentes.TablaFX;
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
            JButton componentes = new JButton("Componentes");
            componentes.addActionListener(e -> new VentanaFX(dashboard, "Componentes de SiCRA-FX", true)
                    .mostrar(() -> FXMLLoader.load(DemoPuenteSwing.class.getResource("DemoComponentes.fxml"))));
            JButton selector = new JButton("Selector (devuelve resultado)");
            selector.addActionListener(e -> {
                Optional<String> elegido = new VentanaFX(dashboard, "Seleccione un ciclo", true)
                        .mostrarYEsperar(DemoPuenteSwing::selectorDeEjemplo);
                JOptionPane.showMessageDialog(dashboard, elegido.map(c -> "Swing recibió: " + c)
                        .orElse("Se cerró sin elegir"));
            });
            JPanel botones = new JPanel(new FlowLayout());
            botones.add(abrir);
            botones.add(componentes);
            botones.add(selector);
            dashboard.add(new JLabel("  Esta ventana es Swing, como el Dashboard actual."), BorderLayout.NORTH);
            dashboard.add(botones, BorderLayout.CENTER);
            dashboard.setSize(620, 140);
            dashboard.setLocationRelativeTo(null);
            dashboard.setVisible(true);
        });
    }

    /** Selector mínimo: doble clic/Enter o "Elegir" devuelve el ciclo a Swing con cerrarCon. */
    private static Parent selectorDeEjemplo() {
        TablaFX<String> tabla = new TablaFX<>();
        tabla.columnaTexto("Ciclo", c -> c);
        tabla.setDatos(List.of("2026-2027", "2025-2027", "2025-2026", "2024-2025"));
        tabla.setAlActivar(c -> VentanaFX.de(tabla).ifPresent(v -> v.cerrarCon(c)));
        Button elegir = new Button("Elegir");
        elegir.getStyleClass().add(Styles.ACCENT);
        elegir.disableProperty().bind(tabla.seleccionado().isNull());
        elegir.setOnAction(ev -> VentanaFX.de(tabla).ifPresent(v -> v.cerrarCon(tabla.seleccionado().get())));
        HBox pie = new HBox(elegir);
        pie.setAlignment(Pos.CENTER_RIGHT);
        VBox raiz = new VBox(10, tabla, pie);
        raiz.setPadding(new Insets(14));
        raiz.setPrefSize(320, 280);
        return raiz;
    }
}
