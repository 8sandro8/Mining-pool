import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// Servidor del pool: acepta conexiones, lleva la lista de los clientes que han
// hecho login y abre las rondas de minado.
public final class MiningServer {

    private final ServerSocket serverSocket;
    private final ClientList clients = new ClientList();
    private final TramaGenerator generator = new TramaGenerator();
    private final AtomicInteger running = new AtomicInteger(1);
    private final Object handlersLock = new Object();
    private final List<ClientHandler> handlers = new ArrayList<>();
    private final Object roundLock = new Object();
    private final long roundIntervalMs;
    private final int difficulty;
    private final Thread acceptThread;
    private final Thread roundThread;
    private Round round;
    private int nextNumber = 1;

    public MiningServer() throws IOException {
        this(Protocol.PORT);
    }

    public MiningServer(int port) throws IOException {
        this(port, Protocol.ROUND_INTERVAL_MS);
    }

    public MiningServer(int port, long roundIntervalMs) throws IOException {
        this(port, roundIntervalMs, Protocol.DEFAULT_ZEROS);
    }

    public MiningServer(int port, long roundIntervalMs, int zeros) throws IOException {
        this.serverSocket = new ServerSocket(port);
        this.roundIntervalMs = roundIntervalMs;
        this.difficulty = zeros;
        this.acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        });
        this.roundThread = new Thread(new Runnable() {
            @Override
            public void run() {
                roundLoop();
            }
        });
    }

    // Arranca el servidor y se queda esperando.
    // args[0] = puerto (por defecto 3305), args[1] = intervalo entre rondas en segundos,
    // args[2] = ceros que hay que buscar (de 1 a 8, por defecto 2).
    public static void main(String[] args) {
        int port = Protocol.PORT;
        long seconds = Protocol.ROUND_INTERVAL_MS / 1000;
        int zeros = Protocol.DEFAULT_ZEROS;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }
        if (args.length > 1) {
            seconds = Long.parseLong(args[1]);
        }
        if (args.length > 2) {
            int requested = -1;
            try {
                requested = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                // No es un número: requested se queda en -1.
            }
            if (requested < Protocol.MIN_ZEROS || requested > Protocol.MAX_ZEROS) {
                System.out.println("La dificultad tiene que ser un número de "
                        + Protocol.MIN_ZEROS + " a " + Protocol.MAX_ZEROS);
                return;
            }
            zeros = requested;
        }

        try {
            MiningServer server = new MiningServer(port, seconds * 1000, zeros);
            server.start();
            System.out.println("Servidor escuchando en el puerto " + server.getPort()
                    + " (dificultad: " + zeros + " ceros)");
        } catch (IOException e) {
            System.out.println("No se ha podido abrir el puerto " + port);
        }
    }

    // Puerto donde está escuchando el servidor.
    public int getPort() {
        return serverSocket.getLocalPort();
    }

    // Cuántos clientes han hecho login.
    public int getClientCount() {
        return clients.size();
    }

    // Cuántos ceros hay que buscar en cada ronda.
    public int getDifficulty() {
        return difficulty;
    }

    // Arranca el hilo que acepta conexiones y el que abre las rondas.
    public void start() {
        acceptThread.start();
        roundThread.start();
    }

    // Para el servidor y cierra los sockets de los clientes.
    public void stop() {
        running.set(0);
        try {
            serverSocket.close();
        } catch (IOException e) {
            // El socket ya estaba cerrado.
        }
        // Cerrar los sockets de los clientes para que sus hilos salgan del readLine.
        for (ClientHandler handler : handlersSnapshot()) {
            handler.closeSocket();
        }
        // Despertar al hilo de las rondas, que está esperando el intervalo.
        roundThread.interrupt();
    }

    // Espera a que terminen el hilo que acepta, el de las rondas y los de los clientes.
    public void joinThreads(long millis) {
        join(acceptThread, millis);
        join(roundThread, millis);
        for (ClientHandler handler : handlersSnapshot()) {
            handler.join(millis);
        }
    }

    // El cliente dice que ha encontrado una solución.
    public void onSolution(ClientHandler client, int number) {
        Round current = currentRound();
        if (current != null) {
            current.trySolve(client, number);
        }
    }

    // El cliente ha terminado su rango o se ha ido.
    public void onClientFinished(ClientHandler client) {
        Round current = currentRound();
        if (current != null) {
            current.clientFinished(client);
        }
    }

    private static void join(Thread thread, long millis) {
        try {
            thread.join(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private Round currentRound() {
        synchronized (roundLock) {
            return round;
        }
    }

    // Copia de los handlers aceptados, para no recorrerla con el candado cogido.
    private List<ClientHandler> handlersSnapshot() {
        synchronized (handlersLock) {
            return new ArrayList<>(handlers);
        }
    }

    // Espera el intervalo y abre una ronda con los clientes que han hecho login.
    private void roundLoop() {
        while (running.get() == 1) {
            try {
                Thread.sleep(roundIntervalMs);
            } catch (InterruptedException e) {
                // El servidor se está parando: es una salida normal.
                Thread.currentThread().interrupt();
                return;
            }
            if (running.get() == 0) {
                return;
            }
            startRound();
        }
    }

    // Abre una ronda. Solo hay una activa: la nueva sustituye a la anterior.
    private void startRound() {
        // Solo participan los clientes que ya han recibido la dificultad.
        List<ClientHandler> ready = readyClients(clients.snapshot());
        if (ready.isEmpty()) {
            return;
        }
        Round newRound = new Round(generator, difficulty);
        synchronized (roundLock) {
            round = newRound;
        }
        newRound.start(ready);
    }

    // Los clientes que ya han recibido la dificultad. Los demás no cuentan para
    // la ronda ni se enteran de ella.
    static List<ClientHandler> readyClients(List<ClientHandler> clients) {
        List<ClientHandler> ready = new ArrayList<>();
        for (ClientHandler client : clients) {
            if (client.isReady()) {
                ready.add(client);
            }
        }
        return ready;
    }

    private void acceptLoop() {
        while (running.get() == 1) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket, clients, this, nextNumber);
                nextNumber++;
                synchronized (handlersLock) {
                    handlers.add(handler);
                }
                handler.start();
            } catch (IOException e) {
                if (running.get() == 0) {
                    // El servidor se está parando: es normal.
                    break;
                }
                System.out.println("No se ha podido aceptar una conexión: " + e.getMessage());
            }
        }
    }
}
