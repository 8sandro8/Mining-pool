import java.util.ArrayList;
import java.util.List;

// Lista de los clientes que han hecho login. Cada acceso va bajo su propio candado.
public final class ClientList {

    // Candado propio del recurso: nunca `this`.
    private final Object lock = new Object();

    private final List<ClientHandler> clients = new ArrayList<>();

    // Añade el cliente si no estaba y devuelve el total de clientes que han hecho login.
    // El total se lee con el candado cogido: por eso dos logins a la vez nunca
    // obtienen el mismo número.
    public int add(ClientHandler client) {
        synchronized (lock) {
            if (!clients.contains(client)) {
                clients.add(client);
            }
            return clients.size();
        }
    }

    // Quita al cliente y dice si estaba en la lista.
    public boolean remove(ClientHandler client) {
        synchronized (lock) {
            return clients.remove(client);
        }
    }

    // Cuántos clientes han hecho login.
    public int size() {
        synchronized (lock) {
            return clients.size();
        }
    }

    // Copia de la lista para recorrerla fuera del candado.
    public List<ClientHandler> snapshot() {
        synchronized (lock) {
            return new ArrayList<>(clients);
        }
    }
}
