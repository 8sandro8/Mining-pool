import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Una ronda de minado: la trama, el rango de cada cliente y quien sigue buscando.
public final class Round {

    // Candado propio de la ronda: nunca `this`.
    private final Object lock = new Object();

    private final Map<ClientHandler, int[]> ranges = new HashMap<>();
    private final Set<ClientHandler> pending = new HashSet<>();
    private final TramaGenerator generator;
    private final int zeros;
    private String data;
    private boolean closed;

    public Round(TramaGenerator generator, int zeros) {
        this.generator = generator;
        this.zeros = zeros;
    }

    // Abre la ronda: genera la trama, reparte los rangos y manda la peticion.
    public void start(List<ClientHandler> clients) {
        String trama = generator.generate(Protocol.TRAMA_OPERATIONS);
        List<String> peticiones = new ArrayList<>();

        synchronized (lock) {
            data = trama;
            int siguiente = 0;
            for (ClientHandler client : clients) {
                int fin = siguiente + Protocol.RANGE_SIZE - 1;
                ranges.put(client, new int[]{siguiente, fin});
                pending.add(client);
                peticiones.add(Protocol.NEW_REQUEST + " " + siguiente + "-" + fin + " " + trama);
                siguiente = fin + 1;
            }
        }

        System.out.println("Ronda abierta con " + clients.size() + " clientes");
        // Los envios van fuera del candado: nada de E/S de red con el candado cogido.
        for (int i = 0; i < clients.size(); i++) {
            clients.get(i).send(peticiones.get(i));
        }
    }

    // Una solucion del cliente: primero se rechaza si no puede ser, luego se valida.
    public boolean trySolve(ClientHandler client, int number) {
        int[] rango;
        String trama;
        synchronized (lock) {
            if (closed) {
                // La ronda ya se cerro con otra solucion: solo gana la primera.
                return false;
            }
            rango = ranges.get(client);
            trama = data;
        }

        if (rango == null) {
            // Este cliente no participa en esta ronda.
            return false;
        }
        if (number < rango[0] || number > rango[1]) {
            System.out.println("Solución rechazada del cliente " + client.getNumber());
            return false;
        }
        if (!HashCalculator.validate(number, trama, zeros)) {
            System.out.println("Solución rechazada del cliente " + client.getNumber());
            return false;
        }

        synchronized (lock) {
            if (closed) {
                // Otra solucion llego antes: solo gana la primera.
                return false;
            }
            closed = true;
            pending.remove(client);
        }

        System.out.println("Solución " + number + " válida del cliente " + client.getNumber());
        System.out.println("Ronda cerrada");
        sendEnd();
        return true;
    }

    // Un cliente deja de buscar: el contador baja una sola vez por cliente.
    public void clientFinished(ClientHandler client) {
        synchronized (lock) {
            pending.remove(client);
        }
    }

    // Cuantos clientes siguen buscando en esta ronda.
    public int pendingCount() {
        synchronized (lock) {
            return pending.size();
        }
    }

    // Avisa a todos de que la ronda ha terminado. Se manda fuera del candado.
    private void sendEnd() {
        List<ClientHandler> clientes;
        synchronized (lock) {
            clientes = new ArrayList<>(ranges.keySet());
        }
        for (ClientHandler client : clientes) {
            client.send(Protocol.END);
        }
    }
}
