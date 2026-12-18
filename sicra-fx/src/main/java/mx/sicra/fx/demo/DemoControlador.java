package mx.sicra.fx.demo;

import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.StackPane;
import mx.sicra.core.InfoSiCRA;
import mx.sicra.fx.componentes.GraficaFX;
import mx.sicra.fx.tema.TemaFX;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.data.category.DefaultCategoryDataset;

/**
 * Controlador de la pantalla de demostración: prueba FXML, AtlantaFX, Ikonli y la gráfica JFreeChart
 * dibujada con FXGraphics2D. Los datos son de ejemplo, no salen de la base.
 */
public class DemoControlador {

    @FXML
    private Label lblVersion;
    @FXML
    private ToggleButton btnTema;
    @FXML
    private StackPane contenedorGrafica;

    @FXML
    private void initialize() {
        lblVersion.setText(InfoSiCRA.NOMBRE + " · sicra-core " + InfoSiCRA.version()
                + " · JavaFX " + System.getProperty("javafx.runtime.version"));
        btnTema.setSelected(TemaFX.esOscuro());
        contenedorGrafica.getChildren().add(new GraficaFX(graficaDeEjemplo()));
    }

    @FXML
    private void cambiarTema() {
        TemaFX.aplicar(btnTema.isSelected());
    }

    private static JFreeChart graficaDeEjemplo() {
        DefaultCategoryDataset datos = new DefaultCategoryDataset();
        String[] nutrientes = {"N", "P2O5", "K2O", "CaO", "MgO"};
        double[] demanda = {320, 90, 560, 180, 110};
        double[] aporte = {290, 105, 480, 150, 95};
        for (int i = 0; i < nutrientes.length; i++) {
            datos.addValue(demanda[i], "Demanda", nutrientes[i]);
            datos.addValue(aporte[i], "Aporte", nutrientes[i]);
        }
        return ChartFactory.createBarChart("Ejemplo: demanda vs aporte (kg/ha)", null, "kg/ha", datos,
                PlotOrientation.VERTICAL, true, true, false);
    }
}
