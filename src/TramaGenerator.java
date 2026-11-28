import java.util.List;
import java.util.Random;

// Genera las tramas que el servidor manda a minar en cada ronda. La trama entra
// en el hash junto al número del cliente, así que su formato es un contrato.
public final class TramaGenerator {

    // Carteras del pool, del tipo "a1", "b2" del enunciado.
    private static final List<String> WALLETS = List.of("a1", "a2", "b1", "b2", "c1", "c2");

    // Cantidad máxima de una operación.
    private static final int MAX_AMOUNT = 100;

    private final Random random;

    public TramaGenerator() {
        this.random = new Random();
    }

    // Con semilla: la misma semilla da siempre la misma trama.
    public TramaGenerator(long seed) {
        this.random = new Random(seed);
    }

    // Devuelve una trama de x operaciones con el formato "mv|<cantidad>|<origen>|<destino>;".
    public String generate(int x) {
        if (x < 1) {
            throw new IllegalArgumentException("La trama debe tener al menos una operación");
        }

        StringBuilder data = new StringBuilder();
        for (int i = 0; i < x; i++) {
            String source = WALLETS.get(random.nextInt(WALLETS.size()));
            String target;
            do {
                target = WALLETS.get(random.nextInt(WALLETS.size()));
            } while (target.equals(source));
            int amount = random.nextInt(MAX_AMOUNT) + 1;
            data.append("mv|").append(amount).append('|').append(source).append('|').append(target).append(';');
        }
        return data.toString();
    }
}
