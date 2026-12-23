import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

// Ventana del cliente: carga la vista, la enseña y cierra el cliente al salir.
public class ClientWindow extends Application {

    private ClientWindowController controller;

    @Override
    public void start(Stage stage) throws Exception {
        FXMLLoader loader = new FXMLLoader(ClientWindow.class.getResource("client-view.fxml"));
        Scene scene = new Scene(loader.load(), 720, 480);
        controller = loader.getController();
        controller.setArguments(getParameters().getRaw());
        stage.setTitle("Cliente del pool");
        stage.setScene(scene);
        // Más holgura para la fila de arriba; el mínimo es el tamaño inicial.
        stage.setMinWidth(720);
        stage.setMinHeight(480);
        stage.show();
    }

    @Override
    public void stop() {
        if (controller != null) {
            controller.shutdown();
        }
    }
}
