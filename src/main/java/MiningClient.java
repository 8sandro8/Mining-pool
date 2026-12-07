import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Socket;

// Cliente del pool: se conecta, hace login y mina las rondas que le manden.
// El hilo principal lee los mensajes del servidor y el equipo de mineros busca.
public final class MiningClient {

    private final String host;
    private final int port;
    private final int operationCount;
    private final ClientEvents events;
    private final Object socketLock = new Object();
    private Socket socket;
    private boolean stopped;
    private Thread reader;

    public MiningClient(String host, int port, int operationCount, ClientEvents events) {
        this.host = host;
        this.port = port;
        this.operationCount = operationCount;
        this.events = events;
    }

    public static void main(String[] args) {
        String host = "localhost";
        int port = Protocol.PORT;
        int operationCount = 0;

        if (args.length > 0) {
            host = args[0];
        }
        if (args.length > 1) {
            port = parsePort(args[1]);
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
                System.exit(1);
            }
            operationCount = requested;
        }

        new MiningClient(host, port, operationCount, null).run();
    }

    // Lee el puerto y comprueba que está entre 1 y 65535.
    private static int parsePort(String value) {
        int port = -1;
        try {
            port = Integer.parseInt(value);
        } catch (NumberFormatException e) {
            // No es un número: se queda en -1.
        }
        if (port < 1 || port > 65535) {
            System.out.println("El puerto tiene que ser un número entre 1 y 65535");
            System.exit(1);
        }
        return port;
    }

    // Se conecta y atiende las líneas del servidor hasta que se cierre la conexión.
    public void run() {
        synchronized (socketLock) {
            reader = Thread.currentThread();
        }
        // Hueco de un elemento: así los métodos pueden cambiar el grupo y el finally lo ve.
        MinerGroup[] group = new MinerGroup[1];
        boolean connected = false;
        String reason = null;

        try {
            if (!connect()) {
                reason = "Conexión cerrada";
                return;
            }
            connected = true;
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            SocketWriter writer = new SocketWriter(socket.getOutputStream());
            sendConnect(writer);
            sendOperations(writer);
            reason = readLoop(in, writer, group);
        } catch (IOException e) {
            reason = handleIOException(connected);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            reason = "Conexión cerrada";
        } finally {
            finish(group[0], reason);
        }
    }

    // Lee las líneas del servidor y reparte cada una.
    private String readLoop(BufferedReader in, SocketWriter writer, MinerGroup[] group)
            throws IOException, InterruptedException {
        int zeros = Protocol.DEFAULT_ZEROS;
        // Se atienden todas las líneas; el new_request puede llegar antes que el ack.
        while (true) {
            String line = in.readLine();
            if (line == null) {
                return isStopped() ? "Conexión cerrada"
                        : "El servidor ha cerrado la conexión";
            }
            if (events != null) {
                events.serverMessage(line);
            }
            if (Protocol.isAck(line)) {
                handleAck(line);
            } else if (line.startsWith(Protocol.NEW_REQUEST + " ")) {
                handleRequest(line, group, zeros, writer);
            } else if (Protocol.END.equals(line)) {
                handleEnd(group);
            } else if (line.startsWith(Protocol.DIFFICULTY)) {
                zeros = handleDifficulty(line, zeros);
            } else {
                System.out.println("El servidor responde: " + line);
            }
        }
    }

    // Imprime el error de E/S y devuelve el motivo.
    private String handleIOException(boolean connected) {
        if (isStopped()) {
            return "Conexión cerrada";
        }
        System.out.println("No se ha podido conectar con " + host + ":" + port);
        if (connected) {
            return "Se ha perdido la conexión con el servidor";
        }
        return "No se ha podido conectar con " + host + ":" + port;
    }

    // Primero se para el grupo de mineros; luego se cierra el socket y se avisa
    // una sola vez, para que no lleguen eventos después de Desconectado.
    private void finish(MinerGroup group, String reason) {
        if (group != null) {
            group.stop();
            try {
                group.joinAll();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        closeSocket();
        if (events != null && reason != null) {
            events.disconnected(reason);
        }
    }

    // Abre el socket y lo publica bajo el candado; false si la ventana pidió cerrar.
    private boolean connect() throws IOException {
        Socket newSocket = new Socket(host, port);
        boolean closeBeforeStart;
        synchronized (socketLock) {
            closeBeforeStart = stopped;
            if (!closeBeforeStart) {
                socket = newSocket;
            }
        }
        if (closeBeforeStart) {
            // La ventana ha pedido cerrar mientras se conectaba.
            closeQuietly(newSocket);
            return false;
        }
        return true;
    }

    // Manda el connect y avisa a los eventos.
    private void sendConnect(SocketWriter writer) {
        writer.send(Protocol.CONNECT);
        if (events != null) {
            events.clientMessage(Protocol.CONNECT);
        }
    }

    // Manda las operaciones que aporta el cliente.
    private void sendOperations(SocketWriter writer) {
        TramaGenerator generator = new TramaGenerator();
        for (int i = 0; i < operationCount; i++) {
            String operation = generator.generateOperation();
            String message = Protocol.OPERATION + " " + operation;
            writer.send(message);
            if (events != null) {
                events.clientMessage(message);
            }
            System.out.println("Operación enviada: " + operation);
        }
    }

    // Trata el ack del login.
    private void handleAck(String line) {
        if (events != null) {
            events.connected(line);
        }
        System.out.println("El servidor responde: " + line);
    }

    // Trata un new_request: para el grupo anterior y arranca el nuevo.
    private void handleRequest(String line, MinerGroup[] group, int zeros,
            SocketWriter writer) throws InterruptedException {
        Request request = parseRequest(line);
        if (request == null || request.from > request.to) {
            // Petición que no se entiende o rango invertido: se ignora.
            return;
        }
        // Se para el grupo anterior y se espera a que acabe antes del ack.
        if (group[0] != null) {
            group[0].stop();
            group[0].joinAll();
            group[0] = null;
        }
        writer.send(Protocol.ACK);
        if (events != null) {
            events.clientMessage(Protocol.ACK);
            events.requestReceived(request.from, request.to, request.data);
            events.progress(0, request.to - request.from + 1, request.from);
        }
        group[0] = new MinerGroup(request.from, request.to, request.data,
                zeros, writer, Protocol.MINER_THREADS, events);
        group[0].start();
    }

    // Trata el end: para el grupo y avisa del final de ronda.
    private void handleEnd(MinerGroup[] group) throws InterruptedException {
        if (group[0] != null) {
            group[0].stop();
            group[0].joinAll();
            if (events != null) {
                events.progress(group[0].getChecked(), group[0].getTotal(),
                        group[0].getLastNumber());
            }
            group[0] = null;
        }
        if (events != null) {
            events.roundFinished();
        }
    }

    // Lee y aplica la dificultad; si no vale, se queda como estaba.
    private int handleDifficulty(String line, int zeros) {
        int newZeros = readZeros(line);
        if (newZeros > 0) {
            zeros = newZeros;
            System.out.println("Dificultad del servidor: " + zeros + " ceros");
            if (events != null) {
                events.difficulty(zeros);
            }
        }
        return zeros;
    }

    // Cierra la conexión y espera al lector, para que no queden hilos vivos.
    public void stop() {
        Thread current;
        synchronized (socketLock) {
            stopped = true;
            current = reader;
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException e) {
                    // El socket ya estaba cerrado: no hay nada que hacer.
                }
            }
        }
        if (current != null && current != Thread.currentThread()) {
            try {
                current.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // Dice si la ventana ha pedido cerrar la conexión.
    private boolean isStopped() {
        synchronized (socketLock) {
            return stopped;
        }
    }

    private void closeSocket() {
        synchronized (socketLock) {
            if (socket != null) {
                try {
                    socket.close();
                } catch (IOException e) {
                    // El socket ya estaba cerrado: no hay nada que hacer.
                }
                socket = null;
            }
        }
    }

    private static void closeQuietly(Socket socket) {
        try {
            socket.close();
        } catch (IOException e) {
            // El socket ya estaba cerrado: no hay nada que hacer.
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
