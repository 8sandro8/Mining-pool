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
    private final OperationPool pool = new OperationPool();
    private final AtomicInteger running = new AtomicInteger(1);
    private final Object handlersLock = new Object();
    private final List<ClientHandler> handlers = new ArrayList<>();
    private final Object roundLock = new Object();
    private final long roundIntervalMs;
    private final int difficulty;
    private final ServerEvents events;
    private final Thread acceptThread;
    private final Thread roundThread;
    private Round round;
    private int nextNumber = 1;

    public MiningServer(int port, long roundIntervalMs) throws IOException {
        this(port, roundIntervalMs, Protocol.DEFAULT_ZEROS, null);
    }

    public MiningServer(int port, long roundIntervalMs, int zeros) throws IOException {
        this(port, roundIntervalMs, zeros, null);
    }

    public MiningServer(int port, long roundIntervalMs, int zeros, ServerEvents events)
            throws IOException {
        this.serverSocket = new ServerSocket(port);
        this.roundIntervalMs = roundIntervalMs;
        this.difficulty = zeros;
        this.events = events;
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

    // main: args[0] puerto, args[1] segundos entre rondas, args[2] ceros; todos opcionales.
    public static void main(String[] args) {
        int port = Protocol.PORT;
        long seconds = Protocol.ROUND_INTERVAL_MS / 1000;
        int zeros = Protocol.DEFAULT_ZEROS;
        if (args.length > 0) {
            port = parsePort(args[0]);
        }
        if (args.length > 1) {
            seconds = parseSeconds(args[1]);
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
                System.exit(1);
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

    // Lee los segundos entre rondas y comprueba que son 1 o más.
    private static long parseSeconds(String value) {
        long seconds = -1;
        try {
            seconds = Long.parseLong(value);
        } catch (NumberFormatException e) {
            // No es un número: se queda en -1.
        }
        // El intervalo se multiplica por 1000: este límite evita que desborde.
        if (seconds < 1 || seconds > Long.MAX_VALUE / 1000) {
            System.out.println("Los segundos entre rondas tienen que ser un número de 1 o más");
            System.exit(1);
        }
        return seconds;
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

    // Arranca el hilo que abre las rondas y el que acepta conexiones. Primero el
    // de las rondas: cuando llegue el primer cliente ya está en marcha.
    public void start() {
        roundThread.start();
        acceptThread.start();
    }

    // Dice si los dos hilos del servidor siguen vivos. No coge ningún candado.
    public boolean isAlive() {
        return acceptThread.isAlive() && roundThread.isAlive();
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

    // Si la operación completa una tanda, se avisa al hilo de las rondas.
    public void onOperation(String op) {
        String batch = pool.add(op);
        if (batch != null && roundThread.isAlive()) {
            roundThread.interrupt();
        }
    }

    // Cuántas operaciones sueltas están esperando en el depósito. Visible solo
    // dentro del paquete: lo usan las comprobaciones.
    int pendingOperations() {
        return pool.pendingCount();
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

    // Abre las rondas: las del temporizador y las que abren las tandas de los
    // clientes. Solo hay una activa: la nueva sustituye a la anterior.
    private void roundLoop() {
        long nextRoundAt = System.currentTimeMillis() + roundIntervalMs;
        while (running.get() == 1) {
            // ¿Hay una tanda completa y clientes listos? Se abre una ronda con
            // esa trama. La tanda solo se saca si la ronda se puede abrir.
            if (pool.hasBatch()) {
                List<ClientHandler> ready = readyNow();
                if (!ready.isEmpty()) {
                    String batch = pool.takeBatch();
                    startRound(batch, ready);
                    if (pool.hasBatch()) {
                        // Hay más tandas: se sigue sin dormir.
                        continue;
                    }
                }
                // Hay tanda pero no hay clientes listos: espera en la cola.
            }

            // Duerme hasta la próxima ronda del temporizador.
            sleepUntil(nextRoundAt);
            if (running.get() == 0) {
                return;
            }
            if (System.currentTimeMillis() >= nextRoundAt) {
                List<ClientHandler> ready = readyNow();
                if (!ready.isEmpty()) {
                    startRound(generator.generate(Protocol.TRAMA_OPERATIONS), ready);
                }
                // El temporizador sigue a lo suyo: no lo reinicia ninguna ronda.
                nextRoundAt = System.currentTimeMillis() + roundIntervalMs;
            }
        }
    }

    // Duerme hasta la fecha indicada. Si le interrumpen, vuelve enseguida.
    private void sleepUntil(long deadline) {
        long remaining = deadline - System.currentTimeMillis();
        if (remaining <= 0) {
            return;
        }
        try {
            Thread.sleep(remaining);
        } catch (InterruptedException e) {
            if (running.get() == 0) {
                // El servidor se está parando: es una salida normal.
                return;
            }
            // Es un aviso de que hay una tanda: se sigue. No se vuelve a
            // interrumpir, o el hilo entraría en un bucle de InterruptedException.
        }
    }

    // Abre una ronda con la trama dada. Solo hay una activa: la nueva sustituye
    // a la anterior.
    private void startRound(String data, List<ClientHandler> ready) {
        Round newRound = new Round(data, difficulty, events);
        synchronized (roundLock) {
            round = newRound;
        }
        newRound.start(ready);
    }

    // Los clientes que ya han recibido la dificultad: los que pueden minar.
    private List<ClientHandler> readyNow() {
        return readyClients(clients.snapshot());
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
                ClientHandler handler = new ClientHandler(socket, clients, this, nextNumber, events);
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
