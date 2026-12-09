import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

// Atiende a un cliente: lee sus mensajes y responde. Un hilo por cliente.
public final class ClientHandler implements Runnable {

    private final Socket socket;
    private final BufferedReader in;
    private final PrintWriter out;
    private final Object writeLock = new Object();
    private final ClientList clients;
    private final MiningServer server;
    private final int number;
    private final ServerEvents events;
    private final Thread thread;
    private final AtomicInteger ready = new AtomicInteger(0);
    private boolean loggedIn;

    public ClientHandler(Socket socket, ClientList clients, MiningServer server, int number)
            throws IOException {
        this(socket, clients, server, number, null);
    }

    public ClientHandler(Socket socket, ClientList clients, MiningServer server, int number,
            ServerEvents events) throws IOException {
        this.socket = socket;
        this.clients = clients;
        this.server = server;
        this.number = number;
        this.events = events;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.out = new PrintWriter(socket.getOutputStream(), true);
        this.thread = new Thread(this);
    }

    // Número de cliente: el orden en que aceptó el servidor.
    public int getNumber() {
        return number;
    }

    // Arranca el hilo del cliente.
    public void start() {
        thread.start();
    }

    // Espera a que termine el hilo del cliente.
    public void join(long millis) {
        try {
            thread.join(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void run() {
        try {
            String line;
            while ((line = in.readLine()) != null) {
                if (Protocol.CONNECT.equals(line)) {
                    // El login mete al cliente en la lista y devuelve el total.
                    boolean wasLoggedIn = loggedIn;
                    int total = clients.add(this);
                    send(Protocol.ack(total));
                    // Ahora se le dice cuántos ceros hay que buscar. A partir de
                    // aquí el cliente ya puede recibir una petición de minado.
                    send(Protocol.DIFFICULTY + " " + server.getDifficulty());
                    if (events != null && !wasLoggedIn) {
                        events.clientConnected(number);
                    }
                    ready.set(1);
                    loggedIn = true;
                    System.out.println("Cliente " + number + " conectado. Clientes: " + total);
                } else if (Protocol.ACK.equals(line)) {
                    // El cliente confirma que ya está buscando.
                } else if (line.startsWith(Protocol.SOL + " ")) {
                    parseSolution(line);
                } else if (Protocol.NOSOL.equals(line)) {
                    // El cliente ha agotado su rango.
                    server.onClientFinished(this);
                } else if (line.startsWith(Protocol.OPERATION)) {
                    // Una operación del cliente. Antes del login o si no vale,
                    // se ignora en silencio y no cuenta.
                    if (loggedIn && line.startsWith(Protocol.OPERATION + " ")) {
                        server.onOperation(line.substring(Protocol.OPERATION.length() + 1));
                    }
                } else if (Protocol.EXIT.equals(line)) {
                    break;
                } else {
                    // Mensaje mal formado: se ignora y se anota (fail-closed).
                    System.out.println("Mensaje desconocido del cliente " + number + ": " + line);
                }
            }
        } catch (IOException e) {
            // El cliente se ha ido o el servidor se está parando: no es un error.
        } finally {
            // El cliente sale de la lista una sola vez, aquí.
            if (clients.remove(this)) {
                System.out.println("Cliente " + number + " desconectado. Clientes: " + clients.size());
                if (events != null) {
                    events.clientDisconnected(number);
                }
            }
            server.onClientFinished(this);
            closeSocket();
        }
    }

    // Escribe una línea en el socket. El candado solo evita que dos hilos mezclen líneas.
    public void send(String message) {
        synchronized (writeLock) {
            out.println(message);
            out.flush();
        }
    }

    // Si el cliente ya recibió la dificultad, puede participar en las rondas.
    public boolean isReady() {
        return ready.get() == 1;
    }

    // Cierra el socket del cliente. Lo usa el servidor al pararse, para que el hilo
    // del cliente salga del readLine.
    public void closeSocket() {
        try {
            socket.close();
        } catch (IOException e) {
            // El socket ya estaba cerrado: no hay nada que hacer.
        }
    }

    // Lee el número de una solución y se lo pasa al servidor.
    private void parseSolution(String line) {
        String text = line.substring(Protocol.SOL.length() + 1);
        try {
            server.onSolution(this, Integer.parseInt(text.trim()));
        } catch (NumberFormatException e) {
            // Mensaje mal formado: se rechaza y se anota (fail-closed).
            System.out.println("Solución rechazada del cliente " + number);
        }
    }
}
