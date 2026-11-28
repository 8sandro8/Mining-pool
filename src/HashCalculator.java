import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

// Calcula y valida el hash de una trama. La misma clase la usan el servidor y los clientes.
public final class HashCalculator {

    // Algoritmo del hash: el enunciado deja elegir entre MD5 y SHA, usamos MD5.
    private static final String ALGORITHM = "MD5";

    private HashCalculator() {
        // Clase de utilidades: no se instancia.
    }

    // Devuelve el hash del número puesto delante de la trama, en hexadecimal en minúsculas.
    public static String calculate(int number, String data) {
        if (number < 0) {
            throw new IllegalArgumentException("El número no puede ser negativo");
        }
        if (data == null) {
            throw new IllegalArgumentException("La trama no puede ser null");
        }

        MessageDigest digest;
        try {
            // MessageDigest no se puede compartir entre hilos: se crea en cada llamada.
            digest = MessageDigest.getInstance(ALGORITHM);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("El algoritmo " + ALGORITHM + " no está disponible", e);
        }

        String message = String.format("%03d", number) + data;
        byte[] bytes = digest.digest(message.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(bytes);
    }

    // Indica si el número es una solución válida para la dificultad pedida.
    public static boolean validate(int number, String data, int zeros) {
        if (zeros < 0) {
            throw new IllegalArgumentException("Los ceros no pueden ser negativos");
        }
        String hash = calculate(number, data);
        for (int i = 0; i < zeros; i++) {
            if (hash.charAt(i) != '0') {
                return false;
            }
        }
        return true;
    }
}
