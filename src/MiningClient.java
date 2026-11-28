import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

// Cliente del pool: se conecta, hace login y mina las rondas que le manden.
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
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true);

            out.println(Protocol.CONNECT);

            // 1 = seguir buscando, 0 = parar.
            AtomicInteger stop = new AtomicInteger(1);
            Miner miner = null;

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
                    if (request == null) {
                        // Petición que no se entiende: se ignora.
                        continue;
                    }
                    // Parar el minero anterior antes de empezar el nuevo.
                    if (miner != null) {
                        stop.set(0);
                        miner.join();
                    }
                    out.println(Protocol.ACK);
                    out.flush();
                    stop.set(1);
                    miner = new Miner(request.from, request.to, request.data,
                            Protocol.DEFAULT_ZEROS, out, stop);
                    miner.start();
                } else if (Protocol.END.equals(line)) {
                    // La ronda ha terminado: el minero para, el cliente sigue leyendo.
                    stop.set(0);
                    if (miner != null) {
                        miner.join();
                    }
                } else {
                    System.out.println("El servidor responde: " + line);
                }
            }

            stop.set(0);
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
