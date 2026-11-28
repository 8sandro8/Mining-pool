import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

// Servidor del pool: acepta conexiones y lleva la lista de los clientes que han
// hecho login.
public final class MiningServer {

    private final ServerSocket serverSocket;
    private final ClientList clients = new ClientList();
    private final AtomicInteger running = new AtomicInteger(1);
    private final Object handlersLock = new Object();
    private final List<ClientHandler> handlers = new ArrayList<>();
    private final Thread acceptThread;
    private int nextNumber = 1;

    public MiningServer() throws IOException {
        this(Protocol.PORT);
    }

    // Arranca el servidor y se queda esperando. El puerto va en args[0].
    public static void main(String[] args) {
        int port = Protocol.PORT;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }

        try {
            MiningServer server = new MiningServer(port);
            server.start();
            System.out.println("Servidor escuchando en el puerto " + server.getPort());
        } catch (IOException e) {
            System.out.println("No se ha podido abrir el puerto " + port);
        }
    }

    public MiningServer(int port) throws IOException {
        this.serverSocket = new ServerSocket(port);
        this.acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                acceptLoop();
            }
        });
    }

    // Puerto donde está escuchando el servidor.
    public int getPort() {
        return serverSocket.getLocalPort();
    }

    // Cuántos clientes han hecho login.
    public int getClientCount() {
        return clients.size();
    }

    // Arranca el hilo que acepta conexiones.
    public void start() {
        acceptThread.start();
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
    }

    // Espera a que terminen el hilo que acepta y los hilos de los clientes.
    public void joinThreads(long millis) {
        try {
            acceptThread.join(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        for (ClientHandler handler : handlersSnapshot()) {
            handler.join(millis);
        }
    }

    // Copia de los handlers aceptados, para no recorrerla con el candado cogido.
    private List<ClientHandler> handlersSnapshot() {
        synchronized (handlersLock) {
            return new ArrayList<>(handlers);
        }
    }

    private void acceptLoop() {
        while (running.get() == 1) {
            try {
                Socket socket = serverSocket.accept();
                ClientHandler handler = new ClientHandler(socket, clients, nextNumber);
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
