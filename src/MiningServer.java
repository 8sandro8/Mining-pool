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
        this.serverSocket = new ServerSocket(port);
        this.roundIntervalMs = roundIntervalMs;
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
    // args[0] = puerto (por defecto 3305), args[1] = intervalo entre rondas en segundos.
    public static void main(String[] args) {
        int port = Protocol.PORT;
        long seconds = Protocol.ROUND_INTERVAL_MS / 1000;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }
        if (args.length > 1) {
            seconds = Long.parseLong(args[1]);
        }

        try {
            MiningServer server = new MiningServer(port, seconds * 1000);
            server.start();
            System.out.println("Servidor escuchando en el puerto " + server.getPort());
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
        List<ClientHandler> connected = clients.snapshot();
        if (connected.isEmpty()) {
            return;
        }
        Round newRound = new Round(generator, Protocol.DEFAULT_ZEROS);
        synchronized (roundLock) {
            round = newRound;
        }
        newRound.start(connected);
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
