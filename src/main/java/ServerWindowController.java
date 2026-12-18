import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;

// Controlador de la ventana del servidor: valida, arranca/para y enseña los avisos.
public class ServerWindowController implements ServerEvents {

    private static final int MAX_LINES = 500;
    @FXML private TextField portField;
    @FXML private TextField secondsField;
    @FXML private TextField difficultyField;
    @FXML private Button startButton;
    @FXML private Label statusLabel;
    @FXML private Label clientsCountLabel;
    @FXML private TextArea clientsArea;
    @FXML private TextArea packetsArea;
    @FXML private TextArea solutionsArea;

    private final List<Integer> connected = new ArrayList<>();
    private MiningServer server;
    private boolean stopping;

    // Prepara los campos con los argumentos: puerto, segundos y dificultad.
    public void setArguments(List<String> args) {
        String port = "3305";
        String seconds = "300";
        String zeros = "2";
        if (args.size() > 0) {
            port = args.get(0);
        }
        if (args.size() > 1) {
            seconds = args.get(1);
        }
        if (args.size() > 2) {
            zeros = args.get(2);
        }
        portField.setText(port);
        secondsField.setText(seconds);
        difficultyField.setText(zeros);
        clientsCountLabel.setText("Conectados: 0");
    }

    // El botón arranca o para según el estado del servidor.
    @FXML
    protected void onStartStop() {
        if (server != null) {
            stopServer();
        } else {
            startServer();
        }
    }

    // Valida los campos y arranca el servidor en el hilo de JavaFX.
    private void startServer() {
        int port = readPort();
        if (port < 0) {
            return;
        }
        long seconds = readSeconds();
        if (seconds < 0) {
            return;
        }
        int zeros = readZeros();
        if (zeros < 0) {
            return;
        }

        clearZones();
        if (!openServer(port, seconds, zeros)) {
            return;
        }

        stopping = false;
        setFieldsDisabled(true);
        startButton.setText("Parar");
        statusLabel.setText("Arrancando en el puerto " + port + "...");

        startServerThread(server, port, zeros);
    }

    // Vacía las tres zonas y el contador antes de arrancar.
    private void clearZones() {
        connected.clear();
        refreshClients();
        packetsArea.clear();
        solutionsArea.clear();
    }

    // Crea el servidor; si el puerto está ocupado, avisa y devuelve false.
    private boolean openServer(int port, long seconds, int zeros) {
        try {
            server = new MiningServer(port, seconds * 1000L, zeros, this);
        } catch (IOException e) {
            statusLabel.setText("No se ha podido abrir el puerto " + port);
            return false;
        }
        return true;
    }

