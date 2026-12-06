import java.io.OutputStream;
import java.io.PrintWriter;

// La salida del socket del cliente: un solo PrintWriter y un solo candado, para que
// el hilo principal y los mineros escriban siempre por el mismo sitio.
public final class SocketWriter {

    private final PrintWriter out;
    private final Object writeLock = new Object();

    public SocketWriter(OutputStream stream) {
        this.out = new PrintWriter(stream, true);
    }

    // Escribe una línea entera en el socket y vacía el búfer. El candado cubre
    // las dos cosas y nunca se coge junto a otro candado.
    public void send(String message) {
        synchronized (writeLock) {
            out.println(message);
            out.flush();
        }
    }
}
