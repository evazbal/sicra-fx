package mx.sicra.fx.demo;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import mx.sicra.fx.tema.TemaFX;

/**
 * Demostración como aplicación JavaFX pura (así arrancará SiCRA en la Fase 7).
 * Ejecutar: "Run" en NetBeans, o {@code ./mvnw -q install -DskipTests && ./mvnw -pl sicra-fx exec:exec}.
 */
public class DemoSiCRA extends Application {

    @Override
    public void start(Stage escenario) throws Exception {
        TemaFX.aplicar(false);
        Parent raiz = FXMLLoader.load(DemoSiCRA.class.getResource("Demo.fxml"));
        escenario.setTitle("SiCRA-FX · Demostración");
        escenario.setScene(new Scene(raiz));
        escenario.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
