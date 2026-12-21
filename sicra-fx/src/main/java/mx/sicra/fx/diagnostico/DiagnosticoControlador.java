package mx.sicra.fx.diagnostico;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import mx.sicra.core.InfoSiCRA;
import mx.sicra.core.datos.PoolConexiones;
import mx.sicra.fx.base.TareaFX;
import mx.sicra.fx.componentes.GraficaFX;
import mx.sicra.fx.tema.TemaFX;
import mx.sicra.fx.tema.TemaGraficas;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.plot.PlotOrientation;
import org.jfree.data.category.DefaultCategoryDataset;

/**
 * Controlador del diagnóstico: muestra el entorno de ejecución y prueba la conexión a la base en segundo
 * plano (solo lectura). La gráfica usa la Paleta de SiCRA con datos de ejemplo.
 */
public class DiagnosticoControlador {

    @FXML
    private Label lblJava;
    @FXML
    private Label lblJavaFX;
    @FXML
    private Label lblSistema;
    @FXML
    private Label lblCore;
    @FXML
    private Label lblTema;
    @FXML
    private Label lblBD;
    @FXML
    private Button btnProbar;
    @FXML
    private StackPane contenedorGrafica;
    @FXML
    private javafx.scene.layout.VBox contenedorTabla;

    @FXML
    private void initialize() {
        lblJava.setText(System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        lblJavaFX.setText(System.getProperty("javafx.runtime.version", "?"));
        lblSistema.setText(System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " · " + System.getProperty("os.arch"));
        lblCore.setText(InfoSiCRA.version());
        lblTema.setText(TemaFX.esOscuro() ? "Oscuro" : "Claro");
        lblBD.setText("Sin probar");
        contenedorGrafica.getChildren().add(new GraficaFX(graficaDeEjemplo()));
        MuestraTablaEditable.montar(contenedorTabla);
        probarConexion();
    }

    @FXML
    private void probarConexion() {
        btnProbar.setDisable(true);
        lblBD.setText("Probando…");
        TareaFX.ejecutar(DiagnosticoControlador::consultarServidor,
                texto -> {
                    lblBD.setText(texto);
                    btnProbar.setDisable(false);
                },
                error -> {
                    lblBD.setText("Sin conexión: " + error.getMessage());
                    btnProbar.setDisable(false);
                });
    }

    /** Se ejecuta en segundo plano: versión del servidor y última migración (solo lectura). */
    private static String consultarServidor() throws Exception {
        if (!PoolConexiones.disponible()) {
            return "Sin conexión: el pool aún no se ha iniciado.";
        }
        try (Connection c = PoolConexiones.obtenerConexion();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT VERSION(), "
                     + "(SELECT MAX(CAST(version AS UNSIGNED)) FROM flyway_schema_history WHERE success = 1)")) {
            rs.next();
            return "Conectada · MySQL " + rs.getString(1) + " · migración V" + rs.getInt(2);
        }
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
        JFreeChart g = ChartFactory.createBarChart("Ejemplo con la Paleta de SiCRA (kg/ha)", null, "kg/ha",
                datos, PlotOrientation.VERTICAL, true, true, false);
        TemaGraficas.aplicar(g);
        return g;
    }

}
