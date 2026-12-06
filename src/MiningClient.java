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
        int operationCount = 0;

        if (args.length > 0) {
            host = args[0];
        }
        if (args.length > 1) {
            port = Integer.parseInt(args[1]);
        }
        if (args.length > 2) {
            int requested = -1;
            try {
                requested = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                // No es un número: requested se queda en -1.
            }
            if (requested < 0) {
                System.out.println("El número de operaciones tiene que ser un número de 0 o más");
                return;
            }
            operationCount = requested;
        }

        try {
            Socket socket = new Socket(host, port);
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            SocketWriter writer = new SocketWriter(socket.getOutputStream());

            writer.send(Protocol.CONNECT);

            // Operaciones que aporta el cliente (por defecto, ninguna). Se mandan
            // con el mismo generador y el mismo escritor que el resto.
            TramaGenerator generator = new TramaGenerator();
            for (int i = 0; i < operationCount; i++) {
                String operation = generator.generateOperation();
                writer.send(Protocol.OPERATION + " " + operation);
                System.out.println("Operación enviada: " + operation);
            }

            // Ceros que hay que buscar: los que diga el servidor, o 2 si no dice ninguno.
            int zeros = Protocol.DEFAULT_ZEROS;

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
                            zeros, writer, Protocol.MINER_THREADS);
                    group.start();
                } else if (Protocol.END.equals(line)) {
                    // La ronda ha terminado: el equipo para, el cliente sigue leyendo.
                    if (group != null) {
                        group.stop();
                        group.joinAll();
                    }
                } else if (line.startsWith(Protocol.DIFFICULTY)) {
                    // La dificultad solo se usa si el mensaje vale; si no, se ignora
                    // en silencio y el cliente sigue con la que tenía.
                    int newZeros = readZeros(line);
                    if (newZeros > 0) {
                        zeros = newZeros;
                        System.out.println("Dificultad del servidor: " + zeros + " ceros");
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

    // Lee los ceros de un mensaje "difficulty <ceros>". Si el mensaje no vale, -1.
    private static int readZeros(String line) {
        String[] parts = line.split(" ");
        if (parts.length != 2) {
            return -1;
        }
        try {
            int zeros = Integer.parseInt(parts[1]);
            if (zeros < Protocol.MIN_ZEROS || zeros > Protocol.MAX_ZEROS) {
                return -1;
            }
            return zeros;
        } catch (NumberFormatException e) {
            return -1;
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
