package mx.sicra.fx.demo;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;
import mx.sicra.fx.componentes.RaizFX;
import mx.sicra.fx.tema.TemaFX;

/** Demostración de los componentes como aplicación JavaFX pura (Run File en NetBeans). */
public class DemoComponentes extends Application {

    @Override
    public void start(Stage escenario) throws Exception {
        TemaFX.aplicar(false);
        Scene escena = new Scene(RaizFX.envolver(
                FXMLLoader.load(DemoComponentes.class.getResource("DemoComponentes.fxml"))));
        TemaFX.estilizar(escena);
        escenario.setTitle("SiCRA-FX · Componentes");
        escenario.setScene(escena);
        escenario.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
