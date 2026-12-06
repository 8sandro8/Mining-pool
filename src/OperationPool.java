import java.util.ArrayList;
import java.util.List;

// Depósito de las operaciones que mandan los clientes. Su propio candado:
// nunca `this` y nunca junto a otro candado. Aquí no hay E/S de red.
public final class OperationPool {

    private final Object lock = new Object();
    private final List<String> pending = new ArrayList<>();
    private final List<String> batches = new ArrayList<>();

    // Mete una operación. Devuelve la tanda completa cuando llega a 3, y null
    // si no. Una operación que no vale no cuenta y se ignora.
    public String add(String op) {
        synchronized (lock) {
            if (!TramaGenerator.isValidOperation(op)) {
                return null;
            }
            pending.add(op);
            if (pending.size() < Protocol.OPERATIONS_PER_BATCH) {
                return null;
            }
            StringBuilder batch = new StringBuilder();
            for (int i = 0; i < pending.size(); i++) {
                batch.append(pending.get(i));
            }
            pending.clear();
            String fullBatch = batch.toString();
            batches.add(fullBatch);
            return fullBatch;
        }
    }

    // Saca la primera tanda completa que haya, o null si no hay ninguna.
    public String takeBatch() {
        synchronized (lock) {
            if (batches.isEmpty()) {
                return null;
            }
            return batches.remove(0);
        }
    }

    // Dice si hay alguna tanda completa esperando.
    public boolean hasBatch() {
        synchronized (lock) {
            return !batches.isEmpty();
        }
    }

    // Cuántas operaciones sueltas están esperando.
    public int pendingCount() {
        synchronized (lock) {
            return pending.size();
        }
    }
}
