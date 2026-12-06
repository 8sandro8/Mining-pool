import java.util.List;
import java.util.Random;

// Genera las tramas que el servidor manda a minar en cada ronda. La trama entra
// en el hash junto al número del cliente, así que su formato es un contrato.
public final class TramaGenerator {

    // Carteras del pool, del tipo "a1", "b2" del enunciado.
    private static final List<String> WALLETS = List.of("a1", "a2", "a3", "b1", "b2", "b3", "c1", "c2", "c3");

    // Cantidad máxima de una operación.
    private static final int MAX_AMOUNT = 100;

    private final Random random;

    public TramaGenerator() {
        this.random = new Random();
    }

    // Devuelve una trama de x operaciones con el formato "mv|<cantidad>|<origen>|<destino>;".
    public String generate(int x) {
        if (x < 1) {
            throw new IllegalArgumentException("La trama debe tener al menos una operación");
        }

        StringBuilder data = new StringBuilder();
        for (int i = 0; i < x; i++) {
            data.append(generateOperation());
        }
        return data.toString();
    }

    // Devuelve una operación suelta con el formato "mv|<cantidad>|<origen>|<destino>;".
    public String generateOperation() {
        String source = WALLETS.get(random.nextInt(WALLETS.size()));
        String target;
        do {
            target = WALLETS.get(random.nextInt(WALLETS.size()));
        } while (target.equals(source));
        int amount = random.nextInt(MAX_AMOUNT) + 1;
        return "mv|" + amount + "|" + source + "|" + target + ";";
    }

    // Dice si una operación tiene el formato exacto que genera esta clase.
    public static boolean isValidOperation(String op) {
        if (op == null || !op.startsWith("mv|") || !op.endsWith(";")) {
            return false;
        }
        if (op.indexOf(' ') >= 0) {
            return false;
        }
        String[] parts = op.split("\\|", -1);
        if (parts.length != 4) {
            return false;
        }
        int amount;
        try {
            amount = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            // El importe no es un número: la operación no vale.
            return false;
        }
        if (amount < 1 || amount > MAX_AMOUNT) {
            return false;
        }
        // El importe tiene que estar escrito como lo escribe el generador:
        // así se rechazan "+10", "010" y las cifras que no son ASCII.
        if (!Integer.toString(amount).equals(parts[1])) {
            return false;
        }
        // El destino se compara sin el punto y coma final.
        String target = parts[3].substring(0, parts[3].length() - 1);
        if (!WALLETS.contains(parts[2]) || !WALLETS.contains(target)) {
            return false;
        }
        return !parts[2].equals(target);
    }
}
