import java.util.List;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

// Controlador de la ventana: recibe los avisos del cliente y los enseña.
public class ClientWindowController implements ClientEvents {

    @FXML
    private TextField hostField;
    @FXML
    private TextField portField;
    @FXML
    private TextField operationsField;
    @FXML
    private Button connectButton;
    @FXML
    private Label statusLabel;
    @FXML
    private Label difficultyLabel;
    @FXML
    private Label rangeLabel;
    @FXML
    private Label lastNumberLabel;
    @FXML
    private Label solutionLabel;
    @FXML
    private ProgressBar progressBar;
    @FXML
    private Label progressLabel;
    @FXML
    private TextArea messagesArea;

    private MiningClient client;
    private String sessionHost;
    private int sessionPort;

    // Prepara los campos con los argumentos: host, puerto y operaciones.
    public void setArguments(List<String> args) {
        String host = "localhost";
        String port = String.valueOf(Protocol.PORT);
        String operations = "0";
        if (args.size() > 0) {
            host = args.get(0);
        }
        if (args.size() > 1) {
            port = args.get(1);
        }
        if (args.size() > 2) {
            operations = args.get(2);
        }
        hostField.setText(host);
        portField.setText(port);
        operationsField.setText(operations);
    }

    // Pulsa Conectar: valida los campos y arranca un cliente nuevo.
    @FXML
    protected void onConnect() {
        String host = hostField.getText().trim();
        String portText = portField.getText().trim();
        String operationsText = operationsField.getText().trim();

        if (host.isEmpty()) {
            appendMessage("El servidor no puede estar vacío");
            return;
        }

        int port;
        try {
            port = Integer.parseInt(portText);
        } catch (NumberFormatException e) {
            appendMessage("El puerto tiene que ser un número");
            return;
        }
        if (port < 1 || port > 65535) {
            appendMessage("El puerto tiene que estar entre 1 y 65535");
            return;
        }

        int operations;
        try {
            operations = Integer.parseInt(operationsText);
        } catch (NumberFormatException e) {
            appendMessage("El número de operaciones tiene que ser un número de 0 o más");
            return;
        }
        if (operations < 0) {
            appendMessage("El número de operaciones tiene que ser un número de 0 o más");
            return;
        }

        sessionHost = host;
        sessionPort = port;
        final MiningClient newClient = new MiningClient(host, port, operations, this);
        client = newClient;

        statusLabel.setText("Conectando a " + host + ":" + port);
        setControlsDisabled(true);

        // El cliente va en su propio hilo, daemon para que cerrar la ventana no
        // deje el proceso colgado si el connect se queda bloqueado.
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    newClient.run();
                } finally {
                    Platform.runLater(new Runnable() {
                        @Override
                        public void run() {
                            finishSession(newClient);
                        }
                    });
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    // Cierra el cliente al cerrar la ventana.
    public void shutdown() {
        if (client != null) {
            client.stop();
        }
    }

    // Copia de seguridad: si el cliente termina sin avisar, reactiva los controles.
    private void finishSession(MiningClient finished) {
        if (client != finished) {
            return;
        }
        client = null;
        statusLabel.setText("Desconectado");
        setControlsDisabled(false);
    }

    private void setControlsDisabled(boolean disabled) {
        connectButton.setDisable(disabled);
        hostField.setDisable(disabled);
        portField.setDisable(disabled);
        operationsField.setDisable(disabled);
    }

    private void appendMessage(String text) {
        messagesArea.appendText(text + "\n");
    }

    @Override
    public void serverMessage(final String line) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                appendMessage("Servidor: " + line);
            }
        });
    }

    @Override
    public void clientMessage(final String line) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                appendMessage("Cliente: " + line);
            }
        });
    }

    @Override
    public void connected(final String ack) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                statusLabel.setText("Conectado a " + sessionHost + ":" + sessionPort);
            }
        });
    }

    @Override
    public void difficulty(final int zeros) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                difficultyLabel.setText("Dificultad: " + zeros + " ceros");
            }
        });
    }

    @Override
    public void requestReceived(final int from, final int to, final String data) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                int total = to - from + 1;
                statusLabel.setText("Ronda en curso");
                rangeLabel.setText("Rango: " + from + "-" + to);
                progressBar.setProgress(0.0);
                progressLabel.setText("0/" + total);
                lastNumberLabel.setText("Último número: " + from);
                solutionLabel.setText("Solución: -");
            }
        });
    }

    @Override
    public void progress(final int checked, final int total, final int lastNumber) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                double value = 0.0;
                if (total > 0) {
                    value = (double) checked / total;
                }
                progressBar.setProgress(value);
                progressLabel.setText(checked + "/" + total);
                lastNumberLabel.setText("Último número: " + lastNumber);
            }
        });
    }

    @Override
    public void solutionSent(final int number) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                solutionLabel.setText("Solución: " + number + " (enviada)");
            }
        });
    }

    @Override
    public void roundFinished() {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                statusLabel.setText("Ronda terminada");
            }
        });
    }

    @Override
    public void disconnected(final String reason) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                client = null;
                statusLabel.setText("Desconectado: " + reason);
                appendMessage("Desconectado: " + reason);
                setControlsDisabled(false);
            }
        });
    }
}
