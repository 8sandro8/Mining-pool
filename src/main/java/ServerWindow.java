import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

// Ventana del servidor: carga la vista, la enseña y para el servidor al salir.
public class ServerWindow extends Application {

    private ServerWindowController controller;

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(ServerWindow.class.getResource("server-view.fxml"));
        Scene scene = new Scene(loader.load(), 900, 600);
        controller = loader.getController();
        controller.setArguments(getParameters().getRaw());
        stage.setTitle("Servidor del pool");
        stage.setScene(scene);
        // Tamaño mínimo para que no se corten los textos al redimensionar.
        stage.setMinWidth(600);
        stage.setMinHeight(400);
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }
}
