import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Una ronda de minado: la trama, el rango de cada cliente y quién sigue buscando.
public final class Round {

    // Candado propio de la ronda: nunca `this`.
    private final Object lock = new Object();

    private final Map<ClientHandler, int[]> ranges = new HashMap<>();
    private final Set<ClientHandler> pending = new HashSet<>();
    private final String data;
    private final int zeros;
    private final ServerEvents events;
    private boolean closed;

    // La trama de la ronda ya viene hecha: la del temporizador (10 operaciones
    // aleatorias) o la de una tanda de los clientes (3 operaciones).
    public Round(String data, int zeros) {
        this(data, zeros, null);
    }

    public Round(String data, int zeros, ServerEvents events) {
        this.data = data;
        this.zeros = zeros;
        this.events = events;
    }

    // El hash es hexadecimal: cada cero más divide entre 16, así que el rango crece por 16.
    static int rangeSize(int zeros) {
        int size = Protocol.BASE_RANGE_SIZE;
        for (int i = 2; i < zeros; i++) {
            size = size * 16;
        }
        return size;
    }

    // Abre la ronda: reparte los rangos y manda la petición.
    public void start(List<ClientHandler> clients) {
        List<String> requests = new ArrayList<>();
        List<int[]> assigned = new ArrayList<>();

        synchronized (lock) {
            int next = 0;
            for (ClientHandler client : clients) {
                int last = next + rangeSize(zeros) - 1;
                ranges.put(client, new int[]{next, last});
                pending.add(client);
                assigned.add(new int[]{next, last});
                requests.add(Protocol.NEW_REQUEST + " " + next + "-" + last + " " + data);
                next = last + 1;
            }
        }

        int count = clients.size();
        System.out.println("Ronda abierta con " + count + (count == 1 ? " cliente" : " clientes"));
        if (events != null) {
            events.roundStarted(data, count);
            for (int i = 0; i < clients.size(); i++) {
                int[] range = assigned.get(i);
                events.requestSent(clients.get(i).getNumber(), range[0], range[1]);
            }
        }
        // Los envíos van fuera del candado: nada de E/S de red con el candado cogido.
        for (int i = 0; i < clients.size(); i++) {
            clients.get(i).send(requests.get(i));
        }
    }

    // Una solución del cliente: primero se rechaza si no puede ser, luego se valida.
    public boolean trySolve(ClientHandler client, int number) {
        int[] range;
        String data;
        synchronized (lock) {
            if (closed) {
                // La ronda ya se cerró con otra solución: solo gana la primera.
                return false;
            }
            range = ranges.get(client);
            data = this.data;
        }

        if (range == null) {
            // Este cliente no participa en esta ronda.
            return false;
        }
        if (number < range[0] || number > range[1]) {
            System.out.println("Solución rechazada del cliente " + client.getNumber());
            return false;
        }
        if (!HashCalculator.validate(number, data, zeros)) {
            System.out.println("Solución rechazada del cliente " + client.getNumber());
            return false;
        }

        synchronized (lock) {
            if (closed) {
                // Otra solución llegó antes: solo gana la primera.
                return false;
            }
            closed = true;
            pending.remove(client);
        }

        System.out.println("Solución " + number + " válida del cliente " + client.getNumber());
        System.out.println("Ronda cerrada");
        sendEnd();
        if (events != null) {
            events.solutionFound(client.getNumber(), number);
        }
        return true;
    }

    // Un cliente deja de buscar: el contador baja una sola vez por cliente.
    public void clientFinished(ClientHandler client) {
        boolean noSolution = false;
        synchronized (lock) {
            if (pending.remove(client) && pending.isEmpty() && !closed) {
                noSolution = true;
            }
        }
        // El mensaje va fuera del candado.
        if (noSolution) {
            System.out.println("Ronda sin solución: ya no queda nadie buscando");
            if (events != null) {
                events.roundWithoutSolution();
            }
        }
    }

    // Avisa a todos de que la ronda ha terminado. Se manda fuera del candado.
    private void sendEnd() {
        List<ClientHandler> clients;
        synchronized (lock) {
            clients = new ArrayList<>(ranges.keySet());
        }
        for (ClientHandler client : clients) {
            client.send(Protocol.END);
        }
    }
}
