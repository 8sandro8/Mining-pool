import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicInteger;

// Atiende a un cliente: lee sus mensajes y responde. Un hilo por cliente.
public final class ClientHandler implements Runnable {

    // Estados de la conexión.
    public static final String STATE_CONNECTED = "conectado";
    public static final String STATE_FINISHED = "terminado";

    private final Socket socket;
    private final BufferedReader in;
    private final PrintWriter out;
    private final Object writeLock = new Object();
    private final ClientList clients;
    private final AtomicInteger running;
    private final int number;
    private final Thread thread;
    private String state = STATE_CONNECTED;

    public ClientHandler(Socket socket, ClientList clients, AtomicInteger running, int number)
            throws IOException {
        this.socket = socket;
        this.clients = clients;
        this.running = running;
        this.number = number;
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        this.out = new PrintWriter(socket.getOutputStream(), true);
        this.thread = new Thread(this);
    }

    // Número de cliente: el orden en que aceptó el servidor.
    public int getNumber() {
        return number;
    }

    // Estado de la conexión.
    public String getState() {
        return state;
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
                    send(Protocol.ack(clients.add(this)));
                } else if (Protocol.EXIT.equals(line)) {
                    break;
                } else {
                    // Mensaje mal formado: se ignora y se anota (fail-closed).
                    System.out.println("Mensaje desconocido del cliente " + number + ": " + line);
                }
            }
        } catch (IOException e) {
            if (running.get() == 1) {
                // El cliente se ha ido a lo bruto.
                System.out.println("El cliente " + number + " se ha desconectado");
            }
            // Si el servidor se está parando, la desconexión es normal.
        } finally {
            // El cliente sale de la lista una sola vez, aquí.
            state = STATE_FINISHED;
            clients.remove(this);
            closeSocket();
        }
    }

    // Escribe una línea en el socket del cliente.
    // El candado de escritura solo evita que dos hilos mezclen líneas en este
    // socket: nunca se coge junto a otro candado.
    public void send(String message) {
        synchronized (writeLock) {
            out.println(message);
            out.flush();
        }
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
}