    // Arranca el servidor en un hilo daemon y recupera los controles al terminar.
    private void startServerThread(final MiningServer runningServer, final int runningPort,
            final int runningZeros) {
        Thread thread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    runningServer.start();
                    Platform.runLater(new Runnable() {
                        @Override
                        public void run() {
                            statusLabel.setText("Servidor escuchando en el puerto " + runningPort
                                    + " (dificultad: " + runningZeros + " ceros)");
                        }
                    });
                    while (runningServer.isAlive()) {
                        Thread.sleep(200);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } finally {
                    runningServer.stop();
                    runningServer.joinThreads(1000);
                    Platform.runLater(new Runnable() {
                        @Override
                        public void run() {
                            finishServer(runningServer);
                        }
                    });
                }
            }
        });
        thread.setDaemon(true);
        thread.start();
    }

    private int readPort() {
        int port = -1;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            // No es un número: se queda en -1.
        }
        if (port < 1 || port > 65535) {
            statusLabel.setText("El puerto tiene que ser un número entre 1 y 65535");
            return -1;
        }
        return port;
    }

    private long readSeconds() {
        long seconds = -1;
        try {
            seconds = Long.parseLong(secondsField.getText().trim());
        } catch (NumberFormatException e) {
            // No es un número: se queda en -1.
        }
        if (seconds < 1 || seconds > Long.MAX_VALUE / 1000) {
            statusLabel.setText("Los segundos entre rondas tienen que ser un número de 1 o más");
            return -1;
        }
        return seconds;
    }

    private int readZeros() {
        int zeros = -1;
        try {
            zeros = Integer.parseInt(difficultyField.getText().trim());
        } catch (NumberFormatException e) {
            // No es un número: se queda en -1.
        }
        if (zeros < Protocol.MIN_ZEROS || zeros > Protocol.MAX_ZEROS) {
            statusLabel.setText("La dificultad tiene que ser un número de 1 a 5");
            return -1;
        }
        return zeros;
    }

    private void stopServer() {
        if (server == null) {
            return;
        }
        stopping = true;
        startButton.setDisable(true);
        statusLabel.setText("Parando...");
        server.stop();
    }

    // Vuelve a dejar los controles listos cuando el servidor ha terminado.
    private void finishServer(MiningServer finished) {
        if (server != finished) {
            return;
        }
        boolean wasStopping = stopping;
        server = null;
        stopping = false;
        setFieldsDisabled(false);
        startButton.setDisable(false);
        startButton.setText("Arrancar");
        if (wasStopping) {
            statusLabel.setText("Parado");
        } else {
            statusLabel.setText("El servidor se ha parado");
        }
    }

    // Al cerrar la ventana: para el servidor y espera un poco a sus hilos.
    public void shutdown() {
        if (server != null) {
            stopping = true;
            server.stop();
            server.joinThreads(1000);
        }
    }

    private void setFieldsDisabled(boolean disabled) {
        portField.setDisable(disabled);
        secondsField.setDisable(disabled);
        difficultyField.setDisable(disabled);
    }

    // Deja la zona de conexiones con los clientes que hay ahora.
    private void refreshClients() {
        clientsArea.clear();
        for (int i = 0; i < connected.size(); i++) {
            clientsArea.appendText("Cliente " + connected.get(i) + "\n");
        }
        clientsCountLabel.setText("Conectados: " + connected.size());
        clientsArea.positionCaret(clientsArea.getLength());
    }

    // Añade una línea y tira las más viejas si ya hay 500.
    private void appendLimited(TextArea area, String line) {
        area.appendText(line + "\n");
        String text = area.getText();
        int lines = countLines(text);
        if (lines > MAX_LINES) {
            int remove = lines - MAX_LINES;
            int index = 0;
            for (int i = 0; i < remove; i++) {
                int newline = text.indexOf('\n', index);
                if (newline < 0) {
                    break;
                }
                index = newline + 1;
            }
            area.setText(text.substring(index));
        }
        area.positionCaret(area.getLength());
    }

    private int countLines(String text) {
        int lines = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                lines++;
            }
        }
        return lines;
    }

    @Override
    public void clientConnected(final int number) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                if (!connected.contains(Integer.valueOf(number))) {
                    connected.add(Integer.valueOf(number));
                }
                refreshClients();
            }
        });
    }

    @Override
    public void clientDisconnected(final int number) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                connected.remove(Integer.valueOf(number));
                refreshClients();
            }
        });
    }

    @Override
    public void roundStarted(final String data, final int clients) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                String text = clients == 1 ? " cliente" : " clientes";
                appendLimited(packetsArea, "Ronda para " + clients + text);
                appendLimited(packetsArea, "Trama: " + data);
                statusLabel.setText("Ronda en curso");
            }
        });
    }

    @Override
    public void requestSent(final int clientNumber, final int from, final int to) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                appendLimited(packetsArea, "Cliente " + clientNumber
                        + ": new_request " + from + "-" + to);
            }
        });
    }

    @Override
    public void solutionFound(final int clientNumber, final int number) {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                appendLimited(solutionsArea, "Cliente " + clientNumber + ": solución " + number);
                statusLabel.setText("Ronda cerrada con solución");
            }
        });
    }

    @Override
    public void roundWithoutSolution() {
        Platform.runLater(new Runnable() {
            @Override
            public void run() {
                appendLimited(solutionsArea, "Ronda sin solución");
                statusLabel.setText("Ronda cerrada sin solución");
            }
        });
    }
}
