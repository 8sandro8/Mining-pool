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
    private final TramaGenerator generator;
    private final int zeros;
    private String data;
    private boolean closed;

    public Round(TramaGenerator generator, int zeros) {
        this.generator = generator;
        this.zeros = zeros;
    }

    // Números que busca cada cliente en la ronda. El hash es hexadecimal, así que
    // cada cero extra divide entre 16: con 3 o más ceros el rango tiene que crecer
    // por 16 para que la ronda se siga resolviendo con la misma probabilidad.
    static int rangeSize(int zeros) {
        int rango = Protocol.BASE_RANGE_SIZE;
        for (int i = 2; i < zeros; i++) {
            rango = rango * 16;
        }
        return rango;
    }

    // Abre la ronda: genera la trama, reparte los rangos y manda la petición.
    public void start(List<ClientHandler> clients) {
        String data = generator.generate(Protocol.TRAMA_OPERATIONS);
        List<String> requests = new ArrayList<>();

        synchronized (lock) {
            this.data = data;
            int next = 0;
            for (ClientHandler client : clients) {
                int last = next + rangeSize(zeros) - 1;
                ranges.put(client, new int[]{next, last});
                pending.add(client);
                requests.add(Protocol.NEW_REQUEST + " " + next + "-" + last + " " + data);
                next = last + 1;
            }
        }

        int count = clients.size();
        System.out.println("Ronda abierta con " + count + (count == 1 ? " cliente" : " clientes"));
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
        }
    }

    // Cuántos clientes siguen buscando en esta ronda.
    public int pendingCount() {
        synchronized (lock) {
            return pending.size();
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
