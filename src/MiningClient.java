import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;

// Cliente del pool: se conecta, hace login y mina las rondas que le manden.
// El hilo principal lee los mensajes del servidor y el equipo de mineros busca.
public final class MiningClient {

    public static void main(String[] args) {
        String host = "localhost";
        int port = Protocol.PORT;

        if (args.length > 0) {
            host = args[0];
        }
        if (args.length > 1) {
            port = Integer.parseInt(args[1]);
        }

        try {
            Socket socket = new Socket(host, port);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            SocketWriter writer = new SocketWriter(socket.getOutputStream());

            writer.send(Protocol.CONNECT);

            MinerGroup group = null;

            // Todas las líneas del servidor se atienden aquí. Si la ronda se abre
            // justo después del login, el new_request puede llegar antes que el
            // ack: las dos cosas se tratan igual y no se pierde ninguna.
            while (true) {
                String line = in.readLine();
                if (line == null) {
                    // El servidor ha cerrado la conexión: el cliente termina.
                    break;
                }

                if (line.startsWith(Protocol.NEW_REQUEST + " ")) {
                    Request request = parseRequest(line);
                    if (request == null || request.from > request.to) {
                        // Petición que no se entiende o rango invertido: se ignora.
                        continue;
                    }
                    // Parar el equipo anterior y esperar a todos antes del ack.
                    if (group != null) {
                        group.stop();
                        group.joinAll();
                    }
                    writer.send(Protocol.ACK);
                    group = new MinerGroup(request.from, request.to, request.data,
                            Protocol.DEFAULT_ZEROS, writer, Protocol.MINER_THREADS);
                    group.start();
                } else if (Protocol.END.equals(line)) {
                    // La ronda ha terminado: el equipo para, el cliente sigue leyendo.
                    if (group != null) {
                        group.stop();
                        group.joinAll();
                    }
                } else {
                    System.out.println("El servidor responde: " + line);
                }
            }

            // El socket se ha cerrado: el equipo para antes de cerrar el socket,
            // para que ningún hilo escriba en un socket cerrado.
            if (group != null) {
                group.stop();
                group.joinAll();
            }
            socket.close();
        } catch (IOException e) {
            System.out.println("No se ha podido conectar con " + host + ":" + port);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Los datos de una petición de minado.
    private static final class Request {
        private final int from;
        private final int to;
        private final String data;

        Request(int from, int to, String data) {
            this.from = from;
            this.to = to;
            this.data = data;
        }
    }

    // Lee una petición "new_request <ini>-<fin> <trama>". Si no se entiende, null.
    private static Request parseRequest(String line) {
        String[] parts = line.split(" ", 3);
        if (parts.length < 3) {
            return null;
        }
        String[] range = parts[1].split("-");
        if (range.length < 2) {
            return null;
        }
        try {
            return new Request(Integer.parseInt(range[0]), Integer.parseInt(range[1]), parts[2]);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
